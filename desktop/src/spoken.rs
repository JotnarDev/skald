//! Audiolibros y podcasts: biblioteca, reproducción y sincronización con Audiobookshelf.
//!
//! Regla: solo se envía una posición que mpv ha confirmado. Si un archivo no carga, la sesión
//! se cierra sin ella, para no pisar el progreso guardado en el servidor.

use crate::{App, Source, Track, abs, background, clock, error_code, is_local, subsonic};
use slint::{Model, ModelRc, VecModel};
use std::rc::Rc;
use std::time::{Duration, Instant};

pub const SPEEDS: [f32; 6] = [1.0, 1.2, 1.5, 1.7, 2.0, 0.8];
const SLEEP_MINUTES: [i32; 5] = [0, 15, 30, 45, 60];
/// Cada cuánto escuchado se guarda la posición.
const SYNC_EVERY: f64 = 15.0;
pub const BACK: f64 = 10.0;
pub const FORWARD: f64 = 30.0;

pub struct Spoken {
    pub session: abs::Session,
    client: abs::Client,
    /// `item` o `item/episodio`, como en el mapa de progreso.
    pub key: String,
    track: usize,
    /// Posición dentro de la pista que mpv todavía no ha confirmado, y desde cuándo.
    pending: Option<(f64, Instant)>,
    /// Última posición confirmada, en segundos del libro entero.
    pub position: f64,
    confirmed: bool,
    seeked: bool,
    listened: f64,
    playing: bool,
    header: String,
}

impl Spoken {
    /// El capítulo que suena, o el libro entero: lo que abarca la barra de progreso.
    pub fn span(&self) -> (f64, f64, Option<&str>) {
        let chapter = self.session.chapters.iter().rev().find(|c| self.position >= c.start - 0.5);
        match chapter {
            Some(c) if c.end > c.start => (c.start, c.end, Some(c.title.as_str())),
            _ => (0.0, self.session.duration, None),
        }
    }

    fn track_at(&self, position: f64) -> usize {
        self.session.tracks.iter().rposition(|t| position >= t.offset - 0.01).unwrap_or(0)
    }

    /// Lo que hay que mandar al cerrar: la posición solo si es de fiar y ha cambiado.
    fn closing(&self) -> Box<dyn FnOnce() + Send> {
        let (client, id) = (self.client.clone(), self.session.id.clone());
        let (position, listened, duration) = (self.position, self.listened, self.session.duration);
        let report = self.confirmed && (listened > 0.0 || self.seeked);
        // Sin sesión (sin conexión) no hay nada que decirle al servidor.
        if id.is_empty() {
            return Box::new(|| {});
        }
        Box::new(move || {
            if report {
                let _ = client.sync(&id, position, listened, duration, true);
            } else {
                client.discard(&id);
            }
        })
    }
}

fn now_ms() -> i64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map_or(0, |d| d.as_millis() as i64)
}

fn date(ms: i64) -> String {
    if ms <= 0 {
        return String::new();
    }
    // Días desde 1970 a año-mes-día (calendario gregoriano).
    let z = ms.div_euclid(86_400_000) + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z - era * 146_097;
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let day = doy - (153 * mp + 2) / 5 + 1;
    let month = if mp < 10 { mp + 3 } else { mp - 9 };
    let year = yoe + era * 400 + i64::from(month <= 2);
    format!("{year}-{month:02}-{day:02}")
}

fn percent(progress: Option<&abs::Progress>) -> String {
    match progress {
        Some(p) if p.finished => "✓".into(),
        Some(p) if p.fraction > 0.0 => format!("{:.0} %", (p.fraction * 100.0).clamp(1.0, 99.0)),
        _ => String::new(),
    }
}

fn join(parts: &[&str]) -> String {
    parts.iter().filter(|p| !p.is_empty()).copied().collect::<Vec<_>>().join(" · ")
}

impl App {
    fn keyring_tokens(&self) -> impl Fn(&abs::Tokens) + Send + Sync + 'static {
        let config = self.state.borrow().config.clone();
        move |tokens| {
            config.set_tokens(tokens);
        }
    }

    pub fn connect_abs(self: &Rc<Self>) {
        let server = subsonic::normalize_url(&self.main.get_abs_server());
        let user = self.main.get_abs_user().trim().to_string();
        let password = self.main.get_abs_password().to_string();
        if server.is_empty() || user.is_empty() || password.is_empty() || self.main.get_busy() {
            return;
        }
        if server.starts_with("http://") && !is_local(&server) && self.state.borrow().http_confirmed != server {
            self.state.borrow_mut().http_confirmed = server;
            self.main.set_notice(4);
            return;
        }
        self.main.set_busy(true);
        self.main.set_notice(0);
        let (url, name) = (server.clone(), user.clone());
        background(
            self,
            move || abs::login(&url, &name, &password),
            move |app, result| {
                app.main.set_busy(false);
                match result {
                    Ok(tokens) => {
                        {
                            let mut state = app.state.borrow_mut();
                            state.config.abs_server = server.clone();
                            state.config.abs_user = user.clone();
                            state.config.save();
                        }
                        app.main.set_abs_server((&server).into());
                        app.main.set_abs_password("".into());
                        let config = app.state.borrow().config.clone();
                        let saved = tokens.clone();
                        background(
                            app,
                            move || config.set_tokens(&saved),
                            |app, ok| {
                                if !ok {
                                    app.main.set_notice(6);
                                }
                            },
                        );
                        app.start_abs(tokens);
                        app.go("home");
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    pub fn start_abs(self: &Rc<Self>, tokens: abs::Tokens) {
        let server = self.state.borrow().config.abs_server.clone();
        let client = abs::Client::new(&server, tokens, self.keyring_tokens());
        self.state.borrow_mut().abs = Some(client);
        self.main.set_has_abs(true);
        self.load_library();
    }

    pub fn load_library(self: &Rc<Self>) {
        let Some(client) = self.state.borrow().abs.clone() else { return };
        self.state.borrow_mut().library_loading = true;
        self.show_library();
        background(
            self,
            move || Ok::<_, subsonic::Error>((client.items()?, client.progress()?)),
            |app, result| {
                app.state.borrow_mut().library_loading = false;
                match result {
                    Ok((items, progress)) => {
                        let mut state = app.state.borrow_mut();
                        state.items = items;
                        state.progress = progress;
                        state.library_failed = false;
                        drop(state);
                        app.send_pending();
                    }
                    Err(e) => {
                        app.state.borrow_mut().library_failed = true;
                        if e == subsonic::Error::Auth {
                            app.sign_out_abs();
                            app.main.set_notice(8);
                            return;
                        }
                    }
                }
                app.show_library();
                app.show_items();
                if app.main.get_page() == "home" {
                    app.show_home();
                }
            },
        );
    }

    /// Si quedó algo por cargar o por enviar (hubo un corte), se intenta otra vez.
    pub fn retry_library(self: &Rc<Self>) {
        let due = {
            let state = self.state.borrow();
            !state.library_loading && (state.library_failed || !state.downloads.pending.is_empty())
        };
        if due {
            self.load_library();
        }
    }

    /// Cuadrícula de libros (lo empezado primero) o de podcasts.
    pub fn show_library(&self) {
        let page = self.main.get_page();
        if page != "books" && page != "podcasts" {
            return;
        }
        self.main.set_busy(self.state.borrow().library_loading);
        if self.state.borrow().library_failed {
            self.main.set_notice(1);
        }
        let podcasts = page == "podcasts";
        let state = self.state.borrow();
        let filter = state.filter.to_lowercase();
        let mut items: Vec<&abs::Item> = state
            .items
            .iter()
            .filter(|i| i.podcast == podcasts)
            .filter(|i| {
                filter.is_empty() || i.title.to_lowercase().contains(&filter) || i.author.to_lowercase().contains(&filter)
            })
            .collect();
        let started =
            |i: &abs::Item| state.progress.get(&i.id).filter(|p| !p.finished && p.fraction > 0.0).map(|p| p.updated);
        items.sort_by_cached_key(|i| (std::cmp::Reverse(started(i).unwrap_or(0)), i.title.to_lowercase()));
        let cards = items
            .iter()
            .map(|i| crate::Album {
                kind: "item".into(),
                id: (&i.id).into(),
                title: (&i.title).into(),
                artist: join(&[&i.author, &percent(state.progress.get(&i.id))]).into(),
                cover: format!("abs:{}", i.id).into(),
            })
            .collect();
        drop(state);
        self.set_cards(cards);
    }

    pub fn open_item(self: &Rc<Self>, card: crate::Album) {
        let id = card.id.to_string();
        let Some(client) = self.state.borrow().abs.clone() else { return };
        {
            let mut state = self.state.borrow_mut();
            state.item_id = id.clone();
            state.detail = None;
        }
        self.main.set_album(card);
        self.main.set_tracks(ModelRc::default());
        self.main.set_detail_note("".into());
        self.main.set_marks(ModelRc::default());
        self.main.set_busy(true);
        self.main.set_notice(0);
        self.main.set_page("item".into());
        let asked = id.clone();
        background(
            self,
            move || client.detail(&asked),
            move |app, result| {
                let result = result.or_else(|e| app.saved_detail(&id).ok_or(e));
                if app.state.borrow().item_id != id || app.main.get_page() != "item" {
                    return;
                }
                app.main.set_busy(false);
                match result {
                    Ok(detail) => {
                        app.main.set_detail_note(detail.item.narrator.as_str().into());
                        app.main.set_podcast(detail.item.podcast);
                        app.state.borrow_mut().detail = Some(detail);
                        app.show_items();
                        app.show_download_button();
                        app.load_bookmarks();
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    /// Capítulos del libro o episodios del podcast abierto.
    pub fn show_items(&self) {
        if self.main.get_page() != "item" {
            return;
        }
        self.show_book_state();
        let state = self.state.borrow();
        let Some(detail) = &state.detail else { return };
        let spoken = state.spoken.as_ref();
        let tracks: Vec<Track> = if detail.item.podcast {
            detail
                .episodes
                .iter()
                .enumerate()
                .map(|(i, e)| {
                    let key = format!("{}/{}", detail.item.id, e.id);
                    Track {
                        title: (&e.title).into(),
                        artist: join(&[&date(e.published), &percent(state.progress.get(&key))]).into(),
                        length: clock(e.duration).into(),
                        number: (detail.episodes.len() - i) as i32,
                        current: spoken.is_some_and(|s| s.key == key),
                        favourite: false,
                        download: if state.downloading.contains(&key) {
                            1
                        } else if state.downloads.group(&key).is_some() {
                            2
                        } else {
                            0
                        },
                    }
                })
                .collect()
        } else {
            let here = spoken.filter(|s| s.key == detail.item.id).map(|s| s.span().0);
            detail
                .chapters
                .iter()
                .enumerate()
                .map(|(i, c)| Track {
                    title: (&c.title).into(),
                    artist: "".into(),
                    length: clock(c.end - c.start).into(),
                    number: i as i32 + 1,
                    current: here.is_some_and(|start| (start - c.start).abs() < 0.01),
                    favourite: false,
                    download: -1,
                })
                .collect()
        };
        drop(state);
        let model = self.main.get_tracks();
        if model.row_count() == tracks.len() {
            for (i, track) in tracks.into_iter().enumerate() {
                if model.row_data(i).as_ref() != Some(&track) {
                    model.set_row_data(i, track);
                }
            }
        } else {
            self.main.set_tracks(ModelRc::new(VecModel::from(tracks)));
        }
    }

    /// Botón "Seguir" del libro, o pulsar un capítulo o un episodio.
    pub fn play_item(self: &Rc<Self>, row: Option<usize>) {
        let (id, episode, at) = {
            let state = self.state.borrow();
            let Some(detail) = &state.detail else { return };
            if detail.item.podcast {
                let Some(e) = row.and_then(|i| detail.episodes.get(i)) else { return };
                (detail.item.id.clone(), Some(e.id.clone()), None)
            } else {
                (detail.item.id.clone(), None, row.and_then(|i| detail.chapters.get(i)).map(|c| c.start))
            }
        };
        self.play_at(id, episode, at);
    }

    /// Reproduce un libro o episodio; `at` salta a ese segundo en vez de seguir donde iba.
    pub fn play_at(self: &Rc<Self>, id: String, episode: Option<String>, at: Option<f64>) {
        let key = episode.as_ref().map_or_else(|| id.clone(), |e| format!("{id}/{e}"));
        if self.state.borrow().spoken.as_ref().is_some_and(|s| s.key == key) {
            if let Some(at) = at {
                self.seek_spoken(at);
            }
            if let Some(mpv) = &self.mpv {
                mpv.set("pause", "no");
            }
            return;
        }
        let Some(client) = self.state.borrow().abs.clone() else { return };
        if self.mpv.is_none() {
            return;
        }
        let device = self.state.borrow().config.device.clone();
        let saved = self.state.borrow().downloads.group(&key).cloned();
        let here = {
            let state = self.state.borrow();
            let pending = state.downloads.pending.get(&key).map(|p| p.position);
            let server = state.progress.get(&key).map(|p| p.fraction);
            pending.or_else(|| Some(server? * saved.as_ref()?.duration)).unwrap_or(0.0)
        };
        let request = self.new_request();
        let worker = client.clone();
        background(
            self,
            move || {
                let online = worker.play(&id, episode.as_deref(), &device);
                let Some(group) = saved else { return online };
                let local: Vec<abs::Track> = group
                    .parts
                    .iter()
                    .filter_map(|p| {
                        let url = crate::downloads::path(&p.file)?;
                        Some(abs::Track { url, offset: p.offset, duration: p.duration })
                    })
                    .collect();
                if local.is_empty() || local.len() != group.parts.len() {
                    return online;
                }
                match online {
                    Ok(mut session) => {
                        session.tracks = local;
                        Ok(session)
                    }
                    Err(subsonic::Error::Network) => Ok(abs::Session {
                        id: String::new(),
                        item: id,
                        title: if group.kind == "episode" { group.subtitle.clone() } else { group.title.clone() },
                        author: group.subtitle,
                        duration: group.duration,
                        start: here,
                        chapters: group
                            .chapters
                            .into_iter()
                            .map(|(start, end, title)| abs::Chapter { start, end, title })
                            .collect(),
                        tracks: local,
                    }),
                    Err(e) => Err(e),
                }
            },
            move |app, result| match result {
                Ok(session) if app.state.borrow().request == request => app.begin(client, session, key, at),
                // Mientras llegaba se pidió otra cosa.
                Ok(session) => app.report(Box::new(move || client.discard(&session.id))),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn new_request(&self) -> u64 {
        let mut state = self.state.borrow_mut();
        state.request += 1;
        state.request
    }

    /// Los envíos van por un solo hilo para que lleguen en orden.
    pub fn report(&self, job: Box<dyn FnOnce() + Send>) {
        if let Some(sender) = self.state.borrow().reports.as_ref() {
            let _ = sender.send(job);
        }
    }

    fn begin(&self, client: abs::Client, session: abs::Session, key: String, at: Option<f64>) {
        let Some(mpv) = &self.mpv else { return };
        self.main.set_panel(0);
        self.stop_playback();
        let mut start = at.unwrap_or(session.start);
        if start >= session.duration - 5.0 {
            start = 0.0;
        }
        let header = client.authorization();
        mpv.set("http-header-fields", &header);
        mpv.set("replaygain", "no");
        mpv.set("pause", "yes");
        for (i, track) in session.tracks.iter().enumerate() {
            mpv.command(&["loadfile", &track.url, if i == 0 { "replace" } else { "append" }]);
        }
        let speed = {
            let mut state = self.state.borrow_mut();
            let speed = state.config.speed;
            state.spoken = Some(Spoken {
                session,
                client,
                key,
                track: 0,
                pending: None,
                position: start,
                confirmed: false,
                seeked: false,
                listened: 0.0,
                playing: false,
                header,
            });
            speed
        };
        mpv.set("speed", &format!("{speed}"));
        self.load_at(start);
        mpv.set("pause", "no");
        self.spoken_changed();
    }

    /// Salta a una pista en la posición pedida; queda pendiente de confirmar.
    fn load_at(&self, position: f64) {
        let Some(mpv) = &self.mpv else { return };
        let mut state = self.state.borrow_mut();
        let Some(spoken) = state.spoken.as_mut() else { return };
        let index = spoken.track_at(position);
        let local = (position - spoken.session.tracks[index].offset).max(0.0);
        spoken.track = index;
        spoken.position = position;
        spoken.pending = Some((local, Instant::now()));
        mpv.set("start", &format!("{local:.2}"));
        mpv.command(&["playlist-play-index", &index.to_string()]);
    }

    pub fn seek_spoken(&self, position: f64) {
        let Some(mpv) = &self.mpv else { return };
        let reload = {
            let mut state = self.state.borrow_mut();
            let Some(spoken) = state.spoken.as_mut() else { return };
            let position = position.clamp(0.0, (spoken.session.duration - 1.0).max(0.0));
            spoken.seeked = true;
            if spoken.pending.is_none() && spoken.track_at(position) == spoken.track {
                let local = position - spoken.session.tracks[spoken.track].offset;
                mpv.command(&["seek", &format!("{local:.2}"), "absolute"]);
                spoken.position = position;
                None
            } else {
                Some(position)
            }
        };
        if let Some(position) = reload {
            self.load_at(position);
        }
    }

    pub fn position(&self) -> Option<f64> {
        self.state.borrow().spoken.as_ref().map(|s| s.position)
    }

    /// Para lo que suene: cierra la sesión de escucha y limpia lo que era solo suyo.
    pub fn stop_playback(&self) {
        self.commit_play();
        if let Some(mpv) = &self.mpv {
            mpv.command(&["stop"]);
            mpv.set("start", "none");
            mpv.set("speed", "1");
            // El token de Audiobookshelf no debe viajar a ningún otro servidor.
            mpv.set("http-header-fields", "");
        }
        let spoken = self.state.borrow_mut().spoken.take();
        if let Some(spoken) = spoken {
            self.remember(&spoken);
            self.report(spoken.closing());
        }
        self.state.borrow_mut().queue.clear();
    }

    /// Refleja en la biblioteca lo que se va a enviar, sin volver a pedirla.
    fn remember(&self, spoken: &Spoken) {
        if spoken.confirmed && spoken.session.duration > 0.0 {
            if spoken.session.id.is_empty() && (spoken.listened > 0.0 || spoken.seeked) {
                let updated = now_ms();
                let pending =
                    crate::downloads::Pending { position: spoken.position, duration: spoken.session.duration, updated };
                let mut state = self.state.borrow_mut();
                state.downloads.pending.insert(spoken.key.clone(), pending);
                state.downloads.save();
            }
            let now = now_ms();
            let fraction = (spoken.position / spoken.session.duration).clamp(0.0, 1.0);
            self.state
                .borrow_mut()
                .progress
                .insert(spoken.key.clone(), abs::Progress { fraction, finished: fraction > 0.995, updated: now });
        }
    }

    fn sync_now(&self) {
        let job: Box<dyn FnOnce() + Send> = {
            let mut state = self.state.borrow_mut();
            let Some(spoken) = state.spoken.as_mut() else { return };
            if !spoken.confirmed || (spoken.listened <= 0.0 && !spoken.seeked) || spoken.session.id.is_empty() {
                return;
            }
            let (client, id) = (spoken.client.clone(), spoken.session.id.clone());
            let (position, listened, duration) = (spoken.position, spoken.listened, spoken.session.duration);
            spoken.listened = 0.0;
            spoken.seeked = false;
            Box::new(move || {
                let _ = client.sync(&id, position, listened, duration, false);
            })
        };
        self.report(job);
    }

    /// Estado de mpv para lo hablado. Devuelve `false` si ya no hay nada sonando.
    pub fn tick_spoken(&self, seconds: f64) -> bool {
        let Some(mpv) = &self.mpv else { return false };
        let index = mpv.number("playlist-pos").filter(|p| *p >= 0.0).map(|p| p as usize);
        let time = mpv.number("time-pos");
        let idle = mpv.get("idle-active").as_deref() == Some("yes");
        let playing = mpv.get("pause").as_deref() != Some("yes");

        enum Step {
            Fine { paused: bool },
            Finished,
            Failed,
        }
        let step = {
            let mut state = self.state.borrow_mut();
            let Some(spoken) = state.spoken.as_mut() else { return false };
            let header = spoken.client.authorization();
            if header != spoken.header {
                mpv.set("http-header-fields", &header);
                spoken.header = header;
            }
            let was_playing = spoken.playing;
            spoken.playing = playing;
            if let Some((local, since)) = spoken.pending {
                match (index, time) {
                    (Some(i), Some(t)) if i == spoken.track && (t - local).abs() < 10.0 => {
                        spoken.pending = None;
                        spoken.confirmed = true;
                        mpv.set("start", "none");
                        Step::Fine { paused: false }
                    }
                    // Otra pista o nada: el archivo no cargó.
                    _ if idle || index.is_some_and(|i| i != spoken.track) => Step::Failed,
                    _ if since.elapsed() > Duration::from_secs(45) => Step::Failed,
                    _ => Step::Fine { paused: false },
                }
            } else {
                let tracks = &spoken.session.tracks;
                let end = tracks[spoken.track].offset + tracks[spoken.track].duration;
                match (index, time) {
                    _ if idle => {
                        if spoken.position >= spoken.session.duration - 10.0 {
                            spoken.position = spoken.session.duration;
                            Step::Finished
                        } else {
                            Step::Failed
                        }
                    }
                    (Some(i), Some(t)) if i < tracks.len() => {
                        if i != spoken.track && !(i == spoken.track + 1 && spoken.position >= end - 15.0) {
                            Step::Failed
                        } else {
                            spoken.track = i;
                            spoken.position = tracks[i].offset + t;
                            if playing {
                                spoken.listened += seconds;
                            }
                            Step::Fine { paused: was_playing && !playing }
                        }
                    }
                    _ => Step::Fine { paused: false },
                }
            }
        };
        match step {
            Step::Fine { paused } => {
                let due = self.state.borrow().spoken.as_ref().is_some_and(|s| s.listened >= SYNC_EVERY);
                if due || paused {
                    self.remember_current();
                    self.sync_now();
                }
                true
            }
            Step::Finished => {
                self.stop_playback();
                self.show_library();
                self.show_items();
                false
            }
            Step::Failed => {
                self.stop_playback();
                self.show_items();
                self.main.set_notice(7);
                false
            }
        }
    }

    /// Igual que `remember`, para lo que sigue sonando.
    fn remember_current(&self) {
        // Se saca un momento del estado: `remember` necesita cambiarlo.
        let spoken = self.state.borrow_mut().spoken.take();
        if let Some(spoken) = spoken {
            self.remember(&spoken);
            self.state.borrow_mut().spoken = Some(spoken);
        }
    }

    pub fn spoken_changed(&self) {
        let Some((title, author, item)) = self
            .state
            .borrow()
            .spoken
            .as_ref()
            .map(|s| (s.session.title.clone(), s.session.author.clone(), s.session.item.clone()))
        else {
            return;
        };
        self.each_player(|player, _| {
            player.set_spoken(true);
            player.set_title((&title).into());
            player.set_artist((&author).into());
            player.set_cover(slint::Image::default());
        });
        let saved = {
            let state = self.state.borrow();
            let group = state.downloads.groups.iter().find(|g| g.spoken() && g.item() == item && !g.cover.is_empty());
            group.map(|g| g.cover.clone())
        };
        let meta = [title, author, String::new()];
        match saved {
            Some(file) => self.load_player_cover(Source::File, file, meta),
            None => self.load_player_cover(Source::Abs(self.state.borrow().abs.clone()), item, meta),
        }
        self.show_items();
    }

    pub fn cycle_speed(&self) {
        let speed = {
            let mut state = self.state.borrow_mut();
            let next = SPEEDS.iter().position(|s| *s == state.config.speed).map_or(0, |i| (i + 1) % SPEEDS.len());
            state.config.speed = SPEEDS[next];
            state.config.save();
            SPEEDS[next]
        };
        if let Some(mpv) = &self.mpv
            && self.state.borrow().spoken.is_some()
        {
            mpv.set("speed", &format!("{speed}"));
        }
        self.each_player(|player, _| player.set_speed(speed));
    }

    pub fn cycle_sleep(&self) {
        let minutes = {
            let mut state = self.state.borrow_mut();
            let next =
                SLEEP_MINUTES.iter().position(|m| *m == state.sleep_choice).map_or(1, |i| (i + 1) % SLEEP_MINUTES.len());
            state.sleep_choice = SLEEP_MINUTES[next];
            state.sleep_until =
                (SLEEP_MINUTES[next] > 0).then(|| Instant::now() + Duration::from_secs(SLEEP_MINUTES[next] as u64 * 60));
            SLEEP_MINUTES[next]
        };
        self.each_player(|player, _| player.set_sleep(minutes));
    }

    /// Temporizador de apagado: pausa al cumplirse.
    pub fn tick_sleep(&self) {
        let left = {
            let state = self.state.borrow();
            let Some(until) = state.sleep_until else { return };
            until.saturating_duration_since(Instant::now())
        };
        if left.is_zero() {
            if let Some(mpv) = &self.mpv {
                mpv.set("pause", "yes");
            }
            let mut state = self.state.borrow_mut();
            state.sleep_until = None;
            state.sleep_choice = 0;
        }
        let minutes = left.as_secs().div_ceil(60) as i32;
        self.each_player(|player, _| player.set_sleep(minutes));
    }

    pub fn sign_out_abs(&self) {
        if self.state.borrow().spoken.is_some() {
            self.stop_playback();
            self.each_player(|player, _| player.set_active(false));
        }
        let (client, config) = {
            let mut state = self.state.borrow_mut();
            state.sessions.clear();
            state.sessions_at = None;
            let config = state.config.clone();
            state.session += 1;
            state.items.clear();
            state.progress.clear();
            state.detail = None;
            state.covers.clear();
            state.cover_order.clear();
            state.pending.clear();
            state.library_loading = false;
            state.library_failed = false;
            state.config.abs_server.clear();
            state.config.abs_user.clear();
            state.config.save();
            (state.abs.take(), config)
        };
        self.report(Box::new(move || {
            if let Some(client) = client {
                client.logout();
            }
            config.forget_tokens();
        }));
        self.main.set_has_abs(false);
        self.main.set_busy(false);
        self.main.set_notice(0);
        self.after_sign_out();
    }
}

#[cfg(test)]
mod tests {
    use super::date;

    #[test]
    fn dates() {
        assert_eq!(date(0), "");
        assert_eq!(date(951_782_400_000), "2000-02-29");
        assert_eq!(date(1_798_156_800_000), "2026-12-25");
    }
}
