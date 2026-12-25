//! Lo que no está en el servidor de música: Music Tags (opcional, del usuario), logos de
//! TheAudioDB y letras de LRCLIB. Todo es de solo lectura y nada de aquí es imprescindible.

use serde::Deserialize;
use serde_json::Value;
use std::sync::{Arc, Mutex};
use std::time::Duration;

const PORT: u16 = 4541;

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct ArtistFacts {
    pub summary: String,
    pub started: String,
    pub ended: String,
    pub active: bool,
    pub country: String,
    pub genre: String,
    pub logo_url: Option<String>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Release {
    pub id: String,
    pub title: String,
    pub year: String,
    pub date: String,
    pub kind: String,
    pub upcoming: bool,
    pub cover_url: Option<String>,
    pub have: Option<Value>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct Count {
    pub have: u32,
    pub total: u32,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct Discography {
    pub complete: bool,
    pub summary: std::collections::HashMap<String, Count>,
    pub groups: Vec<Release>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct AlbumFacts {
    pub fact: String,
    pub about: String,
    pub url: String,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct Line {
    pub start: i64,
    pub text: String,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct Translation {
    pub same: bool,
    pub lines: Vec<Line>,
}

#[derive(Clone, Default)]
pub struct Tags {
    bases: Vec<String>,
    /// Direcciones a las que se puede mandar el token.
    trusted: Vec<String>,
    token: String,
    working: Arc<Mutex<Option<String>>>,
}

fn agent(seconds: u64) -> ureq::Agent {
    ureq::Agent::config_builder()
        .timeout_global(Some(Duration::from_secs(seconds)))
        .user_agent(concat!("Skald/", env!("CARGO_PKG_VERSION"), " (https://github.com/JotnarDev/skald)"))
        .build()
        .into()
}

fn host_of(url: &str) -> &str {
    let rest = url.split_once("://").map_or(url, |(_, r)| r);
    let authority = rest.split(['/', '?']).next().unwrap_or("");
    match authority.strip_prefix('[') {
        Some(v6) => v6.split(']').next().unwrap_or(""),
        None => authority.rsplit_once(':').map_or(authority, |(h, _)| h),
    }
}

/// LAN o VPN: solo ahí se manda el token a una dirección que el usuario no escribió.
pub fn is_private(host: &str) -> bool {
    if host.contains(':') {
        let h = host.to_lowercase();
        return h == "::1" || h.starts_with("fc") || h.starts_with("fd") || h.starts_with("fe80");
    }
    if let Ok(ip) = host.parse::<std::net::Ipv4Addr>() {
        let [a, b, ..] = ip.octets();
        return ip.is_private() || ip.is_loopback() || ip.is_link_local() || (a == 100 && (64..128).contains(&b));
    }
    !host.contains('.') || [".local", ".lan", ".home.arpa", ".internal", ".ts.net"].iter().any(|s| host.ends_with(s))
}

/// La dirección escrita en Ajustes, con `http://` y el puerto si faltan.
fn typed(text: &str) -> Option<String> {
    let text = text.trim().trim_end_matches('/');
    if text.is_empty() {
        return None;
    }
    let url = if text.contains("://") { text.to_string() } else { format!("http://{text}") };
    let rest = url.split_once("://")?.1;
    let authority = rest.split('/').next()?;
    let has_port = authority.rsplit_once(':').is_some_and(|(_, p)| p.parse::<u16>().is_ok());
    Some(if has_port { url } else { url.replacen(authority, &format!("{authority}:{PORT}"), 1) })
}

impl Tags {
    pub fn new(typed_url: &str, music_server: &str, token: String) -> Self {
        let mut bases: Vec<String> = typed(typed_url).into_iter().collect();
        let mut trusted = bases.clone();
        if !music_server.is_empty() {
            let host = host_of(music_server);
            let host = if host.contains(':') { format!("[{host}]") } else { host.to_string() };
            let private = is_private(host_of(music_server));
            let mut same = Vec::new();
            if music_server.starts_with("https://") {
                same.push(format!("https://{host}:{PORT}"));
            }
            if music_server.starts_with("http://") || private {
                same.push(format!("http://{host}:{PORT}"));
            }
            if private {
                trusted.extend(same.clone());
            }
            bases.extend(same);
        }
        bases.dedup();
        Tags { bases, trusted, token, working: Arc::default() }
    }

    /// Estado y cuerpo del primer equipo que contesta.
    fn get(&self, path: &str, params: &[(&str, &str)]) -> Option<(u16, String, String)> {
        let last = self.working.lock().ok().and_then(|w| w.clone());
        let bases = last.iter().chain(self.bases.iter().filter(|b| Some(*b) != last.as_ref()));
        for base in bases {
            let mut request = agent(12).get(format!("{base}/api/skald/{path}"));
            for (k, v) in params {
                request = request.query(*k, *v);
            }
            if !self.token.is_empty() && self.trusted.contains(base) {
                request = request.header("authorization", format!("Bearer {}", self.token));
            }
            let (status, body) = match request.call() {
                Ok(mut r) => (r.status().as_u16(), r.body_mut().read_to_string().unwrap_or_default()),
                Err(ureq::Error::StatusCode(code)) => (code, String::new()),
                Err(_) => continue,
            };
            if let Ok(mut working) = self.working.lock() {
                *working = Some(base.clone());
            }
            return Some((status, body, base.clone()));
        }
        None
    }

    fn json<T: serde::de::DeserializeOwned>(&self, path: &str, params: &[(&str, &str)]) -> Option<(T, String)> {
        let (status, body, base) = self.get(path, params)?;
        (status == 200).then(|| serde_json::from_str(&body).ok().map(|v| (v, base))).flatten()
    }

    /// Las rutas relativas de imágenes son del mismo Music Tags.
    fn absolute(base: &str, url: Option<String>) -> Option<String> {
        url.map(|u| if u.starts_with('/') { format!("{base}{u}") } else { u })
    }

    pub fn artist(&self, name: &str) -> Option<ArtistFacts> {
        let (mut facts, base): (ArtistFacts, _) = self.json("artist", &[("name", name)])?;
        facts.logo_url = Self::absolute(&base, facts.logo_url);
        Some(facts)
    }

    pub fn discography(&self, name: &str) -> Option<Discography> {
        let (mut d, base): (Discography, _) = self.json("discography", &[("name", name)])?;
        for release in &mut d.groups {
            release.cover_url = Self::absolute(&base, release.cover_url.take());
        }
        d.groups.sort_by_key(|r| if r.date.is_empty() { r.year.clone() } else { r.date.clone() });
        Some(d)
    }

    /// Music Tags responde 202 mientras lo busca: se vuelve a preguntar.
    pub fn album(&self, artist: &str, album: &str) -> Option<AlbumFacts> {
        for wait in [0, 4, 8, 15] {
            std::thread::sleep(Duration::from_secs(wait));
            let (status, body, _) = self.get("album", &[("artist", artist), ("album", album)])?;
            if status != 202 {
                return (status == 200).then(|| serde_json::from_str(&body).ok()).flatten();
            }
        }
        None
    }

    pub fn translation(&self, artist: &str, album: &str, title: &str) -> Option<Translation> {
        let t: Translation = self.json("translation", &[("artist", artist), ("album", album), ("title", title)])?.0;
        (!t.same).then_some(t)
    }

    /// Imágenes de Music Tags u otras (portadas de discografía, fotos, logos).
    pub fn image(&self, url: &str) -> Option<Vec<u8>> {
        if !url.starts_with("http://") && !url.starts_with("https://") {
            return None;
        }
        let mut request = agent(20).get(url);
        if !self.token.is_empty() && self.trusted.iter().any(|b| url.starts_with(&format!("{b}/"))) {
            request = request.header("authorization", format!("Bearer {}", self.token));
        }
        request.call().ok()?.body_mut().read_to_vec().ok()
    }
}

fn plain(name: &str) -> String {
    let lower = name.to_lowercase().replace('&', "and");
    lower.strip_prefix("the ").unwrap_or(&lower).chars().filter(|c| c.is_alphanumeric()).collect()
}

/// Logo del grupo en TheAudioDB, solo si el nombre coincide.
pub fn logo(name: &str) -> Option<String> {
    let mut response =
        agent(10).get("https://www.theaudiodb.com/api/v1/json/123/search.php").query("s", name).call().ok()?;
    let body: Value = serde_json::from_str(&response.body_mut().read_to_string().ok()?).ok()?;
    let artist = body["artists"].as_array()?.iter().find(|a| plain(a["strArtist"].as_str().unwrap_or("")) == plain(name))?;
    artist["strArtistLogo"].as_str().filter(|u| u.starts_with("https://")).map(str::to_string)
}

/// Letra de LRCLIB: `(milisegundos, texto)`; sin tiempos si no está sincronizada.
pub fn lrclib(title: &str, artist: &str, album: &str, seconds: u32) -> Vec<(Option<u64>, String)> {
    let request = agent(10)
        .get("https://lrclib.net/api/get")
        .query("track_name", title)
        .query("artist_name", artist)
        .query("album_name", album)
        .query("duration", seconds.to_string());
    let Ok(mut response) = request.call() else { return Vec::new() };
    let body: Value =
        response.body_mut().read_to_string().ok().and_then(|t| serde_json::from_str(&t).ok()).unwrap_or_default();
    match body["syncedLyrics"].as_str().filter(|s| !s.trim().is_empty()) {
        Some(synced) => parse_lrc(synced),
        None => body["plainLyrics"].as_str().unwrap_or("").lines().map(|l| (None, l.to_string())).collect(),
    }
}

/// Líneas `[mm:ss.xx]texto`.
pub fn parse_lrc(text: &str) -> Vec<(Option<u64>, String)> {
    text.lines()
        .filter_map(|line| {
            let (stamp, words) = line.strip_prefix('[')?.split_once(']')?;
            let (minutes, seconds) = stamp.split_once(':')?;
            let ms = (minutes.parse::<f64>().ok()? * 60.0 + seconds.parse::<f64>().ok()?) * 1000.0;
            Some((Some(ms.round() as u64), words.trim().to_string()))
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn addresses() {
        assert_eq!(typed("nas.local").as_deref(), Some("http://nas.local:4541"));
        assert_eq!(typed("https://h.example:8443/x/").as_deref(), Some("https://h.example:8443/x"));
        let public = Tags::new("", "https://music.example.org", "secreto".into());
        assert_eq!(public.bases, ["https://music.example.org:4541"]);
        assert!(public.trusted.is_empty());
        let home = Tags::new("", "http://192.168.0.2:4533", "t".into());
        assert_eq!(home.trusted, ["http://192.168.0.2:4541"]);
        assert!(is_private("100.64.0.1") && !is_private("100.128.0.1") && !is_private("8.8.8.8"));
    }

    #[test]
    fn lrc() {
        assert_eq!(
            parse_lrc("[00:01.50] hola\nsin marca\n[01:00.00]"),
            [(Some(1500), "hola".into()), (Some(60000), String::new())]
        );
        assert_eq!(plain("The Fog & Co."), "fogandco");
    }
}
