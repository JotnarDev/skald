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

    pub fn show_home(&self) {
        let mut out = Vec::new();
        {
            let state = self.state.borrow();
            let columns = state.columns;
            // Libros y podcasts empezados; de un podcast cuenta su episodio más reciente.
            let mut going: Vec<(i64, Album)> = state
                .items
                .iter()
                .filter_map(|item| {
                    let prefix = format!("{}/", item.id);
                    let updated = state
                        .progress
                        .iter()
                        .filter(|(key, p)| (**key == item.id || key.starts_with(&prefix)) && !p.finished && p.fraction > 0.0)
                        .map(|(_, p)| p.updated)
                        .max()?;
                    let card = Album {
                        kind: "item".into(),
                        id: (&item.id).into(),
                        title: (&item.title).into(),
                        artist: (&item.author).into(),
                        cover: format!("abs:{}", item.id).into(),
                    };
                    Some((updated, card))
                })
                .collect();
            going.sort_by_key(|(updated, _)| std::cmp::Reverse(*updated));
            let going = going.into_iter().map(|g| g.1).collect();
            sections(self.say("Continue listening", "Seguir escuchando"), going, columns, 1, &mut out);
            for (title, albums) in [
                (self.say("Recently played", "Escuchado hace poco"), &state.home.recent),
                (self.say("Recently added", "Añadido hace poco"), &state.home.newest),
                (self.say("Most played", "Lo que más escuchas"), &state.home.frequent),
            ] {
                sections(title, albums.iter().map(|a| album_card(a, &a.artist)).collect(), columns, 1, &mut out);
            }
        }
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
                        .map(|i| Album {
                            kind: "item".into(),
                            id: (&i.id).into(),
                            title: (&i.title).into(),
                            artist: (&i.author).into(),
                            cover: format!("abs:{}", i.id).into(),
                        })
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
