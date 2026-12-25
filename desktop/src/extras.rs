//! Listas, búsqueda de canciones, cola y letra.

use crate::{Album, App, LyricLine, Track, background, clock, error_code, tags};
use slint::{Model, ModelRc, VecModel};
use std::rc::Rc;

impl App {
    pub fn load_playlists(self: &Rc<Self>) {
        self.load_songs();
        let Some(client) = self.state.borrow().client.clone() else { return };
        let empty = self.state.borrow().playlists.is_empty();
        self.playlist_names();
        if self.main.get_page() == "playlists" {
            self.main.set_busy(empty);
        }
        background(
            self,
            move || client.playlists(),
            |app, result| {
                if app.main.get_page() == "playlists" {
                    app.main.set_busy(false);
                }
                match result {
                    Ok(playlists) => {
                        app.state.borrow_mut().playlists = playlists;
                        app.playlist_names();
                        app.show_grid();
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    pub fn show_playlists(&self) {
        let cards: Vec<Album> = {
            let state = self.state.borrow();
            let filter = state.filter.to_lowercase();
            state
                .playlists
                .iter()
                .filter(|p| p.name.to_lowercase().contains(&filter))
                .map(|p| Album {
                    kind: "playlist".into(),
                    id: (&p.id).into(),
                    title: (&p.name).into(),
                    artist: clock(p.duration as f64).into(),
                    cover: (&p.cover_art).into(),
                })
                .collect()
        };
        let filter = self.state.borrow().filter.to_lowercase();
        let mut all = self.smart_cards(&filter);
        all.extend(cards);
        self.set_cards(all);
    }

    /// La lista abierta, si lo que se ve es una.
    fn open_playlist(&self) -> Option<(crate::subsonic::Client, String)> {
        let card = self.main.get_album();
        if self.main.get_page() != "album" || card.kind != "playlist" {
            return None;
        }
        Some((self.state.borrow().client.clone()?, card.id.to_string()))
    }

    pub fn rename_playlist(self: &Rc<Self>, name: String) {
        let Some((client, id)) = self.open_playlist() else { return };
        let name = name.trim().to_string();
        if name.is_empty() {
            return;
        }
        let new = name.clone();
        background(
            self,
            move || client.rename_playlist(&id, &new),
            move |app, result| match result {
                Ok(()) => {
                    let mut card = app.main.get_album();
                    card.title = name.into();
                    app.main.set_album(card);
                    app.load_playlists();
                }
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn delete_playlist(self: &Rc<Self>) {
        let Some((client, id)) = self.open_playlist() else { return };
        background(
            self,
            move || client.delete_playlist(&id),
            |app, result| match result {
                Ok(()) => app.go("playlists"),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn remove_from_playlist(self: &Rc<Self>, index: usize) {
        let Some((client, id)) = self.open_playlist() else { return };
        background(
            self,
            move || client.remove_from_playlist(&id, index),
            move |app, result| match result {
                Ok(()) => {
                    let mut state = app.state.borrow_mut();
                    if index < state.album_songs.len() {
                        state.album_songs.remove(index);
                    }
                    drop(state);
                    app.show_tracks();
                }
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn play_queue(&self, index: usize) {
        let Some(mpv) = &self.mpv else { return };
        if index < self.state.borrow().queue.len() {
            mpv.command(&["playlist-play-index", &index.to_string()]);
            mpv.set("pause", "no");
        }
    }

    pub fn show_queue(&self) {
        let tracks: Vec<Track> = {
            let state = self.state.borrow();
            state
                .queue
                .iter()
                .enumerate()
                .map(|(i, s)| Track {
                    title: (&s.title).into(),
                    artist: (&s.artist).into(),
                    length: clock(s.duration as f64).into(),
                    number: i as i32 + 1,
                    current: i == state.index,
                    favourite: !s.starred.is_empty(),
                    download: -1,
                })
                .collect()
        };
        let model = self.main.get_queue();
        if model.row_count() == tracks.len() {
            for (i, track) in tracks.into_iter().enumerate() {
                if model.row_data(i).as_ref() != Some(&track) {
                    model.set_row_data(i, track);
                }
            }
        } else {
            self.main.set_queue(ModelRc::new(VecModel::from(tracks)));
        }
    }

    /// Abre o cierra el panel lateral: 1 cola, 2 letra.
    pub fn toggle_panel(self: &Rc<Self>, panel: i32) {
        let next = if self.main.get_panel() == panel { 0 } else { panel };
        self.main.set_panel(next);
        match next {
            1 => self.show_queue(),
            2 => self.load_lyrics(),
            _ => {}
        }
    }

    pub fn load_lyrics(self: &Rc<Self>) {
        if self.main.get_panel() != 2 {
            return;
        }
        let (client, song, tags, lrclib) = {
            let state = self.state.borrow();
            (state.client.clone(), state.queue.get(state.index).cloned(), state.tags.clone(), state.config.lrclib)
        };
        let (Some(client), Some(song)) = (client, song) else { return };
        if self.state.borrow().lyrics_for == song.id {
            return;
        }
        let id = song.id.clone();
        {
            let mut state = self.state.borrow_mut();
            state.lyrics_for = id.clone();
            state.lyric_times.clear();
        }
        self.main.set_lyrics(ModelRc::default());
        self.main.set_lyric_line(-1);
        self.main.set_can_translate(false);
        self.main.set_lyrics_state(1);
        background(
            self,
            move || {
                let mut lines: Vec<(Option<u64>, String)> =
                    client.lyrics(&song.id).unwrap_or_default().into_iter().map(|l| (l.start, l.text)).collect();
                if lines.is_empty() && lrclib {
                    lines = tags::lrclib(&song.title, &song.artist, &song.album, song.duration);
                }
                let translation =
                    if lines.is_empty() { None } else { tags.translation(&song.artist, &song.album, &song.title) };
                let under = translation.map(|t| pair(&lines, &t)).unwrap_or_default();
                (lines, under)
            },
            move |app, (lines, under)| {
                if app.state.borrow().lyrics_for != id {
                    return;
                }
                app.main.set_lyrics_state(if lines.is_empty() { 2 } else { 0 });
                app.main.set_can_translate(under.iter().any(|t| !t.is_empty()));
                app.state.borrow_mut().lyric_times = lines.iter().filter_map(|l| l.0).collect();
                let shown: Vec<LyricLine> = lines
                    .into_iter()
                    .enumerate()
                    .map(|(i, (start, text))| LyricLine {
                        text: text.into(),
                        timed: start.is_some(),
                        translation: under.get(i).map(String::as_str).unwrap_or_default().into(),
                    })
                    .collect();
                app.main.set_lyrics(ModelRc::new(VecModel::from(shown)));
            },
        );
    }

    /// Marca la línea que suena.
    pub fn follow_lyrics(&self, elapsed: f64) {
        if self.main.get_panel() != 2 {
            return;
        }
        let now = (elapsed * 1000.0) as u64 + 200;
        let line = self.state.borrow().lyric_times.partition_point(|t| *t <= now) as i32 - 1;
        if self.main.get_lyric_line() != line {
            self.main.set_lyric_line(line);
        }
    }

    pub fn seek_lyric(&self, index: usize) {
        let time = self.state.borrow().lyric_times.get(index).copied();
        if let (Some(mpv), Some(time)) = (&self.mpv, time) {
            mpv.command(&["seek", &format!("{:.2}", time as f64 / 1000.0), "absolute"]);
        }
    }
}

/// La traducción de cada línea: por su marca de tiempo (con 30 ms de margen).
fn pair(lines: &[(Option<u64>, String)], translation: &tags::Translation) -> Vec<String> {
    lines
        .iter()
        .map(|(start, text)| {
            let Some(start) = start.filter(|_| !text.is_empty()) else { return String::new() };
            translation
                .lines
                .iter()
                .find(|l| (l.start - start as i64).abs() <= 30)
                .map(|l| l.text.trim().to_string())
                .unwrap_or_default()
        })
        .collect()
}
