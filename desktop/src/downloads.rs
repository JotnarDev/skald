//! Descargas para escuchar sin conexión, y las posiciones que quedaron por enviar.
//!
//! Los archivos viven en la carpeta de datos del usuario. De cada grupo se guarda lo justo para
//! reproducirlo sin servidor; nunca direcciones con credenciales.

use crate::abs;
use crate::subsonic::{self, Song};
use md5::{Digest, Md5};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct Part {
    pub file: String,
    pub offset: f64,
    pub duration: f64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct Group {
    /// "album", "playlist", "book" o "episode".
    pub kind: String,
    /// Id del álbum o lista; en audio hablado, `item` o `item/episodio`.
    pub key: String,
    /// De qué cuenta es: al cerrar su sesión se borra.
    pub account: String,
    pub title: String,
    pub subtitle: String,
    pub cover: String,
    pub songs: Vec<Song>,
    pub parts: Vec<Part>,
    pub duration: f64,
    /// (inicio, fin, título)
    pub chapters: Vec<(f64, f64, String)>,
}

impl Group {
    pub fn spoken(&self) -> bool {
        matches!(self.kind.as_str(), "book" | "episode")
    }

    pub fn item(&self) -> &str {
        self.key.split('/').next().unwrap_or(&self.key)
    }
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, Default)]
#[serde(default)]
pub struct Pending {
    pub position: f64,
    pub duration: f64,
    pub updated: i64,
}

#[derive(Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Library {
    pub groups: Vec<Group>,
    pub pending: HashMap<String, Pending>,
}

pub fn dir() -> Option<PathBuf> {
    crate::config::data_dir().map(|d| d.join("downloads"))
}

/// El nombre en disco no depende de lo que diga el servidor.
fn name_of(kind: &str, id: &str, extension: &str) -> String {
    let hash: String = Md5::digest(id.as_bytes()).iter().map(|b| format!("{b:02x}")).collect();
    format!("{kind}-{hash}.{extension}")
}

pub fn path(file: &str) -> Option<String> {
    let path = dir()?.join(file);
    path.is_file().then(|| path.to_string_lossy().into_owned())
}

impl Library {
    pub fn load() -> Self {
        let file = dir().map(|d| d.join("index.json"));
        file.and_then(|f| std::fs::read(f).ok()).and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default()
    }

    pub fn save(&self) {
        let Some(dir) = dir() else { return };
        let Ok(json) = serde_json::to_vec(self) else { return };
        let part = dir.join("index.part");
        if std::fs::create_dir_all(&dir).is_ok() && std::fs::write(&part, json).is_ok() {
            let _ = std::fs::rename(part, dir.join("index.json"));
        }
    }

    pub fn group(&self, key: &str) -> Option<&Group> {
        self.groups.iter().find(|g| g.key == key)
    }

    pub fn song_file(&self, id: &str) -> Option<String> {
        path(&name_of("m", id, "audio")).filter(|_| self.groups.iter().any(|g| g.songs.iter().any(|s| s.id == id)))
    }

    /// Añade o sustituye.
    pub fn add(&mut self, group: Group) {
        self.groups.retain(|g| g.key != group.key);
        self.groups.push(group);
        self.save();
    }

    /// Quita los grupos que cumplan y borra los archivos que ya no use ningún otro.
    pub fn remove(&mut self, gone: impl Fn(&Group) -> bool) {
        let (removed, kept): (Vec<Group>, Vec<Group>) = std::mem::take(&mut self.groups).into_iter().partition(gone);
        self.groups = kept;
        let used: std::collections::HashSet<String> = self.groups.iter().flat_map(files).collect();
        if let Some(dir) = dir() {
            for file in removed.iter().flat_map(files).filter(|f| !used.contains(f)) {
                let _ = std::fs::remove_file(dir.join(file));
            }
        }
        self.save();
    }
}

fn files(group: &Group) -> Vec<String> {
    let songs = group.songs.iter().map(|s| name_of("m", &s.id, "audio"));
    let parts = group.parts.iter().map(|p| p.file.clone());
    songs.chain(parts).chain([group.cover.clone()]).filter(|f| !f.is_empty()).collect()
}

/// Baja a un archivo temporal y lo renombra; una respuesta de error no se guarda como audio.
fn fetch(url: &str, authorization: Option<&str>, target: &Path) -> Result<(), subsonic::Error> {
    if target.is_file() {
        return Ok(());
    }
    let agent: ureq::Agent = ureq::Agent::config_builder()
        .timeout_connect(Some(std::time::Duration::from_secs(20)))
        .timeout_recv_body(Some(std::time::Duration::from_secs(3600)))
        .build()
        .into();
    let mut request = agent.get(url);
    if let Some(value) = authorization {
        request = request.header("authorization", value);
    }
    let mut response = request.call().map_err(|_| subsonic::Error::Network)?;
    let kind = response.headers().get("content-type").and_then(|v| v.to_str().ok()).unwrap_or("");
    if kind.starts_with("text/") || kind.starts_with("application/json") || kind.starts_with("application/xml") {
        return Err(subsonic::Error::Protocol);
    }
    let part = target.with_extension("part");
    let mut file = std::fs::File::create(&part).map_err(|_| subsonic::Error::Protocol)?;
    let copied = std::io::copy(&mut response.body_mut().as_reader(), &mut file);
    if copied.is_err() || std::fs::rename(&part, target).is_err() {
        let _ = std::fs::remove_file(&part);
        return Err(subsonic::Error::Network);
    }
    Ok(())
}

fn prepared() -> Result<PathBuf, subsonic::Error> {
    let dir = dir().ok_or(subsonic::Error::Protocol)?;
    std::fs::create_dir_all(&dir).map_err(|_| subsonic::Error::Protocol)?;
    Ok(dir)
}

fn save_cover(dir: &Path, key: &str, bytes: Option<Vec<u8>>) -> String {
    let name = name_of("c", key, "img");
    match bytes {
        Some(bytes) if std::fs::write(dir.join(&name), &bytes).is_ok() => name,
        _ => String::new(),
    }
}

/// `group` trae los datos y las canciones; aquí se bajan los archivos.
pub fn music(client: &subsonic::Client, mut group: Group, cover: &str) -> Result<Group, subsonic::Error> {
    let dir = prepared()?;
    for song in &group.songs {
        fetch(&client.stream_url(&song.id), None, &dir.join(name_of("m", &song.id, "audio")))?;
    }
    group.cover = save_cover(&dir, &group.key, client.cover(cover, 640));
    Ok(group)
}

/// Un libro o un episodio: la sesión solo sirve para saber sus archivos y se cierra sin posición.
pub fn spoken(
    client: &abs::Client,
    mut group: Group,
    episode: Option<&str>,
    device: &str,
) -> Result<Group, subsonic::Error> {
    let dir = prepared()?;
    let item = group.item().to_string();
    let session = client.play(&item, episode, device)?;
    client.discard(&session.id);
    for (i, track) in session.tracks.iter().enumerate() {
        let file = name_of("s", &format!("{}/{i}", group.key), "audio");
        let header = client.authorization();
        let bearer = header.strip_prefix("Authorization: ").unwrap_or_default();
        // El token, solo al propio servidor.
        let auth = track.url.starts_with(&format!("{}/", client.base)).then_some(bearer);
        fetch(&track.url, auth, &dir.join(&file))?;
        group.parts.push(Part { file, offset: track.offset, duration: track.duration });
    }
    group.duration = session.duration;
    group.chapters = session.chapters.iter().map(|c| (c.start, c.end, c.title.clone())).collect();
    group.cover = save_cover(&dir, &group.key, client.cover(&item, 640));
    Ok(group)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn names_do_not_follow_the_server() {
        let name = name_of("m", "../../etc/passwd", "audio");
        assert!(name.starts_with("m-") && !name.contains('/'));
        let group = Group { key: "libro/ep1".into(), ..Group::default() };
        assert_eq!(group.item(), "libro");
    }
}
