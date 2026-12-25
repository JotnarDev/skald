//! Lo que sale de tener todas las canciones: recomendaciones de Inicio, listas inteligentes y Replay.

use crate::replay::{self, Period, Play};
use crate::smart::{self, KINDS, LIMITS, Rule, SORTS, SmartList};
use crate::subsonic::Song;
use crate::{
    Album, AlbumPageData, AlbumRow, App, Mark, ReplayData, SmartData, SmartRule, background, config, error_code, mix,
};
use chrono::{Datelike, Local, Timelike};
use slint::{ModelRc, SharedString, VecModel};
use std::path::PathBuf;
use std::rc::Rc;
use std::time::{Duration, Instant};

/// Cada cuánto se vuelven a pedir las canciones y las sesiones.
const SONGS_TTL: Duration = Duration::from_secs(30 * 60);
const SESSIONS_TTL: Duration = Duration::from_secs(10 * 60);

fn smart_file() -> Option<PathBuf> {
    config::data_dir().map(|d| d.join("smart.json"))
}

pub fn plays_file() -> Option<PathBuf> {
    config::data_dir().map(|d| d.join("replay.jsonl"))
}

pub fn load_smart(spanish: bool) -> Vec<SmartList> {
    smart::load(smart_file().as_deref(), spanish)
}

/// Cambia una vez al día: las recomendaciones no bailan entre una visita y otra.
pub fn today() -> u64 {
    Local::now().date_naive().num_days_from_ce() as u64
}

fn strings(values: impl IntoIterator<Item = String>) -> ModelRc<SharedString> {
    ModelRc::new(VecModel::from(values.into_iter().map(SharedString::from).collect::<Vec<_>>()))
}

impl App {
    /// Pide todas las canciones si no las hay o ya tienen un rato.
    pub fn load_songs(self: &Rc<Self>) {
        let client = {
            let mut state = self.state.borrow_mut();
            if state.songs_loading || state.songs_at.is_some_and(|at| at.elapsed() < SONGS_TTL) {
                return;
            }
            let Some(client) = state.client.clone() else { return };
            state.songs_loading = true;
            client
        };
        background(
            self,
            move || client.all_songs(),
            |app, result| {
                app.state.borrow_mut().songs_loading = false;
                match result {
                    Ok(songs) => {
                        {
                            let mut state = app.state.borrow_mut();
                            state.all_songs = songs;
                            state.songs_at = Some(Instant::now());
                            state.mixes_day = 0;
                        }
                        app.songs_arrived();
                    }
                    Err(e) => {
                        if matches!(app.main.get_page().as_str(), "smart-edit" | "playlists") {
                            app.main.set_notice(error_code(e));
                        }
                    }
                }
            },
        );
    }

    fn songs_arrived(self: &Rc<Self>) {
        match self.main.get_page().as_str() {
            "home" => self.show_home(),
            "playlists" => self.show_playlists(),
            "smart-edit" => self.preview_smart(),
            "album" if self.main.get_album().kind == "smart" => self.open_computed(self.main.get_album()),
            _ => {}
        }
    }

    /// Las recomendaciones se calculan una vez por tanda de canciones y por día.
    pub fn recommend(&self) {
        let mut state = self.state.borrow_mut();
        let day = today();
        if state.mixes_day == day || state.all_songs.is_empty() {
            return;
        }
        let now = Local::now().timestamp();
        state.mixes = mix::mixes(&state.all_songs, now, day, self.spanish);
        state.picks = mix::albums_to_discover(&state.all_songs, day);
        state.because = mix::because(&state.all_songs, day);
        state.mixes_day = day;
    }

    fn smart_list(&self, id: &str) -> Option<SmartList> {
        self.state.borrow().smart.iter().find(|l| l.id == id).cloned()
    }

    fn evaluate(&self, list: &SmartList) -> Vec<Song> {
        let state = self.state.borrow();
        list.evaluate(&state.all_songs, Local::now().timestamp(), smart::noise(today(), &list.id))
    }

    fn describe(&self, list: &SmartList) -> String {
        if list.rules.is_empty() {
            return self.say("Every song", "Todas las canciones").into();
        }
        let text = |r: &Rule| {
            let label = r.kind.label(self.spanish);
            if r.kind.has_value() { format!("{label}: {}", r.value) } else { label.into() }
        };
        list.rules.iter().map(text).collect::<Vec<_>>().join(" · ")
    }

    /// Tarjetas de las listas inteligentes, con la de crear otra por delante.
    pub fn smart_cards(&self, filter: &str) -> Vec<Album> {
        let lists = self.state.borrow().smart.clone();
        let new = Album {
            kind: "new-smart".into(),
            title: self.say("New smart list", "Nueva lista inteligente").into(),
            artist: self.say("Built from rules", "Se llena con reglas").into(),
            ..Album::default()
        };
        let cards = lists.iter().filter(|l| l.name.to_lowercase().contains(filter)).map(|list| {
            let songs = self.evaluate(list);
            let count = self.say("songs", "canciones");
            let loaded = self.state.borrow().songs_at.is_some();
            let line = if loaded { format!("{} {count}", songs.len()) } else { String::new() };
            Album {
                kind: "smart".into(),
                id: (&list.id).into(),
                title: (&list.name).into(),
                artist: format!("{} · {line}", self.say("Smart", "Inteligente")).trim_end_matches([' ', '·']).into(),
                cover: songs.first().map(|s| s.cover_art.clone()).unwrap_or_default().into(),
            }
        });
        filter.is_empty().then_some(new).into_iter().chain(cards).collect()
    }

    /// Un mix o una lista inteligente: sus canciones se calculan aquí, no se piden.
    fn computed_songs(&self, card: &Album) -> Vec<Song> {
        if card.kind == "smart" {
            return self.smart_list(&card.id).map(|l| self.evaluate(&l)).unwrap_or_default();
        }
        let state = self.state.borrow();
        state.mixes.iter().find(|m| m.id == card.id.as_str()).map(|m| m.songs.clone()).unwrap_or_default()
    }

    pub fn open_computed(self: &Rc<Self>, mut card: Album) {
        if let Some(list) = self.smart_list(&card.id).filter(|_| card.kind == "smart") {
            card.title = (&list.name).into();
            card.artist = self.describe(&list).into();
        }
        self.new_view();
        self.load_songs();
        let songs = self.computed_songs(&card);
        let waiting = songs.is_empty() && self.state.borrow().songs_loading;
        card.cover = songs.first().map(|s| s.cover_art.clone()).unwrap_or_default().into();
        self.main.set_album(card);
        self.main.set_album_page(AlbumPageData::default());
        self.prepare("album");
        self.main.set_busy(waiting);
        self.state.borrow_mut().album_songs = songs;
        self.show_tracks();
    }

    /// El botón de reproducir de una tarjeta: sin abrirla.
    pub fn play_card(self: &Rc<Self>, card: Album) {
        let kind = card.kind.to_string();
        match kind.as_str() {
            "mix" | "smart" => self.play_songs(self.computed_songs(&card), 0),
            "album" | "playlist" => {
                let Some(client) = self.state.borrow().client.clone() else { return };
                let id = card.id.to_string();
                background(
                    self,
                    move || match kind.as_str() {
                        "playlist" => client.playlist_songs(&id),
                        _ => client.album(&id).map(|a| a.song),
                    },
                    |app, result| match result {
                        Ok(songs) => app.play_songs(songs, 0),
                        Err(e) => app.main.set_notice(error_code(e)),
                    },
                );
            }
            _ => self.open_card(card),
        }
    }

    /// Guarda en el servidor lo que se ve de un mix o una lista inteligente.
    pub fn save_as_playlist(self: &Rc<Self>) {
        let Some(client) = self.state.borrow().client.clone() else { return };
        let name = self.main.get_album().title.to_string();
        // Van en la dirección de la petición: con más de unos cientos, el servidor la rechaza.
        let ids: Vec<String> = self.state.borrow().album_songs.iter().take(500).map(|s| s.id.clone()).collect();
        if ids.is_empty() {
            return;
        }
        background(
            self,
            move || client.create_playlist(&name, &ids),
            |app, result| match result {
                Ok(()) => app.go("playlists"),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn new_smart(self: &Rc<Self>) {
        let name = self.say("My list", "Mi lista").to_string();
        let list = SmartList::new(&name, Vec::new(), Default::default(), 50);
        let card = Album { kind: "smart".into(), id: (&list.id).into(), title: (&list.name).into(), ..Album::default() };
        self.state.borrow_mut().smart.push(list);
        self.save_smart();
        self.visit(crate::library::View::Songs(card));
        self.edit_smart();
    }

    fn save_smart(&self) {
        if let Some(path) = smart_file() {
            smart::save(&path, &self.state.borrow().smart);
        }
    }

    /// Abre el editor de la lista que se está viendo.
    pub fn edit_smart(self: &Rc<Self>) {
        let id = self.main.get_album().id.to_string();
        let Some(list) = self.smart_list(&id) else { return };
        self.new_view();
        self.state.borrow_mut().smart_id = id;
        self.show_smart_form(&list);
        let kinds = KINDS.iter().map(|k| k.label(self.spanish).to_string());
        self.main.set_smart_kinds(strings([self.say("Add a rule…", "Añadir regla…").to_string()].into_iter().chain(kinds)));
        let sorts = [
            ("Random", "Aleatorio"),
            ("Most played", "Más escuchadas"),
            ("Least played", "Menos escuchadas"),
            ("Recently added", "Añadidas hace poco"),
            ("Recently played", "Escuchadas hace poco"),
            ("Top rated", "Mejor valoradas"),
            ("Year", "Año"),
            ("Title", "Título"),
        ];
        self.main.set_smart_sorts(strings(sorts.map(|(en, es)| self.say(en, es).to_string())));
        let songs = self.say("songs", "canciones");
        let limits = LIMITS.map(|n| match n {
            0 => self.say("No limit", "Sin límite").to_string(),
            n => format!("{n} {songs}"),
        });
        self.main.set_smart_limits(strings(limits));
        self.prepare("smart-edit");
        self.main.set_busy(false);
        self.preview_smart();
    }

    fn show_smart_form(&self, list: &SmartList) {
        self.main.set_smart(SmartData {
            name: (&list.name).into(),
            sort: SORTS.iter().position(|s| *s == list.sort).unwrap_or(0) as i32,
            limit: LIMITS.iter().position(|n| *n == list.limit).unwrap_or(1) as i32,
        });
        let rules: Vec<SmartRule> = list
            .rules
            .iter()
            .map(|r| SmartRule {
                label: r.kind.label(self.spanish).into(),
                value: (&r.value).into(),
                has_value: r.kind.has_value(),
            })
            .collect();
        self.main.set_smart_rules(ModelRc::new(VecModel::from(rules)));
    }

    fn preview_smart(&self) {
        let id = self.state.borrow().smart_id.clone();
        let Some(list) = self.smart_list(&id) else { return };
        let songs = self.evaluate(&list);
        let found = if self.state.borrow().songs_at.is_none() {
            self.say("Loading your songs…", "Cargando tus canciones…").to_string()
        } else {
            format!("{} {}", songs.len(), self.say("songs", "canciones"))
        };
        self.main.set_smart_found(found.into());
        self.state.borrow_mut().album_songs = songs;
        self.show_tracks();
    }

    /// Cambia la lista del editor. `form`: rehacer el formulario (al añadir o quitar reglas; al
    /// teclear no, o se perdería el cursor).
    pub fn change_smart(&self, form: bool, change: impl FnOnce(&mut SmartList)) {
        let list = {
            let mut state = self.state.borrow_mut();
            let id = state.smart_id.clone();
            let Some(list) = state.smart.iter_mut().find(|l| l.id == id) else { return };
            change(list);
            list.clone()
        };
        self.save_smart();
        if form {
            self.show_smart_form(&list);
        }
        self.preview_smart();
    }

    pub fn delete_smart(self: &Rc<Self>) {
        let id = self.state.borrow().smart_id.clone();
        self.state.borrow_mut().smart.retain(|l| l.id != id);
        self.save_smart();
        self.go("playlists");
    }

    /// Apunta en Replay lo que sonaba, si sonó lo suficiente. Se puede llamar más de una vez.
    pub fn commit_play(&self) {
        let play = {
            let mut state = self.state.borrow_mut();
            let Some((song, at)) = state.current_play.take() else { return };
            if !replay::counts(state.listened, song.duration) {
                return;
            }
            Play {
                id: song.id,
                title: song.title,
                artist: song.artist,
                artist_id: song.artist_id,
                album: song.album,
                album_id: song.album_id,
                cover: song.cover_art,
                duration: song.duration,
                at,
                ms: (state.listened * 1000.0) as u64,
            }
        };
        if let Some(path) = plays_file() {
            replay::append(&path, &play);
        }
        self.state.borrow_mut().plays.push(play);
    }

    /// El tiempo de audiolibros y podcasts lo lleva Audiobookshelf.
    pub fn load_sessions(self: &Rc<Self>) {
        let client = {
            let mut state = self.state.borrow_mut();
            if state.sessions_at.is_some_and(|at| at.elapsed() < SESSIONS_TTL) {
                return;
            }
            let Some(client) = state.abs.clone() else { return };
            state.sessions_at = Some(Instant::now());
            client
        };
        background(
            self,
            move || client.listening_sessions(),
            |app, result| {
                if app.state.borrow().abs.is_none() {
                    return;
                }
                match result {
                    Ok(sessions) => app.state.borrow_mut().sessions = sessions,
                    Err(_) => app.state.borrow_mut().sessions_at = None,
                }
                match app.main.get_page().as_str() {
                    "home" => app.show_home(),
                    "replay" => app.show_replay(),
                    _ => {}
                }
            },
        );
    }

    fn month(&self) -> &str {
        const MONTHS: [(&str, &str); 12] = [
            ("January", "enero"),
            ("February", "febrero"),
            ("March", "marzo"),
            ("April", "abril"),
            ("May", "mayo"),
            ("June", "junio"),
            ("July", "julio"),
            ("August", "agosto"),
            ("September", "septiembre"),
            ("October", "octubre"),
            ("November", "noviembre"),
            ("December", "diciembre"),
        ];
        let (en, es) = MONTHS[Local::now().month0() as usize % 12];
        self.say(en, es)
    }

    pub fn greeting(&self) -> &str {
        match Local::now().hour() {
            5..12 => self.say("Good morning", "Buenos días"),
            12..20 => self.say("Good afternoon", "Buenas tardes"),
            _ => self.say("Good evening", "Buenas noches"),
        }
    }

    /// Título y texto de la tarjeta de Replay en Inicio; vacíos si este mes no hay nada.
    pub fn replay_teaser(&self) -> (String, String) {
        let state = self.state.borrow();
        let month = replay::summarize(&state.plays, &state.sessions, Period::Month, &Local::now());
        let minutes = month.music_minutes + month.spoken_minutes;
        if minutes == 0 {
            return Default::default();
        }
        let title = format!("{} {}", self.say("Your Replay:", "Tu Replay de"), self.month());
        let mut text = format!("{minutes} {}", self.say("minutes listened", "minutos escuchados"));
        if let Some(artist) = month.top_artists.first() {
            text = format!("{text} · {} {}", self.say("top artist:", "tu artista:"), artist.name);
        }
        (title, text)
    }

    pub fn show_replay(&self) {
        let chosen = self.state.borrow().replay_period;
        let period = [Period::Week, Period::Month, Period::Year, Period::All][chosen.clamp(0, 3) as usize];
        let now = Local::now();
        let (summary, songs, counts) = {
            let state = self.state.borrow();
            let summary = replay::summarize(&state.plays, &state.sessions, period, &now);
            let known: std::collections::HashMap<&str, &Song> = state.all_songs.iter().map(|s| (s.id.as_str(), s)).collect();
            let songs: Vec<Song> = summary
                .top_songs
                .iter()
                .map(|(p, _)| {
                    known.get(p.id.as_str()).map(|s| (*s).clone()).unwrap_or_else(|| Song {
                        id: p.id.clone(),
                        title: p.title.clone(),
                        artist: p.artist.clone(),
                        artist_id: p.artist_id.clone(),
                        album: p.album.clone(),
                        album_id: p.album_id.clone(),
                        cover_art: p.cover.clone(),
                        duration: p.duration,
                        ..Song::default()
                    })
                })
                .collect();
            let counts: Vec<usize> = summary.top_songs.iter().map(|(_, n)| *n).collect();
            (summary, songs, counts)
        };
        let title = match period {
            Period::Week => self.say("This week", "Esta semana").to_string(),
            Period::Month => self.month().to_string(),
            Period::Year => chrono::Datelike::year(&now).to_string(),
            Period::All => self.say("All time", "Desde siempre").to_string(),
        };
        let change = summary.change.map(|c| {
            let before = match period {
                Period::Week => self.say("last week", "la semana pasada"),
                Period::Month => self.say("last month", "el mes pasado"),
                _ => self.say("last year", "el año pasado"),
            };
            let word = if c < 0 { self.say("less than", "menos que") } else { self.say("more than", "más que") };
            format!("{}% {word} {before}", c.unsigned_abs())
        });
        let mut parts = vec![
            (summary.songs, self.say("plays", "reproducciones")),
            (summary.artists, self.say("artists", "artistas")),
            (summary.albums, self.say("albums", "álbumes")),
            (summary.books, self.say("books", "libros")),
            (summary.episodes, self.say("episodes", "episodios")),
        ];
        parts.retain(|p| p.0 > 0);
        let peak = summary.clock.iter().copied().max().unwrap_or(0);
        let hour = summary.clock.iter().position(|v| *v == peak).unwrap_or(0);
        let minutes = summary.music_minutes + summary.spoken_minutes;
        self.main.set_replay(ReplayData {
            title: title.into(),
            minutes: format!("{minutes} {}", self.say("min", "min")).into(),
            change: change.unwrap_or_default().into(),
            counts: parts.iter().map(|(n, what)| format!("{n} {what}")).collect::<Vec<_>>().join(" · ").into(),
            peak: format!("{} {hour}:00", self.say("You listen the most around", "Cuando más escuchas: a las")).into(),
            empty: minutes == 0 && summary.songs == 0,
            clock: ModelRc::new(VecModel::from(
                summary.clock.iter().map(|v| *v as f32 / peak.max(1) as f32).collect::<Vec<_>>(),
            )),
        });
        self.main.set_replay_period(chosen);
        let columns = self.state.borrow().columns.max(1);
        let artists: Vec<Album> = summary
            .top_artists
            .iter()
            .filter(|a| !a.id.is_empty())
            .take(columns)
            .map(|a| Album {
                kind: "artist".into(),
                id: (&a.id).into(),
                title: (&a.name).into(),
                artist: format!("{} min", a.minutes).into(),
                cover: (&a.cover).into(),
            })
            .collect();
        let row = (!artists.is_empty()).then(|| AlbumRow { albums: ModelRc::new(VecModel::from(artists)) });
        self.main.set_replay_artists(ModelRc::new(VecModel::from(row.into_iter().collect::<Vec<_>>())));
        let spoken: Vec<Mark> = summary
            .spoken
            .iter()
            .take(10)
            .map(|s| Mark {
                title: (&s.title).into(),
                time: format!("{} min · {}", (s.seconds / 60.0).round(), s.author).into(),
            })
            .collect();
        self.main.set_replay_spoken(ModelRc::new(VecModel::from(spoken)));
        {
            let mut state = self.state.borrow_mut();
            state.album_songs = songs;
            state.top_counts = counts;
        }
        self.show_tracks();
    }
}
