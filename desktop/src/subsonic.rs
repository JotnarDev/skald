//! Cliente Subsonic / OpenSubsonic (Navidrome). Ningún error lleva la URL: contiene el token.

use md5::{Digest, Md5};
use serde::Deserialize;
use std::time::Duration;

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum Error {
    /// No se llegó al servidor.
    Network,
    /// Usuario o contraseña incorrectos.
    Auth,
    /// La respuesta no es de un servidor Subsonic.
    Protocol,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Album {
    pub id: String,
    pub name: String,
    pub artist: String,
    pub artist_id: String,
    pub cover_art: String,
    pub year: u32,
    pub genre: String,
    pub song_count: u32,
    pub duration: u32,
    pub created: String,
    /// Fecha en que se marcó favorito; vacía si no lo es.
    pub starred: String,
    pub user_rating: u32,
    pub song: Vec<Song>,
}

#[derive(Debug, Clone, serde::Serialize, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Song {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub artist_id: String,
    pub album: String,
    pub album_id: String,
    pub cover_art: String,
    pub track: u32,
    pub disc_number: u32,
    pub duration: u32,
    pub starred: String,
    pub user_rating: u32,
    pub play_count: u32,
    /// Última escucha y alta en la biblioteca, en ISO 8601.
    pub played: String,
    pub created: String,
    pub year: u32,
    pub genre: String,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Artist {
    pub id: String,
    pub name: String,
    pub cover_art: String,
    pub album_count: u32,
    pub starred: String,
    pub album: Vec<Album>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct ArtistInfo {
    pub biography: String,
    pub large_image_url: String,
    pub similar_artist: Vec<Artist>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default)]
pub struct Found {
    pub artist: Vec<Artist>,
    pub album: Vec<Album>,
    pub song: Vec<Song>,
}

#[derive(Debug, Clone, Default)]
pub struct Starred {
    pub songs: Vec<Song>,
}

#[derive(Debug, Clone, Deserialize, Default)]
#[serde(default, rename_all = "camelCase")]
pub struct Playlist {
    pub id: String,
    pub name: String,
    pub cover_art: String,
    pub duration: u32,
}

pub struct Lyric {
    /// Milisegundos, si la letra está sincronizada.
    pub start: Option<u64>,
    pub text: String,
}

/// Prefiere la letra sincronizada.
fn lyric_lines(body: &serde_json::Value) -> Vec<Lyric> {
    let all = body["lyricsList"]["structuredLyrics"].as_array();
    let chosen = all.and_then(|a| a.iter().find(|l| l["synced"] == true).or_else(|| a.first()));
    let Some(chosen) = chosen else { return Vec::new() };
    let synced = chosen["synced"] == true;
    let offset = chosen["offset"].as_i64().unwrap_or(0);
    chosen["line"]
        .as_array()
        .into_iter()
        .flatten()
        .map(|line| Lyric {
            start: line["start"].as_i64().filter(|_| synced).map(|t| (t - offset).max(0) as u64),
            text: line["value"].as_str().unwrap_or_default().to_string(),
        })
        .collect()
}

#[derive(Clone)]
pub struct Client {
    agent: ureq::Agent,
    base: String,
    auth: String,
}

fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

fn encode(s: &str) -> String {
    s.bytes()
        .map(|b| match b {
            b'A'..=b'Z' | b'a'..=b'z' | b'0'..=b'9' | b'-' | b'_' | b'.' | b'~' => (b as char).to_string(),
            _ => format!("%{b:02X}"),
        })
        .collect()
}

/// Añade `https://` si falta y quita las barras finales.
pub fn normalize_url(input: &str) -> String {
    let s = input.trim().trim_end_matches('/');
    if s.is_empty() || s.contains("://") { s.to_string() } else { format!("https://{s}") }
}

impl Client {
    pub fn new(server: &str, user: &str, password: &str) -> Self {
        let salt = format!("{:016x}", rand::random::<u64>());
        let token = hex(&Md5::digest(format!("{password}{salt}").as_bytes()));
        let auth = format!("u={}&t={token}&s={salt}&v=1.16.1&c=skald-desktop&f=json", encode(user));
        let agent = ureq::Agent::config_builder().timeout_global(Some(Duration::from_secs(20))).build().into();
        Client { agent, base: normalize_url(server), auth }
    }

    fn url(&self, method: &str, params: &[(&str, &str)]) -> String {
        let mut url = format!("{}/rest/{method}?{}", self.base, self.auth);
        for (k, v) in params {
            url.push_str(&format!("&{k}={}", encode(v)));
        }
        url
    }

    fn call(&self, method: &str, params: &[(&str, &str)]) -> Result<serde_json::Value, Error> {
        let mut response = self.agent.get(&self.url(method, params)).call().map_err(|e| match e {
            ureq::Error::StatusCode(401 | 403) => Error::Auth,
            ureq::Error::StatusCode(_) => Error::Protocol,
            _ => Error::Network,
        })?;
        let text = response.body_mut().read_to_string().map_err(|_| Error::Network)?;
        parse(&text)
    }

    pub fn ping(&self) -> Result<(), Error> {
        self.call("ping", &[]).map(|_| ())
    }

    /// Todos los álbumes por nombre, de 500 en 500.
    pub fn albums(&self) -> Result<Vec<Album>, Error> {
        let mut all = Vec::new();
        loop {
            let offset = all.len().to_string();
            let body =
                self.call("getAlbumList2", &[("type", "alphabeticalByName"), ("size", "500"), ("offset", &offset)])?;
            let page: Vec<Album> = list(&body["albumList2"]["album"])?;
            let last = page.len() < 500;
            all.extend(page);
            if last || all.len() >= 100_000 {
                return Ok(all);
            }
        }
    }

    /// Todas las canciones, para las listas inteligentes y las recomendaciones: la búsqueda vacía de
    /// OpenSubsonic las devuelve por páginas.
    pub fn all_songs(&self) -> Result<Vec<Song>, Error> {
        let mut all = Vec::new();
        loop {
            let offset = all.len().to_string();
            let paging = [("artistCount", "0"), ("albumCount", "0"), ("songCount", "500"), ("songOffset", &offset)];
            let body = self.call("search3", &[&[("query", "")], &paging[..]].concat())?;
            let page: Vec<Song> = list(&body["searchResult3"]["song"])?;
            let last = page.len() < 500;
            all.extend(page);
            if last || all.len() >= 200_000 {
                return Ok(all);
            }
        }
    }

    /// La ficha del álbum con sus canciones.
    pub fn album(&self, id: &str) -> Result<Album, Error> {
        one(&self.call("getAlbum", &[("id", id)])?["album"])
    }

    /// Una fila de Inicio: "recent", "newest" o "frequent".
    pub fn album_list(&self, kind: &str) -> Result<Vec<Album>, Error> {
        let body = self.call("getAlbumList2", &[("type", kind), ("size", "24")])?;
        list(&body["albumList2"]["album"])
    }

    pub fn search(&self, query: &str) -> Result<Found, Error> {
        let params = [("query", query), ("artistCount", "8"), ("albumCount", "24"), ("songCount", "30")];
        one(&self.call("search3", &params)?["searchResult3"])
    }

    pub fn artists(&self) -> Result<Vec<Artist>, Error> {
        let body = self.call("getArtists", &[])?;
        let mut all = Vec::new();
        for index in body["artists"]["index"].as_array().into_iter().flatten() {
            all.extend(list::<Artist>(&index["artist"])?);
        }
        Ok(all)
    }

    pub fn artist(&self, id: &str) -> Result<Artist, Error> {
        one(&self.call("getArtist", &[("id", id)])?["artist"])
    }

    pub fn artist_info(&self, id: &str) -> Result<ArtistInfo, Error> {
        let body = self.call("getArtistInfo2", &[("id", id), ("count", "12")])?;
        one(&body["artistInfo2"])
    }

    pub fn top_songs(&self, artist: &str) -> Result<Vec<Song>, Error> {
        list(&self.call("getTopSongs", &[("artist", artist), ("count", "10")])?["topSongs"]["song"])
    }

    pub fn similar_songs(&self, id: &str) -> Result<Vec<Song>, Error> {
        list(&self.call("getSimilarSongs", &[("id", id), ("count", "60")])?["similarSongs"]["song"])
    }

    pub fn random_songs(&self) -> Result<Vec<Song>, Error> {
        list(&self.call("getRandomSongs", &[("size", "200")])?["randomSongs"]["song"])
    }

    pub fn starred(&self) -> Result<Starred, Error> {
        let body = self.call("getStarred2", &[])?;
        Ok(Starred { songs: list(&body["starred2"]["song"])? })
    }

    /// `param`: "id" (canción), "albumId" o "artistId".
    pub fn star(&self, param: &str, id: &str, on: bool) -> Result<(), Error> {
        self.call(if on { "star" } else { "unstar" }, &[(param, id)]).map(|_| ())
    }

    pub fn set_rating(&self, id: &str, rating: u32) -> Result<(), Error> {
        self.call("setRating", &[("id", id), ("rating", &rating.min(5).to_string())]).map(|_| ())
    }

    pub fn add_to_playlist(&self, playlist: &str, song: &str) -> Result<(), Error> {
        self.call("updatePlaylist", &[("playlistId", playlist), ("songIdToAdd", song)]).map(|_| ())
    }

    pub fn rename_playlist(&self, id: &str, name: &str) -> Result<(), Error> {
        self.call("updatePlaylist", &[("playlistId", id), ("name", name)]).map(|_| ())
    }

    pub fn delete_playlist(&self, id: &str) -> Result<(), Error> {
        self.call("deletePlaylist", &[("id", id)]).map(|_| ())
    }

    pub fn remove_from_playlist(&self, id: &str, index: usize) -> Result<(), Error> {
        self.call("updatePlaylist", &[("playlistId", id), ("songIndexToRemove", &index.to_string())]).map(|_| ())
    }

    pub fn create_playlist(&self, name: &str, songs: &[String]) -> Result<(), Error> {
        let mut params = vec![("name", name)];
        params.extend(songs.iter().map(|id| ("songId", id.as_str())));
        self.call("createPlaylist", &params).map(|_| ())
    }

    pub fn playlists(&self) -> Result<Vec<Playlist>, Error> {
        list(&self.call("getPlaylists", &[])?["playlists"]["playlist"])
    }

    pub fn playlist_songs(&self, id: &str) -> Result<Vec<Song>, Error> {
        list(&self.call("getPlaylist", &[("id", id)])?["playlist"]["entry"])
    }

    /// Sin la extensión de OpenSubsonic el servidor responde con error: es "sin letra".
    pub fn lyrics(&self, id: &str) -> Result<Vec<Lyric>, Error> {
        Ok(lyric_lines(&self.call("getLyricsBySongId", &[("id", id)])?))
    }

    pub fn scrobble(&self, id: &str, submission: bool) {
        let _ = self.call("scrobble", &[("id", id), ("submission", if submission { "true" } else { "false" })]);
    }

    pub fn stream_url(&self, id: &str) -> String {
        self.url("stream", &[("id", id)])
    }

    pub fn cover(&self, id: &str, size: u32) -> Option<Vec<u8>> {
        let size = size.to_string();
        let mut response = self.agent.get(&self.url("getCoverArt", &[("id", id), ("size", &size)])).call().ok()?;
        response.body_mut().read_to_vec().ok()
    }
}

fn parse(text: &str) -> Result<serde_json::Value, Error> {
    let mut json: serde_json::Value = serde_json::from_str(text).map_err(|_| Error::Protocol)?;
    let body = json.get_mut("subsonic-response").map(serde_json::Value::take).ok_or(Error::Protocol)?;
    match body["status"].as_str() {
        Some("ok") => Ok(body),
        _ => Err(match body["error"]["code"].as_i64() {
            Some(40 | 41 | 44 | 50) => Error::Auth,
            _ => Error::Protocol,
        }),
    }
}

fn one<T: serde::de::DeserializeOwned>(value: &serde_json::Value) -> Result<T, Error> {
    serde_json::from_value(value.clone()).map_err(|_| Error::Protocol)
}

/// Un campo ausente es una lista vacía.
fn list<T: serde::de::DeserializeOwned>(value: &serde_json::Value) -> Result<Vec<T>, Error> {
    if value.is_null() {
        return Ok(Vec::new());
    }
    serde_json::from_value(value.clone()).map_err(|_| Error::Protocol)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn urls() {
        assert_eq!(normalize_url(" music.example.org/ "), "https://music.example.org");
        assert_eq!(normalize_url("http://nas.local:4533"), "http://nas.local:4533");
        let c = Client::new("music.example.org", "a b&c", "secreto");
        let url = c.stream_url("x/1");
        assert!(url.starts_with("https://music.example.org/rest/stream?u=a%20b%26c&t="));
        assert!(url.ends_with("&id=x%2F1"));
        assert!(!url.contains("secreto"));
    }

    #[test]
    fn lyrics() {
        let body = serde_json::json!({"lyricsList":{"structuredLyrics":[
            {"synced":false,"line":[{"value":"plain"}]},
            {"synced":true,"offset":500,"line":[{"start":1500,"value":"a"},{"start":200,"value":"b"}]}]}});
        let lines = lyric_lines(&body);
        assert_eq!((lines[0].start, lines[0].text.as_str()), (Some(1000), "a"));
        assert_eq!(lines[1].start, Some(0));
        assert!(lyric_lines(&serde_json::json!({})).is_empty());
    }

    #[test]
    fn responses() {
        assert!(parse(r#"{"subsonic-response":{"status":"ok"}}"#).is_ok());
        assert_eq!(parse(r#"{"subsonic-response":{"status":"failed","error":{"code":40}}}"#), Err(Error::Auth));
        assert_eq!(parse("<html>"), Err(Error::Protocol));
        assert!(list::<Album>(&serde_json::Value::Null).unwrap().is_empty());
    }
}
