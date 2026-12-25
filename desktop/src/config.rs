//! Ajustes en un JSON del usuario; la contraseña, solo en el llavero del sistema.

use serde::{Deserialize, Serialize};
use std::path::PathBuf;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(default)]
pub struct Config {
    pub server: String,
    pub user: String,
    pub volume: f32,
    /// ReplayGain: "no", "track" o "album".
    pub gain: String,
}

impl Default for Config {
    fn default() -> Self {
        Config { server: String::new(), user: String::new(), volume: 0.8, gain: "album".into() }
    }
}

fn dirs() -> Option<directories::ProjectDirs> {
    directories::ProjectDirs::from("dev", "jotnar", "skald")
}

pub fn cache_dir() -> Option<PathBuf> {
    dirs().map(|d| d.cache_dir().to_path_buf())
}

impl Config {
    fn path() -> Option<PathBuf> {
        dirs().map(|d| d.config_dir().join("config.json"))
    }

    pub fn load() -> Self {
        Self::path().and_then(|p| std::fs::read(p).ok()).and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default()
    }

    pub fn save(&self) {
        let Some(path) = Self::path() else { return };
        let Some(dir) = path.parent() else { return };
        if std::fs::create_dir_all(dir).is_ok()
            && let Ok(json) = serde_json::to_vec_pretty(self)
        {
            let _ = std::fs::write(path, json);
        }
    }

    fn entry(&self) -> Option<keyring::Entry> {
        keyring::Entry::new("dev.jotnar.skald", &format!("{}@{}", self.user, self.server)).ok()
    }

    pub fn password(&self) -> Option<String> {
        self.entry()?.get_password().ok()
    }

    pub fn set_password(&self, password: &str) -> bool {
        self.entry().is_some_and(|e| e.set_password(password).is_ok())
    }

    pub fn forget_password(&self) {
        if let Some(entry) = self.entry() {
            let _ = entry.delete_credential();
        }
    }
}
