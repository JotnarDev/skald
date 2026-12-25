//! Inicio y búsqueda en todo: música, audiolibros y podcasts.

use crate::library::{View, album_card};
use crate::{Album, App, Section, background, error_code, subsonic};
use slint::{ModelRc, VecModel};
use std::rc::Rc;

#[derive(Default)]
pub struct Home {
    pub recent: Vec<subsonic::Album>,
    pub newest: Vec<subsonic::Album>,
    pub frequent: Vec<subsonic::Album>,
}

fn item_card(item: &crate::abs::Item) -> Album {
    Album {
        kind: "item".into(),
        id: (&item.id).into(),
        title: (&item.title).into(),
        artist: (&item.author).into(),
        cover: format!("abs:{}", item.id).into(),
    }
}

/// Parte las tarjetas en filas; el título solo en la primera.
fn sections(title: &str, cards: Vec<Album>, columns: usize, rows: usize, into: &mut Vec<Section>) {
    for (i, row) in cards.chunks(columns.max(1)).take(rows).enumerate() {
        into.push(Section {
            title: if i == 0 { title.into() } else { "".into() },
            albums: ModelRc::new(VecModel::from(row.to_vec())),
        });
    }
}

impl App {
    pub fn load_home(self: &Rc<Self>) {
        self.show_home();
        self.load_songs();
        self.load_sessions();
        let Some(client) = self.state.borrow().client.clone() else { return };
        background(
            self,
            move || Home {
                recent: client.album_list("recent").unwrap_or_default(),
                newest: client.album_list("newest").unwrap_or_default(),
                frequent: client.album_list("frequent").unwrap_or_default(),
            },
            |app, home| {
                app.state.borrow_mut().home = home;
                if app.main.get_page() == "home" {
                    app.show_home();
                }
            },
        );
    }

    /// Libros y podcasts empezados, lo último primero. De un podcast cuenta su episodio más reciente.
    fn going(&self, filter: i32) -> Vec<Album> {
        let state = self.state.borrow();
        let mut going: Vec<(i64, Album)> = state
            .items
            .iter()
            .filter(|item| filter < 2 || item.podcast == (filter == 3))
            .filter_map(|item| {
                let prefix = format!("{}/", item.id);
                let updated = state
                    .progress
                    .iter()
                    .filter(|(key, p)| (**key == item.id || key.starts_with(&prefix)) && !p.finished && p.fraction > 0.0)
                    .map(|(_, p)| p.updated)
                    .max()?;
                Some((updated, item_card(item)))
            })
            .collect();
        going.sort_by_key(|(updated, _)| std::cmp::Reverse(*updated));
        going.into_iter().map(|g| g.1).collect()
    }

    pub fn show_home(&self) {
        self.recommend();
        let (replay_title, replay_text) = self.replay_teaser();
        let filter = {
            let state = self.state.borrow();
            // Las píldoras solo salen con las dos cuentas.
            if state.client.is_some() && state.abs.is_some() { state.home_filter } else { 0 }
        };
        let music = filter < 2;
        let going = self.going(filter);
        let mut tiles = Vec::new();
        let mut out = Vec::new();
        let mut note = "";
        {
            let state = self.state.borrow();
            let columns = state.columns;
            if music && state.client.is_some() {
                tiles.push(Album {
                    kind: "page".into(),
                    id: "favourites".into(),
                    title: self.say("Your favourites", "Tus favoritas").into(),
                    ..Album::default()
                });
                // Portadas distintas para que los mixes no parezcan el mismo.
                let mut used = std::collections::HashSet::new();
                let mixes: Vec<Album> = state
                    .mixes
                    .iter()
                    .map(|m| {
                        let fresh = m.songs.iter().map(|s| &s.cover_art).find(|c| !used.contains(*c));
                        let cover = fresh.or(m.songs.first().map(|s| &s.cover_art)).cloned().unwrap_or_default();
                        used.insert(cover.clone());
                        Album {
                            kind: "mix".into(),
                            id: (&m.id).into(),
                            title: (&m.title).into(),
                            artist: (&m.subtitle).into(),
                            cover: cover.into(),
                        }
                    })
                    .collect();
                tiles.extend(mixes.iter().take(1).cloned());
                let recent = state.home.recent.iter().map(|a| album_card(a, &a.artist));
                let room = 8usize.saturating_sub(tiles.len() + going.len().min(2));
                tiles.extend(recent.take(room));
                tiles.extend(going.iter().take(2).cloned());
                sections(self.say("Made for you", "Hecho para ti"), mixes, columns, 2, &mut out);
                let pick = |p: &crate::mix::Pick| Album {
                    kind: "album".into(),
                    id: (&p.id).into(),
                    title: (&p.name).into(),
                    artist: (&p.artist).into(),
                    cover: (&p.cover).into(),
                };
                let picks = state.picks.iter().map(pick).collect();
                sections(self.say("Albums to discover", "Álbumes por descubrir"), picks, columns, 1, &mut out);
                if let Some((artist, albums)) = &state.because {
                    let title = format!("{} {artist}", self.say("Because you listen to", "Porque escuchas"));
                    sections(&title, albums.iter().map(pick).collect(), columns, 1, &mut out);
                }
                if state.mixes.is_empty() && state.songs_loading {
                    note = self.say("Preparing your recommendations…", "Preparando tus recomendaciones…");
                }
            }
            sections(self.say("Continue listening", "Seguir escuchando"), going, columns, 1, &mut out);
            if music {
                for (title, albums) in [
                    (self.say("Recently played", "Escuchado hace poco"), &state.home.recent),
                    (self.say("Recently added", "Añadido hace poco"), &state.home.newest),
                    (self.say("Most played", "Lo que más escuchas"), &state.home.frequent),
                ] {
                    sections(title, albums.iter().map(|a| album_card(a, &a.artist)).collect(), columns, 1, &mut out);
                }
            } else {
                let all = state.items.iter().filter(|i| i.podcast == (filter == 3)).map(item_card).collect();
                let title = if filter == 3 {
                    self.say("Your podcasts", "Tus podcasts")
                } else {
                    self.say("Your audiobooks", "Tus audiolibros")
                };
                sections(title, all, columns, 4, &mut out);
            }
        }
        self.main.set_greeting(self.greeting().into());
        self.main.set_home_filter(filter);
        // Replay es de todo junto: solo sin filtrar.
        let replay = filter == 0;
        self.main.set_replay_title(if replay { replay_title.into() } else { Default::default() });
        self.main.set_replay_text(replay_text.into());
        self.main.set_home_note(note.into());
        self.main.set_tiles(ModelRc::new(VecModel::from(tiles)));
        self.main.set_sections_note("".into());
        self.main.set_sections(ModelRc::new(VecModel::from(out)));
    }

    pub fn search_all(self: &Rc<Self>, query: String) {
        let query = query.trim().to_string();
        if !query.is_empty() {
            self.visit(View::Search(query));
        }
    }

    pub fn open_search(self: &Rc<Self>, query: String) {
        let ticket = self.new_view();
        self.main.set_query(query.as_str().into());
        self.main.set_sections(ModelRc::default());
        self.main.set_sections_note("".into());
        self.prepare("search");
        let client = self.state.borrow().client.clone();
        let asked = query.clone();
        background(
            self,
            move || client.map(|c| c.search(&asked)).unwrap_or_else(|| Ok(Default::default())),
            move |app, result| {
                if app.state.borrow().view_ticket != ticket {
                    return;
                }
                app.main.set_busy(false);
                let found = result.unwrap_or_else(|e| {
                    app.main.set_notice(error_code(e));
                    Default::default()
                });
                let mut out = Vec::new();
                {
                    let state = app.state.borrow();
                    let columns = state.columns;
                    let artists = found.artist.iter().map(|a| crate::library::artist_card(a, String::new())).collect();
                    sections(app.say("Artists", "Artistas"), artists, columns, 1, &mut out);
                    let albums = found.album.iter().map(|a| album_card(a, &a.artist)).collect();
                    sections(app.say("Albums", "Álbumes"), albums, columns, 4, &mut out);
                    let needle = query.to_lowercase();
                    let spoken = state
                        .items
                        .iter()
                        .filter(|i| i.title.to_lowercase().contains(&needle) || i.author.to_lowercase().contains(&needle))
                        .map(item_card)
                        .collect();
                    sections(app.say("Audiobooks and podcasts", "Audiolibros y podcasts"), spoken, columns, 3, &mut out);
                }
                let nothing = out.is_empty() && found.song.is_empty();
                app.main
                    .set_sections_note(if nothing { app.say("Nothing found.", "No se encontró nada.") } else { "" }.into());
                app.main.set_sections(ModelRc::new(VecModel::from(out)));
                app.state.borrow_mut().album_songs = found.song;
                app.show_tracks();
            },
        );
    }
}
