//! Lo que la interfaz hace con las descargas.

use crate::downloads::{self, Group};
use crate::library::View;
use crate::{Album, App, Section, abs, background, clock, error_code};
use slint::{ModelRc, VecModel};
use std::rc::Rc;

impl App {
    fn account(&self, spoken: bool) -> String {
        let state = self.state.borrow();
        let c = &state.config;
        if spoken { format!("{}@{}", c.abs_user, c.abs_server) } else { format!("{}@{}", c.user, c.server) }
    }

    /// Solo al cerrar sesión a mano: una sesión caducada no borra nada.
    pub fn forget_spoken_downloads(&self) {
        let account = self.account(true);
        let mut state = self.state.borrow_mut();
        state.downloads.pending.clear();
        state.downloads.remove(|g| g.spoken() && g.account == account);
    }

    /// Estado del botón de descarga: 0 no está, 1 bajando, 2 descargado.
    pub fn download_state(&self, key: &str) -> i32 {
        let state = self.state.borrow();
        if state.downloading.contains(key) {
            1
        } else if state.downloads.group(key).is_some() {
            2
        } else {
            0
        }
    }

    pub fn show_download_button(&self) {
        let key = match self.main.get_page().as_str() {
            "album" => self.main.get_album().id.to_string(),
            "item" => self.state.borrow().item_id.clone(),
            _ => return,
        };
        self.main.set_download_state(self.download_state(&key));
    }

    fn finish_download(self: &Rc<Self>, key: String, result: Result<Group, crate::subsonic::Error>) {
        self.state.borrow_mut().downloading.remove(&key);
        match result {
            Ok(group) => self.state.borrow_mut().downloads.add(group),
            Err(e) => self.main.set_notice(error_code(e)),
        }
        self.show_download_button();
        self.show_items();
        if self.main.get_page() == "downloads" {
            self.show_downloads();
        }
    }

    /// Descarga o quita el álbum o la lista que se está viendo.
    pub fn toggle_download(self: &Rc<Self>) {
        if self.main.get_page() == "item" {
            return self.toggle_book_download();
        }
        let card = self.main.get_album();
        let key = card.id.to_string();
        match self.download_state(&key) {
            1 => {}
            2 => {
                self.state.borrow_mut().downloads.remove(|g| g.key == key);
                if card.kind == "download" {
                    return self.back();
                }
                self.show_download_button();
            }
            _ => {
                let Some(client) = self.state.borrow().client.clone() else { return };
                let songs = self.state.borrow().album_songs.clone();
                if songs.is_empty() {
                    return;
                }
                let group = Group {
                    kind: card.kind.to_string(),
                    key: key.clone(),
                    account: self.account(false),
                    title: card.title.to_string(),
                    subtitle: card.artist.to_string(),
                    songs,
                    ..Group::default()
                };
                let cover = card.cover.to_string();
                self.state.borrow_mut().downloading.insert(key.clone());
                self.show_download_button();
                background(
                    self,
                    move || downloads::music(&client, group, &cover),
                    move |app, result| app.finish_download(key, result),
                );
            }
        }
    }

    fn download_spoken(self: &Rc<Self>, group: Group, episode: Option<String>) {
        let Some(client) = self.state.borrow().abs.clone() else { return };
        let key = group.key.clone();
        let device = self.state.borrow().config.device.clone();
        self.state.borrow_mut().downloading.insert(key.clone());
        self.show_download_button();
        self.show_items();
        background(
            self,
            move || downloads::spoken(&client, group, episode.as_deref(), &device),
            move |app, result| app.finish_download(key, result),
        );
    }

    fn toggle_book_download(self: &Rc<Self>) {
        let group = {
            let state = self.state.borrow();
            let Some(detail) = state.detail.as_ref().filter(|d| !d.item.podcast) else { return };
            Group {
                kind: "book".into(),
                key: detail.item.id.clone(),
                title: detail.item.title.clone(),
                subtitle: detail.item.author.clone(),
                ..Group::default()
            }
        };
        match self.download_state(&group.key) {
            1 => {}
            2 => {
                self.state.borrow_mut().downloads.remove(|g| g.key == group.key);
                self.show_download_button();
            }
            _ => self.download_spoken(Group { account: self.account(true), ..group }, None),
        }
    }

    pub fn toggle_episode_download(self: &Rc<Self>, row: usize) {
        let (group, episode) = {
            let state = self.state.borrow();
            let Some(detail) = &state.detail else { return };
            let Some(e) = detail.episodes.get(row) else { return };
            let group = Group {
                kind: "episode".into(),
                key: format!("{}/{}", detail.item.id, e.id),
                title: e.title.clone(),
                subtitle: detail.item.title.clone(),
                ..Group::default()
            };
            (group, e.id.clone())
        };
        match self.download_state(&group.key) {
            1 => {}
            2 => {
                self.state.borrow_mut().downloads.remove(|g| g.key == group.key);
                self.show_items();
            }
            _ => self.download_spoken(Group { account: self.account(true), ..group }, Some(episode)),
        }
    }

    /// La ficha guardada de un libro o podcast, para cuando el servidor no responde.
    pub fn saved_detail(&self, id: &str) -> Option<abs::Detail> {
        let state = self.state.borrow();
        let groups: Vec<&Group> = state.downloads.groups.iter().filter(|g| g.spoken() && g.item() == id).collect();
        let first = groups.first()?;
        let podcast = first.kind == "episode";
        Some(abs::Detail {
            item: abs::Item {
                id: id.into(),
                podcast,
                title: if podcast { first.subtitle.clone() } else { first.title.clone() },
                author: if podcast { String::new() } else { first.subtitle.clone() },
                narrator: String::new(),
            },
            chapters: first
                .chapters
                .iter()
                .map(|(start, end, title)| abs::Chapter { start: *start, end: *end, title: title.clone() })
                .collect(),
            episodes: if podcast {
                groups
                    .iter()
                    .map(|g| abs::Episode {
                        id: g.key.split('/').nth(1).unwrap_or_default().into(),
                        title: g.title.clone(),
                        duration: g.duration,
                        published: 0,
                    })
                    .collect()
            } else {
                Vec::new()
            },
        })
    }

    pub fn show_downloads(&self) {
        let (music, spoken) = {
            let state = self.state.borrow();
            let mut music = Vec::new();
            let mut spoken: Vec<Album> = Vec::new();
            for group in &state.downloads.groups {
                let cover = if group.cover.is_empty() { String::new() } else { format!("dl:{}", group.cover) };
                if !group.spoken() {
                    music.push(Album {
                        kind: "download".into(),
                        id: group.key.as_str().into(),
                        title: group.title.as_str().into(),
                        artist: group.subtitle.as_str().into(),
                        cover: cover.into(),
                    });
                } else if !spoken.iter().any(|c| c.id == group.item()) {
                    // Los episodios de un podcast comparten tarjeta.
                    let title = if group.kind == "episode" { &group.subtitle } else { &group.title };
                    spoken.push(Album {
                        kind: "item".into(),
                        id: group.item().into(),
                        title: title.as_str().into(),
                        artist: if group.kind == "episode" { "".into() } else { group.subtitle.as_str().into() },
                        cover: cover.into(),
                    });
                }
            }
            (music, spoken)
        };
        let columns = self.state.borrow().columns.max(1);
        let mut out = Vec::new();
        for (title, cards) in
            [(self.say("Music", "Música"), music), (self.say("Audiobooks and podcasts", "Audiolibros y podcasts"), spoken)]
        {
            for (i, row) in cards.chunks(columns).enumerate() {
                out.push(Section {
                    title: if i == 0 { title.into() } else { "".into() },
                    albums: ModelRc::new(VecModel::from(row.to_vec())),
                });
            }
        }
        let note = if !self.state.borrow().downloading.is_empty() {
            self.say("Downloading…", "Descargando…")
        } else if out.is_empty() {
            self.say("Nothing downloaded yet.", "Todavía no has descargado nada.")
        } else {
            ""
        };
        self.main.set_sections_note(note.into());
        self.main.set_sections(ModelRc::new(VecModel::from(out)));
    }

    /// Las canciones de una descarga, sin preguntar al servidor.
    pub fn open_download(self: &Rc<Self>, card: Album) {
        let group = self.state.borrow().downloads.group(&card.id).cloned();
        let Some(group) = group else { return self.visit(View::Grid("downloads".into())) };
        self.new_view();
        self.main.set_album(card);
        self.main.set_album_page(Default::default());
        self.prepare("album");
        self.main.set_busy(false);
        let total: u32 = group.songs.iter().map(|s| s.duration).sum();
        let mut shown = self.main.get_album();
        shown.artist = if group.subtitle.is_empty() { clock(total as f64).into() } else { group.subtitle.as_str().into() };
        self.main.set_album(shown);
        self.state.borrow_mut().album_songs = group.songs;
        self.show_tracks();
        self.show_download_button();
    }

    /// Envía las posiciones de lo escuchado sin conexión, si el servidor no tiene algo más nuevo.
    pub fn send_pending(&self) {
        let (client, send) = {
            let mut state = self.state.borrow_mut();
            let Some(client) = state.abs.clone() else { return };
            if state.downloads.pending.is_empty() {
                return;
            }
            let pending = std::mem::take(&mut state.downloads.pending);
            state.downloads.save();
            let send: Vec<_> = pending
                .into_iter()
                .filter(|(key, p)| state.progress.get(key).is_none_or(|server| server.updated < p.updated))
                .collect();
            for (key, p) in &send {
                let fraction = if p.duration > 0.0 { p.position / p.duration } else { 0.0 };
                state
                    .progress
                    .insert(key.clone(), abs::Progress { fraction, finished: fraction > 0.995, updated: p.updated });
            }
            (client, send)
        };
        if send.is_empty() {
            return;
        }
        std::thread::spawn(move || {
            for (key, p) in send {
                if client.set_position(&key, p.position, p.duration).is_err() {
                    // Se vuelve a guardar para otra ocasión.
                    let _ = slint::invoke_from_event_loop(move || {
                        crate::with_app(|app| {
                            let mut state = app.state.borrow_mut();
                            state.downloads.pending.entry(key).or_insert(p);
                            state.downloads.save();
                        })
                    });
                }
            }
        });
    }
}
