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
    pub abs_server: String,
    pub abs_user: String,
    /// Identificador de este equipo para Audiobookshelf.
    pub device: String,
    /// Velocidad de audiolibros y podcasts.
    pub speed: f32,
    /// Dirección de Music Tags; vacía = el mismo equipo que la música.
    pub tags_url: String,
    pub logos: bool,
    pub lrclib: bool,
    pub translate: bool,
    /// Ajuste del ecualizador (0 = plano) y las bandas del personalizado.
    pub eq: i32,
    pub eq_gains: [f32; 10],
}

impl Default for Config {
    fn default() -> Self {
        Config {
            server: String::new(),
            user: String::new(),
            volume: 0.8,
            gain: "album".into(),
            abs_server: String::new(),
            abs_user: String::new(),
            device: String::new(),
            speed: 1.0,
            tags_url: String::new(),
            logos: true,
            lrclib: false,
            translate: true,
            eq: 0,
            eq_gains: [0.0; 10],
        }
    }
}

fn dirs() -> Option<directories::ProjectDirs> {
    directories::ProjectDirs::from("dev", "jotnar", "skald")
}

pub fn data_dir() -> Option<PathBuf> {
    dirs().map(|d| d.data_dir().to_path_buf())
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

    fn tags_entry() -> Option<keyring::Entry> {
        keyring::Entry::new("dev.jotnar.skald", "tags").ok()
    }

    pub fn tags_token(&self) -> String {
        Self::tags_entry().and_then(|e| e.get_password().ok()).unwrap_or_default()
    }

    pub fn set_tags_token(&self, token: &str) -> bool {
        let Some(entry) = Self::tags_entry() else { return token.is_empty() };
        if token.is_empty() {
            let _ = entry.delete_credential();
            true
        } else {
            entry.set_password(token).is_ok()
        }
    }

    /// De Audiobookshelf no se guarda la contraseña, solo los tokens.
    fn abs_entry(&self) -> Option<keyring::Entry> {
        keyring::Entry::new("dev.jotnar.skald", &format!("abs:{}@{}", self.abs_user, self.abs_server)).ok()
    }

    pub fn tokens(&self) -> Option<crate::abs::Tokens> {
        serde_json::from_str(&self.abs_entry()?.get_password().ok()?).ok()
    }

    pub fn set_tokens(&self, tokens: &crate::abs::Tokens) -> bool {
        let Ok(json) = serde_json::to_string(tokens) else { return false };
        self.abs_entry().is_some_and(|e| e.set_password(&json).is_ok())
    }

    pub fn forget_tokens(&self) {
        if let Some(entry) = self.abs_entry() {
            let _ = entry.delete_credential();
        }
    }
}
