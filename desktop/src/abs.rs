//! Cliente de Audiobookshelf. Los tokens viajan en cabeceras, nunca en la URL.

use crate::subsonic::{Error, normalize_url};
use serde::{Deserialize, Serialize};
use serde_json::{Value, json};
use std::collections::HashMap;
use std::sync::{Arc, Mutex};
use std::time::Duration;

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct Tokens {
    pub access: String,
    pub refresh: String,
}

#[derive(Debug, Clone, Default)]
pub struct Item {
    pub id: String,
    pub podcast: bool,
    pub title: String,
    pub author: String,
    pub narrator: String,
}

#[derive(Debug, Clone)]
pub struct Chapter {
    pub start: f64,
    pub end: f64,
    pub title: String,
}

#[derive(Debug, Clone)]
pub struct Episode {
    pub id: String,
    pub title: String,
    pub duration: f64,
    pub published: i64,
}

#[derive(Debug, Clone, Default)]
pub struct Detail {
    pub item: Item,
    pub chapters: Vec<Chapter>,
    pub episodes: Vec<Episode>,
}

#[derive(Debug, Clone, Copy, Default)]
pub struct Progress {
    pub fraction: f64,
    pub finished: bool,
    pub updated: i64,
}

#[derive(Debug, Clone)]
pub struct Track {
    pub url: String,
    pub offset: f64,
    pub duration: f64,
}

#[derive(Debug, Clone)]
pub struct Session {
    pub id: String,
    pub item: String,
    pub title: String,
    pub author: String,
    pub duration: f64,
    pub start: f64,
    pub chapters: Vec<Chapter>,
    pub tracks: Vec<Track>,
}

#[derive(Clone)]
pub struct Client {
    agent: ureq::Agent,
    pub base: String,
    tokens: Arc<Mutex<Tokens>>,
    /// Para guardar los tokens cuando se renuevan.
    saved: Arc<dyn Fn(&Tokens) + Send + Sync>,
}

fn agent() -> ureq::Agent {
    ureq::Agent::config_builder().timeout_global(Some(Duration::from_secs(20))).build().into()
}

fn error(e: ureq::Error) -> Error {
    match e {
        ureq::Error::StatusCode(401 | 403) => Error::Auth,
        ureq::Error::StatusCode(_) => Error::Protocol,
        _ => Error::Network,
    }
}

fn read(mut response: ureq::http::Response<ureq::Body>) -> Result<Value, Error> {
    let text = response.body_mut().read_to_string().map_err(|_| Error::Network)?;
    // Algunas respuestas correctas son solo "OK".
    if text.trim() == "OK" || text.trim().is_empty() {
        return Ok(Value::Null);
    }
    serde_json::from_str(&text).map_err(|_| Error::Protocol)
}

fn text(v: &Value) -> String {
    v.as_str().unwrap_or_default().to_string()
}

fn number(v: &Value) -> f64 {
    v.as_f64().or_else(|| v.as_str().and_then(|s| s.parse().ok())).unwrap_or(0.0)
}

fn each(v: &Value) -> impl Iterator<Item = &Value> {
    v.as_array().into_iter().flatten()
}

fn tokens_from(body: &Value) -> Result<Tokens, Error> {
    let user = &body["user"];
    let access =
        [&user["accessToken"], &user["token"]].into_iter().map(text).find(|t| !t.is_empty()).ok_or(Error::Protocol)?;
    Ok(Tokens { access, refresh: text(&user["refreshToken"]) })
}

pub fn login(server: &str, user: &str, password: &str) -> Result<Tokens, Error> {
    let body = json!({ "username": user, "password": password }).to_string();
    let response = agent()
        .post(format!("{}/login", normalize_url(server)))
        .header("content-type", "application/json")
        .header("x-return-tokens", "true")
        .send(body)
        .map_err(error)?;
    tokens_from(&read(response)?)
}

fn item(v: &Value) -> Item {
    let meta = &v["media"]["metadata"];
    let author = [&meta["authorName"], &meta["author"]].into_iter().map(text).find(|t| !t.is_empty()).unwrap_or_default();
    Item {
        id: text(&v["id"]),
        podcast: v["mediaType"] == "podcast",
        title: text(&meta["title"]),
        author,
        narrator: text(&meta["narratorName"]),
    }
}

fn chapters(v: &Value) -> Vec<Chapter> {
    each(v).map(|c| Chapter { start: number(&c["start"]), end: number(&c["end"]), title: text(&c["title"]) }).collect()
}

/// Ruta de audio del servidor a URL completa, con o sin el subdirectorio de la instalación.
fn content_url(base: &str, path: &str) -> String {
    if path.starts_with("http://") || path.starts_with("https://") {
        return path.to_string();
    }
    let after_scheme = base.find("://").map_or(0, |i| i + 3);
    let root_end = base[after_scheme..].find('/').map_or(base.len(), |i| after_scheme + i);
    let (origin, prefix) = base.split_at(root_end);
    let inside = !prefix.is_empty() && path.strip_prefix(prefix).is_some_and(|rest| rest.starts_with('/'));
    let joined = if inside { format!("{origin}{path}") } else { format!("{base}/{}", path.trim_start_matches('/')) };
    joined.replace('%', "%25").replace(' ', "%20").replace('#', "%23").replace('?', "%3F")
}

impl Client {
    pub fn new(server: &str, tokens: Tokens, saved: impl Fn(&Tokens) + Send + Sync + 'static) -> Self {
        Client { agent: agent(), base: normalize_url(server), tokens: Arc::new(Mutex::new(tokens)), saved: Arc::new(saved) }
    }

    /// La cabecera para quien pide el audio por su cuenta (mpv).
    pub fn authorization(&self) -> String {
        format!("Authorization: Bearer {}", self.tokens.lock().map(|t| t.access.clone()).unwrap_or_default())
    }

    /// Canjea el refresh token una sola vez aunque fallen varias peticiones a la vez.
    fn refresh(&self, failed: &str) -> Result<(), Error> {
        let mut tokens = self.tokens.lock().map_err(|_| Error::Auth)?;
        if tokens.access != failed {
            return Ok(());
        }
        if tokens.refresh.is_empty() {
            return Err(Error::Auth);
        }
        let response = self
            .agent
            .post(format!("{}/auth/refresh", self.base))
            .header("x-refresh-token", &tokens.refresh)
            .send_empty()
            .map_err(error)?;
        *tokens = tokens_from(&read(response)?)?;
        (self.saved)(&tokens);
        Ok(())
    }

    fn request(&self, method: &str, path: &str, body: Option<&Value>) -> Result<ureq::http::Response<ureq::Body>, Error> {
        let url = format!("{}/{path}", self.base);
        for attempt in 0..2 {
            let access = self.tokens.lock().map_err(|_| Error::Auth)?.access.clone();
            let bearer = format!("Bearer {access}");
            let result = match (method, body) {
                ("GET", _) => self.agent.get(&url).header("authorization", &bearer).call(),
                ("DELETE", _) => self.agent.delete(&url).header("authorization", &bearer).call(),
                ("PATCH", Some(b)) => {
                    let request = self.agent.patch(&url).header("authorization", &bearer);
                    request.header("content-type", "application/json").send(b.to_string())
                }
                (_, Some(b)) => {
                    let request = self.agent.post(&url).header("authorization", &bearer);
                    request.header("content-type", "application/json").send(b.to_string())
                }
                (_, None) => self.agent.post(&url).header("authorization", &bearer).send_empty(),
            };
            match result {
                Err(ureq::Error::StatusCode(401)) if attempt == 0 => self.refresh(&access)?,
                other => return other.map_err(error),
            }
        }
        Err(Error::Auth)
    }

    fn get(&self, path: &str) -> Result<Value, Error> {
        read(self.request("GET", path, None)?)
    }

    /// Todos los libros y podcasts de todas las bibliotecas, por título.
    pub fn items(&self) -> Result<Vec<Item>, Error> {
        let mut all = Vec::new();
        for library in each(&self.get("api/libraries")?["libraries"]) {
            let id = text(&library["id"]);
            let mut seen = 0;
            for page in 0..500 {
                let path = format!("api/libraries/{id}/items?sort=media.metadata.title&minified=1&limit=200&page={page}");
                let body = self.get(&path)?;
                let results: Vec<Item> = each(&body["results"]).map(item).collect();
                seen += results.len();
                let last = results.len() < 200 || seen as f64 >= number(&body["total"]);
                all.extend(results);
                if last {
                    break;
                }
            }
        }
        Ok(all)
    }

    /// Progreso por `item` o `item/episodio`.
    pub fn progress(&self) -> Result<HashMap<String, Progress>, Error> {
        let me = self.get("api/me")?;
        Ok(each(&me["mediaProgress"])
            .map(|p| {
                let mut key = text(&p["libraryItemId"]);
                if let Some(episode) = p["episodeId"].as_str() {
                    key = format!("{key}/{episode}");
                }
                let progress = Progress {
                    fraction: number(&p["progress"]),
                    finished: p["isFinished"].as_bool().unwrap_or(false),
                    updated: number(&p["lastUpdate"]) as i64,
                };
                (key, progress)
            })
            .collect())
    }

    /// Las últimas sesiones de escucha (hasta 300), para Replay.
    pub fn listening_sessions(&self) -> Result<Vec<crate::replay::Spoken>, Error> {
        let mut all = Vec::new();
        for page in 0..3 {
            let body = self.get(&format!("api/me/listening-sessions?itemsPerPage=100&page={page}"))?;
            let before = all.len();
            all.extend(each(&body["sessions"]).map(|s| {
                let updated = number(&s["updatedAt"]);
                let at = if updated > 0.0 { updated } else { number(&s["startedAt"]) };
                crate::replay::Spoken {
                    item: text(&s["libraryItemId"]),
                    episode: text(&s["episodeId"]),
                    title: text(&s["displayTitle"]),
                    author: text(&s["displayAuthor"]),
                    seconds: number(&s["timeListening"]),
                    at: (at / 1000.0) as i64,
                    podcast: s["mediaType"] == "podcast" || s["episodeId"].is_string(),
                }
            }));
            if all.len() - before < 100 || f64::from(page + 1) >= number(&body["numPages"]) {
                break;
            }
        }
        all.retain(|s| !s.item.is_empty() && s.seconds > 0.0);
        Ok(all)
    }

    /// Marcadores de un libro, por orden: (segundo, texto).
    pub fn bookmarks(&self, id: &str) -> Result<Vec<(f64, String)>, Error> {
        let me = self.get("api/me")?;
        let mut all: Vec<(f64, String)> = each(&me["bookmarks"])
            .filter(|b| b["libraryItemId"] == id)
            .map(|b| (number(&b["time"]), text(&b["title"])))
            .collect();
        all.sort_by(|a, b| a.0.total_cmp(&b.0));
        Ok(all)
    }

    pub fn add_bookmark(&self, id: &str, seconds: u64, title: &str) -> Result<(), Error> {
        let body = json!({ "time": seconds, "title": title });
        self.request("POST", &format!("api/me/item/{id}/bookmark"), Some(&body)).map(|_| ())
    }

    /// El servidor identifica el marcador por su segundo: "125", no "125.0".
    pub fn delete_bookmark(&self, id: &str, seconds: f64) -> Result<(), Error> {
        self.request("DELETE", &format!("api/me/item/{id}/bookmark/{seconds}"), None).map(|_| ())
    }

    /// La posición de algo escuchado sin conexión.
    pub fn set_position(&self, key: &str, position: f64, duration: f64) -> Result<(), Error> {
        let progress = if duration > 0.0 { (position / duration).clamp(0.0, 1.0) } else { 0.0 };
        let body = json!({ "currentTime": position, "duration": duration, "progress": progress });
        self.request("PATCH", &format!("api/me/progress/{key}"), Some(&body)).map(|_| ())
    }

    pub fn set_finished(&self, key: &str, finished: bool) -> Result<(), Error> {
        let body = json!({ "isFinished": finished });
        self.request("PATCH", &format!("api/me/progress/{key}"), Some(&body)).map(|_| ())
    }

    pub fn detail(&self, id: &str) -> Result<Detail, Error> {
        let body = self.get(&format!("api/items/{id}?expanded=1"))?;
        let media = &body["media"];
        let mut episodes: Vec<Episode> = each(&media["episodes"])
            .map(|e| Episode {
                id: text(&e["id"]),
                title: text(&e["title"]),
                duration: [&e["duration"], &e["audioTrack"]["duration"], &e["audioFile"]["duration"]]
                    .into_iter()
                    .map(number)
                    .find(|d| *d > 0.0)
                    .unwrap_or(0.0),
                published: number(&e["publishedAt"]) as i64,
            })
            .collect();
        episodes.sort_by_key(|e| std::cmp::Reverse(e.published));
        Ok(Detail { item: item(&body), chapters: chapters(&media["chapters"]), episodes })
    }

    /// Abre una sesión de escucha; el servidor dice por dónde iba.
    pub fn play(&self, id: &str, episode: Option<&str>, device: &str) -> Result<Session, Error> {
        let body = json!({
            "deviceInfo": { "deviceId": device, "clientName": "Skald", "clientVersion": env!("CARGO_PKG_VERSION"),
                            "manufacturer": std::env::consts::OS, "model": "desktop" },
            "forceDirectPlay": true,
            "forceTranscode": false,
            "supportedMimeTypes": ["audio/flac", "audio/mpeg", "audio/mp4", "audio/ogg", "audio/aac", "audio/webm", "audio/x-m4b", "audio/opus"],
            "mediaPlayer": "mpv",
        });
        let path = match episode {
            Some(e) => format!("api/items/{id}/play/{e}"),
            None => format!("api/items/{id}/play"),
        };
        let s = read(self.request("POST", &path, Some(&body))?)?;
        let tracks: Vec<Track> = each(&s["audioTracks"])
            .map(|t| Track {
                url: content_url(&self.base, &text(&t["contentUrl"])),
                offset: number(&t["startOffset"]),
                duration: number(&t["duration"]),
            })
            .collect();
        if tracks.is_empty() {
            return Err(Error::Protocol);
        }
        Ok(Session {
            id: text(&s["id"]),
            item: id.to_string(),
            title: text(&s["displayTitle"]),
            author: text(&s["displayAuthor"]),
            duration: number(&s["duration"]),
            start: number(&s["currentTime"]),
            chapters: chapters(&s["chapters"]),
            tracks,
        })
    }

    /// Guarda la posición; con `close` cierra además la sesión.
    pub fn sync(&self, session: &str, position: f64, listened: f64, duration: f64, close: bool) -> Result<(), Error> {
        let body = json!({ "currentTime": position, "timeListened": listened, "duration": duration });
        let action = if close { "close" } else { "sync" };
        self.request("POST", &format!("api/session/{session}/{action}"), Some(&body)).map(|_| ())
    }

    /// Cierra una sesión sin decir posición: no toca el progreso guardado.
    pub fn discard(&self, session: &str) {
        let _ = self.request("POST", &format!("api/session/{session}/close"), None);
    }

    pub fn logout(&self) {
        let refresh = self.tokens.lock().map(|t| t.refresh.clone()).unwrap_or_default();
        let mut request = self.agent.post(format!("{}/logout", self.base));
        if !refresh.is_empty() {
            request = request.header("x-refresh-token", &refresh);
        }
        let _ = request.send_empty();
    }

    pub fn cover(&self, id: &str, width: u32) -> Option<Vec<u8>> {
        let mut response = self.request("GET", &format!("api/items/{id}/cover?width={width}"), None).ok()?;
        response.body_mut().read_to_vec().ok()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn audio_urls() {
        assert_eq!(content_url("https://h.example", "/api/f/1"), "https://h.example/api/f/1");
        assert_eq!(content_url("https://h.example/abs", "/api/f/1"), "https://h.example/abs/api/f/1");
        assert_eq!(content_url("https://h.example/abs", "/abs/api/f/1"), "https://h.example/abs/api/f/1");
        assert_eq!(content_url("https://h.example", "/s/a b#1.mp3"), "https://h.example/s/a%20b%231.mp3");
    }

    #[test]
    fn login_tokens() {
        let new = tokens_from(&json!({"user":{"accessToken":"a","refreshToken":"r","token":"old"}})).unwrap();
        assert_eq!((new.access.as_str(), new.refresh.as_str()), ("a", "r"));
        assert_eq!(tokens_from(&json!({"user":{"token":"old"}})).unwrap().access, "old");
        assert!(tokens_from(&json!({})).is_err());
    }
}
