#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]

mod abs;
mod config;
mod discover;
mod downloads;
mod eq;
mod extras;
mod home;
mod library;
mod media;
mod mix;
mod mpv;
mod offline;
mod replay;
mod shelf;
mod smart;
mod spoken;
mod subsonic;
mod tags;

use config::Config;
use slint::{ComponentHandle, Image, Model, ModelRc, Rgba8Pixel, SharedPixelBuffer, VecModel};
use std::cell::RefCell;
use std::collections::{HashMap, HashSet, VecDeque};
use std::rc::Rc;
use std::sync::mpsc;
use std::sync::{Arc, Mutex};
use std::time::Duration;
use subsonic::{Client, Error, Song};

slint::include_modules!();

const GAINS: [&str; 3] = ["no", "track", "album"];
/// Memoria para imágenes ya reducidas a su tamaño en pantalla.
const COVER_BUDGET: usize = 96 * 1024 * 1024;
/// Lo mínimo que se pide al servidor, aunque se vaya a ver más pequeño.
const COVER_SIZE: u32 = 300;
const PLAYER_COVER_SIZE: u32 = 640;

type Pixels = SharedPixelBuffer<Rgba8Pixel>;

struct App {
    main: AppWindow,
    bar: MiniBar,
    cover: MiniCover,
    book: MiniBook,
    mpv: Option<mpv::Mpv>,
    state: RefCell<State>,
    fetch: mpsc::Sender<(u64, Source, String)>,
    spanish: bool,
}

/// De dónde sale una carátula.
#[derive(Clone)]
enum Source {
    Music(Option<Client>),
    Abs(Option<abs::Client>),
    /// Imágenes sueltas: discografía, logos.
    Web(tags::Tags),
    /// Portada de una descarga.
    File,
}

impl Source {
    fn cover(&self, id: &str, size: u32) -> Option<Vec<u8>> {
        match self {
            Source::Music(client) => client.as_ref()?.cover(id, size),
            Source::Abs(client) => client.as_ref()?.cover(id, size),
            Source::Web(tags) => tags.image(id),
            Source::File => std::fs::read(downloads::path(id)?).ok(),
        }
    }
}

type Job = Box<dyn FnOnce() + Send>;

#[derive(Default)]
struct State {
    config: Config,
    client: Option<Client>,
    /// Sube al cambiar de cuenta: descarta respuestas que llegan tarde.
    session: u64,
    albums: Vec<subsonic::Album>,
    home: home::Home,
    home_filter: i32,
    /// Todas las canciones: listas inteligentes y recomendaciones.
    all_songs: Vec<Song>,
    songs_at: Option<std::time::Instant>,
    songs_loading: bool,
    mixes: Vec<mix::Mix>,
    picks: Vec<mix::Pick>,
    because: Option<(String, Vec<mix::Pick>)>,
    mixes_day: u64,
    smart: Vec<smart::SmartList>,
    /// La lista abierta en el editor.
    smart_id: String,
    plays: Vec<replay::Play>,
    /// Lo que suena y cuándo empezó, para Replay.
    current_play: Option<(Song, i64)>,
    sessions: Vec<replay::Spoken>,
    sessions_at: Option<std::time::Instant>,
    replay_period: i32,
    /// Veces escuchada cada canción de la lista de Replay.
    top_counts: Vec<usize>,
    artists: Vec<subsonic::Artist>,
    tags: tags::Tags,
    view: Option<library::View>,
    history: Vec<library::View>,
    /// Sube al cambiar de vista: descarta lo que llega para la anterior.
    view_ticket: u64,
    album: subsonic::Album,
    album_link: String,
    artist: library::ArtistView,
    menu_song: Option<Song>,
    downloads: downloads::Library,
    downloading: HashSet<String>,
    /// Segundos de los marcadores que se ven.
    marks: Vec<f64>,
    sort: i32,
    playlists: Vec<subsonic::Playlist>,
    lyrics_for: String,
    lyric_times: Vec<u64>,
    filter: String,
    columns: usize,
    album_songs: Vec<Song>,
    queue: Vec<Song>,
    index: usize,
    /// Canción ya anunciada al servidor y si ya se contó como escuchada.
    announced: String,
    counted: bool,
    listened: f64,
    covers: HashMap<String, Image>,
    cover_order: VecDeque<String>,
    cover_bytes: usize,
    pending: HashSet<String>,
    http_confirmed: String,
    mini_large: bool,
    media: Option<media::Media>,
    albums_loading: bool,
    cover_ticket: u64,
    abs: Option<abs::Client>,
    items: Vec<abs::Item>,
    progress: HashMap<String, abs::Progress>,
    library_loading: bool,
    library_failed: bool,
    item_id: String,
    detail: Option<abs::Detail>,
    spoken: Option<spoken::Spoken>,
    /// Sube con cada orden de reproducir: descarta sesiones que llegan tarde.
    request: u64,
    reports: Option<mpsc::Sender<Job>>,
    sleep_choice: i32,
    sleep_until: Option<std::time::Instant>,
}

thread_local! {
    static APP: RefCell<Option<Rc<App>>> = const { RefCell::new(None) };
}

fn with_app(f: impl FnOnce(&Rc<App>)) {
    if let Some(app) = APP.with(|a| a.borrow().clone()) {
        f(&app);
    }
}

/// Hace `work` en otro hilo y entrega el resultado en el de la interfaz, si la sesión sigue.
fn background<T: Send + 'static>(
    app: &App,
    work: impl FnOnce() -> T + Send + 'static,
    done: impl FnOnce(&Rc<App>, T) + Send + 'static,
) {
    let session = app.state.borrow().session;
    std::thread::spawn(move || {
        let result = work();
        let _ = slint::invoke_from_event_loop(move || {
            with_app(|app| {
                if app.state.borrow().session == session {
                    done(app, result);
                }
            })
        });
    });
}

fn pixels(image: &image::RgbaImage) -> Pixels {
    Pixels::clone_from_slice(image.as_raw(), image.width(), image.height())
}

/// El dibujado por software reduce saltándose píxeles: cada imagen se remuestrea antes, con un buen
/// filtro, al tamaño exacto en que se verá. `side` > 0 la recorta en cuadrado; < 0 es una altura y
/// conserva la proporción (logos).
fn scaled(image: &image::DynamicImage, side: i32) -> Pixels {
    use image::imageops::FilterType::Lanczos3;
    let size = side.unsigned_abs().clamp(16, 1600);
    let resized = if side < 0 { image.resize(size * 6, size, Lanczos3) } else { image.resize_to_fill(size, size, Lanczos3) };
    pixels(&resized.into_rgba8())
}

/// Color de acento a partir de la carátula: la media de sus píxeles, pesando más los saturados.
fn accent(pixels: &Pixels) -> Option<(f32, f32)> {
    let (mut x, mut y, mut total) = (0f32, 0f32, 0f32);
    for p in pixels.as_slice().iter().step_by(17) {
        let hsva = slint::Color::from_rgb_u8(p.r, p.g, p.b).to_hsva();
        let weight = hsva.saturation * hsva.saturation * hsva.value;
        let angle = hsva.hue.to_radians();
        x += weight * angle.cos();
        y += weight * angle.sin();
        total += weight;
    }
    (total > 1.0).then(|| (y.atan2(x).to_degrees().rem_euclid(360.0), (x.hypot(y) / total).min(1.0)))
}

fn clock(seconds: f64) -> String {
    let s = seconds.max(0.0) as u64;
    if s >= 3600 { format!("{}:{:02}:{:02}", s / 3600, s / 60 % 60, s % 60) } else { format!("{}:{:02}", s / 60, s % 60) }
}

fn error_code(e: Error) -> i32 {
    match e {
        Error::Network => 1,
        Error::Auth => 2,
        Error::Protocol => 3,
    }
}

fn is_local(url: &str) -> bool {
    let host = url.trim_start_matches("http://");
    host.starts_with("localhost") || host.starts_with("127.0.0.1") || host.starts_with("[::1]")
}

impl App {
    fn each_player(&self, f: impl Fn(Player<'_>, Theme<'_>)) {
        f(self.main.global::<Player>(), self.main.global::<Theme>());
        f(self.bar.global::<Player>(), self.bar.global::<Theme>());
        f(self.cover.global::<Player>(), self.cover.global::<Theme>());
        f(self.book.global::<Player>(), self.book.global::<Theme>());
    }

    fn connect(self: &Rc<Self>) {
        let server = subsonic::normalize_url(&self.main.get_server());
        let user = self.main.get_user().trim().to_string();
        let password = self.main.get_password().to_string();
        if server.is_empty() || user.is_empty() || password.is_empty() {
            return;
        }
        if server.starts_with("http://") && !is_local(&server) && self.state.borrow().http_confirmed != server {
            self.state.borrow_mut().http_confirmed = server;
            self.main.set_notice(4);
            return;
        }
        self.main.set_busy(true);
        self.main.set_notice(0);
        let client = Client::new(&server, &user, &password);
        let probe = client.clone();
        background(
            self,
            move || probe.ping(),
            move |app, result| {
                app.main.set_busy(false);
                match result {
                    Ok(()) => {
                        let config = {
                            let mut state = app.state.borrow_mut();
                            state.config.server = server.clone();
                            state.config.user = user.clone();
                            state.config.save();
                            state.config.clone()
                        };
                        app.main.set_server(server.into());
                        app.main.set_password("".into());
                        // El llavero puede tardar o pedir permiso: fuera del hilo de la interfaz.
                        background(
                            app,
                            move || config.set_password(&password),
                            |app, saved| {
                                if !saved {
                                    app.main.set_notice(6);
                                }
                            },
                        );
                        app.start(client);
                        app.go("home");
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    fn start(self: &Rc<Self>, client: Client) {
        {
            let mut state = self.state.borrow_mut();
            state.client = Some(client.clone());
            state.albums_loading = true;
        }
        self.main.set_has_music(true);
        self.load_tags();
        background(
            self,
            move || client.albums(),
            |app, result| {
                app.state.borrow_mut().albums_loading = false;
                let visible = app.main.get_page() == "albums";
                if visible {
                    app.main.set_busy(false);
                }
                match result {
                    Ok(albums) => {
                        app.state.borrow_mut().albums = albums;
                        app.show_grid();
                    }
                    Err(e) if visible => app.main.set_notice(error_code(e)),
                    Err(_) => {}
                }
            },
        );
    }

    fn disconnect(&self) {
        if self.state.borrow().spoken.is_none() {
            self.stop_playback();
            self.each_player(|player, _| player.set_active(false));
        }
        let config = {
            let mut state = self.state.borrow_mut();
            let config = state.config.clone();
            let account = format!("{}@{}", config.user, config.server);
            state.downloads.remove(|g| !g.spoken() && g.account == account);
            state.downloading.clear();
            state.session += 1;
            state.client = None;
            state.albums.clear();
            state.home = Default::default();
            state.all_songs.clear();
            state.songs_at = None;
            state.songs_loading = false;
            state.mixes.clear();
            state.picks.clear();
            state.because = None;
            state.mixes_day = 0;
            state.artists.clear();
            state.artist = Default::default();
            state.view = None;
            state.history.clear();
            state.tags = Default::default();
            state.playlists.clear();
            state.lyrics_for.clear();
            state.lyric_times.clear();
            state.albums_loading = false;
            state.covers.clear();
            state.cover_order.clear();
            state.cover_bytes = 0;
            state.pending.clear();
            state.config.server.clear();
            state.config.user.clear();
            state.config.save();
            config
        };
        std::thread::spawn(move || config.forget_password());
        self.main.set_has_music(false);
        self.main.set_panel(0);
        self.main.set_busy(false);
        self.main.set_notice(0);
        self.after_sign_out();
    }

    /// Sin ninguna cuenta, vuelta a la pantalla de conexión.
    fn after_sign_out(&self) {
        let none = {
            let state = self.state.borrow();
            state.client.is_none() && state.abs.is_none()
        };
        self.main.set_rows(ModelRc::default());
        if none {
            self.main.set_page("connect".into());
        }
    }

    /// Desde la barra lateral o las pestañas: empieza un historial nuevo.
    fn go(self: &Rc<Self>, page: &str) {
        {
            let mut state = self.state.borrow_mut();
            state.history.clear();
            state.view = Some(library::View::Grid(page.into()));
        }
        self.main.set_menu_index(-1);
        self.show_page(page);
    }

    fn show_page(self: &Rc<Self>, page: &str) {
        self.state.borrow_mut().filter.clear();
        self.main.set_query("".into());
        self.main.set_notice(if self.mpv.is_some() { 0 } else { 5 });
        self.main.set_busy(page == "albums" && self.state.borrow().albums_loading);
        self.main.set_rows(ModelRc::default());
        self.main.set_page(page.into());
        self.show_grid();
        match page {
            "artists" => self.load_artists(),
            "playlists" => self.load_playlists(),
            "favourites" => self.load_favourites(),
            "home" => self.load_home(),
            "downloads" => self.show_downloads(),
            "books" | "podcasts" => self.retry_library(),
            "replay" => self.load_sessions(),
            _ => {}
        }
    }

    fn show_grid(&self) {
        match self.main.get_page().as_str() {
            "home" => self.show_home(),
            "replay" => self.show_replay(),
            "downloads" => self.show_downloads(),
            "albums" => self.show_albums(),
            "artists" => self.show_artists(),
            "playlists" => self.show_playlists(),
            "artist" => self.show_artist_grids(),
            "books" | "podcasts" => self.show_library(),
            _ => {}
        }
    }

    fn set_cards(&self, cards: Vec<Album>) {
        let columns = self.state.borrow().columns.max(1);
        let rows: Vec<AlbumRow> =
            cards.chunks(columns).map(|c| AlbumRow { albums: ModelRc::new(VecModel::from(c.to_vec())) }).collect();
        self.main.set_rows(ModelRc::new(VecModel::from(rows)));
    }

    fn show_albums(&self) {
        let cards: Vec<Album> = {
            let state = self.state.borrow();
            let filter = state.filter.to_lowercase();
            let mut albums: Vec<&subsonic::Album> = state
                .albums
                .iter()
                .filter(|a| {
                    filter.is_empty() || a.name.to_lowercase().contains(&filter) || a.artist.to_lowercase().contains(&filter)
                })
                .collect();
            // El servidor los da por nombre.
            match state.sort {
                1 => albums.sort_by_cached_key(|a| (a.artist.to_lowercase(), a.year)),
                2 => albums.sort_by_key(|a| std::cmp::Reverse(a.year)),
                3 => albums.sort_by(|a, b| b.created.cmp(&a.created)),
                _ => {}
            }
            albums.into_iter().map(|a| library::album_card(a, &a.artist)).collect()
        };
        self.set_cards(cards);
    }

    /// Carátula desde la caché; si falta, la pide y la vista se repinta al llegar.
    fn art(&self, id: &str, side: i32) -> Image {
        if id.is_empty() {
            return Image::default();
        }
        let key = format!("{side}|{id}");
        if let Some(image) = self.state.borrow().covers.get(&key) {
            return image.clone();
        }
        let source = self.cover_source(id);
        let mut state = self.state.borrow_mut();
        if state.pending.insert(key.clone()) {
            let _ = self.fetch.send((state.session, source, key));
        }
        Image::default()
    }

    fn store_cover(&self, key: String, pixels: Option<Pixels>) {
        {
            let mut state = self.state.borrow_mut();
            // Si falló, se queda una imagen vacía para no pedirla sin parar.
            let size = |i: &Image| (i.size().width * i.size().height * 4) as usize;
            let image = pixels.map(Image::from_rgba8).unwrap_or_default();
            state.cover_bytes += size(&image);
            if let Some(old) = state.covers.insert(key.clone(), image) {
                state.cover_bytes -= size(&old);
            }
            state.cover_order.push_back(key);
            while state.cover_bytes > COVER_BUDGET {
                let Some(old) = state.cover_order.pop_front() else { break };
                if let Some(image) = state.covers.remove(&old) {
                    state.cover_bytes -= size(&image);
                }
                state.pending.remove(&old);
            }
        }
        self.main.set_cover_generation(self.main.get_cover_generation().wrapping_add(1));
    }

    fn show_tracks(&self) {
        let state = self.state.borrow();
        let current = state.queue.get(state.index).map(|s| s.id.as_str());
        // Fuera de un álbum se numera por posición, no por número de pista.
        let numbered = self.main.get_page() == "album" && self.main.get_album().kind == "album";
        let tracks: Vec<Track> = state
            .album_songs
            .iter()
            .enumerate()
            .map(|(i, s)| Track {
                title: (&s.title).into(),
                artist: match state.top_counts.get(i).filter(|_| self.main.get_page() == "replay") {
                    Some(&n) => {
                        let times = if n == 1 { self.say("play", "vez") } else { self.say("plays", "veces") };
                        format!("{} · {n} {times}", s.artist).into()
                    }
                    None => (&s.artist).into(),
                },
                length: clock(s.duration as f64).into(),
                number: if numbered { s.track as i32 } else { 0 },
                current: current == Some(s.id.as_str()),
                favourite: !s.starred.is_empty(),
                download: -1,
            })
            .collect();
        drop(state);
        let model = self.main.get_tracks();
        // Se actualiza en el sitio para no perder el desplazamiento de la lista.
        if model.row_count() == tracks.len() {
            for (i, track) in tracks.into_iter().enumerate() {
                model.set_row_data(i, track);
            }
        } else {
            self.main.set_tracks(ModelRc::new(VecModel::from(tracks)));
        }
    }

    fn play_from(&self, index: usize) {
        let songs = self.state.borrow().album_songs.clone();
        self.play_songs(songs, index);
    }

    fn play_songs(&self, songs: Vec<Song>, index: usize) {
        let Some(mpv) = &self.mpv else { return };
        let Some(client) = self.state.borrow().client.clone() else {
            return;
        };
        if index >= songs.len() {
            return;
        }
        self.new_request();
        self.stop_playback();
        {
            let mut state = self.state.borrow_mut();
            state.queue = songs;
            state.index = index;
            state.announced.clear();
            mpv.set("replaygain", &state.config.gain);
            mpv.set("pause", "yes");
            for (i, song) in state.queue.iter().enumerate() {
                let source = state.downloads.song_file(&song.id).unwrap_or_else(|| client.stream_url(&song.id));
                mpv.command(&["loadfile", &source, if i == 0 { "replace" } else { "append" }]);
            }
        }
        mpv.command(&["playlist-play-index", &index.to_string()]);
        mpv.set("pause", "no");
        if self.main.get_panel() == 1 {
            self.show_queue();
        }
    }

    /// El archivo descargado si lo hay; si no, el del servidor.
    fn source_of(&self, client: &Client, id: &str) -> String {
        self.state.borrow().downloads.song_file(id).unwrap_or_else(|| client.stream_url(id))
    }

    fn toggle(&self) {
        if let Some(mpv) = &self.mpv {
            mpv.command(&["cycle", "pause"]);
        }
    }

    fn previous(&self) {
        if let Some(position) = self.position() {
            return self.seek_spoken(position - spoken::BACK);
        }
        if let Some(mpv) = &self.mpv {
            // Como en el móvil: pasados unos segundos, vuelve al principio.
            if mpv.number("time-pos").unwrap_or(0.0) > 3.0 || mpv.number("playlist-pos") == Some(0.0) {
                mpv.command(&["seek", "0", "absolute"]);
            } else {
                mpv.command(&["playlist-prev"]);
            }
        }
    }

    fn next(&self) {
        if let Some(position) = self.position() {
            return self.seek_spoken(position + spoken::FORWARD);
        }
        if let Some(mpv) = &self.mpv {
            mpv.command(&["playlist-next"]);
        }
    }

    fn seek(&self, fraction: f32) {
        // En audiolibros la barra abarca el capítulo.
        let target = self.state.borrow().spoken.as_ref().map(|s| {
            let (start, end, _) = s.span();
            start + (end - start) * fraction as f64
        });
        if let Some(target) = target {
            self.seek_spoken(target);
        } else if let Some(mpv) = &self.mpv {
            mpv.command(&["seek", &format!("{:.2}", fraction * 100.0), "absolute-percent"]);
        }
    }

    fn set_eq(&self, preset: i32, band: Option<(usize, f32)>) {
        let filter = {
            let mut state = self.state.borrow_mut();
            if let Some((band, gain)) = band.filter(|(b, _)| *b < eq::BANDS.len()) {
                state.config.eq_gains[band] = gain;
            }
            state.config.eq = preset;
            state.config.save();
            eq::filter(preset, &state.config.eq_gains)
        };
        self.main.set_eq_preset(preset);
        if let Some(mpv) = &self.mpv {
            mpv.set("af", &filter);
        }
    }

    fn set_volume(&self, volume: f32) {
        let volume = volume.clamp(0.0, 1.0);
        self.state.borrow_mut().config.volume = volume;
        if let Some(mpv) = &self.mpv {
            mpv.set("volume", &format!("{:.0}", volume * 100.0));
        }
        self.each_player(|player, _| player.set_volume(volume));
    }

    /// Lee el estado de mpv y lo pasa a las tres ventanas.
    fn tick(self: &Rc<Self>) {
        let Some(mpv) = &self.mpv else { return };
        mpv.drain();
        self.tick_sleep();
        let events = self.state.borrow().media.as_ref().map(media::Media::events).unwrap_or_default();
        for event in events {
            match event {
                media::Event::Toggle => self.toggle(),
                media::Event::Play => mpv.set("pause", "no"),
                media::Event::Pause => mpv.set("pause", "yes"),
                media::Event::Next => self.next(),
                media::Event::Previous => self.previous(),
                media::Event::SeekTo(seconds) => {
                    let start = self.state.borrow().spoken.as_ref().map(|s| s.span().0);
                    match start {
                        Some(start) => self.seek_spoken(start + seconds),
                        None => mpv.command(&["seek", &format!("{seconds:.2}"), "absolute"]),
                    }
                }
                media::Event::Raise => self.restore(),
            }
        }

        if self.state.borrow().spoken.is_some() {
            if self.tick_spoken(TICK.as_secs_f64()) {
                self.show_spoken(mpv.get("pause").as_deref() != Some("yes"));
            }
            return;
        }

        let position = mpv.number("playlist-pos").filter(|p| *p >= 0.0).map(|p| p as usize);
        let idle = mpv.get("idle-active").as_deref() == Some("yes");
        let song = position.filter(|_| !idle).and_then(|p| self.state.borrow().queue.get(p).cloned());
        let Some(song) = song else {
            self.commit_play();
            self.each_player(|player, _| {
                player.set_active(false);
                player.set_playing(false);
            });
            if let Some(media) = self.state.borrow_mut().media.as_mut() {
                media.stopped();
            }
            return;
        };

        let playing = mpv.get("pause").as_deref() != Some("yes");
        let elapsed = mpv.number("time-pos").unwrap_or(0.0);
        let total = mpv.number("duration").filter(|d| *d > 0.0).unwrap_or(song.duration as f64);

        let changed = self.state.borrow().announced != song.id;
        if changed {
            self.commit_play();
            {
                let mut state = self.state.borrow_mut();
                state.current_play = Some((song.clone(), chrono::Local::now().timestamp()));
                state.index = position.unwrap_or(0);
                state.announced = song.id.clone();
                state.counted = false;
                state.listened = 0.0;
                if let Some(media) = state.media.as_mut() {
                    media.song(&song.title, &song.artist, &song.album, total, None);
                }
            }
            self.song_changed(&song);
        }

        let progress = if total > 0.0 { (elapsed / total) as f32 } else { 0.0 };
        self.each_player(|player, _| {
            player.set_active(true);
            player.set_spoken(false);
            player.set_playing(playing);
            player.set_progress(progress);
            player.set_elapsed(clock(elapsed).into());
            player.set_total(clock(total).into());
        });

        self.follow_lyrics(elapsed);

        // Se cuenta como escuchada a la mitad o a los 4 minutos de escucha real.
        let report = {
            let mut state = self.state.borrow_mut();
            if let Some(media) = state.media.as_mut() {
                media.playback(playing, elapsed);
            }
            if playing {
                state.listened += TICK.as_secs_f64();
            }
            let due = !state.counted && total > 30.0 && state.listened >= (total / 2.0).min(240.0);
            if due {
                state.counted = true;
                // Las listas y recomendaciones ven la escucha sin volver a pedirlo todo.
                if let Some(known) = state.all_songs.iter_mut().find(|s| s.id == song.id) {
                    known.play_count += 1;
                    known.played = chrono::Utc::now().to_rfc3339();
                }
            }
            state.client.clone().filter(|_| due)
        };
        if let Some(client) = report {
            std::thread::spawn(move || client.scrobble(&song.id, true));
        }
    }

    fn show_spoken(&self, playing: bool) {
        let (title, author, chapter, start, end, position) = {
            let state = self.state.borrow();
            let Some(spoken) = &state.spoken else { return };
            let (start, end, chapter) = spoken.span();
            let chapter = chapter.unwrap_or("").to_string();
            (spoken.session.title.clone(), spoken.session.author.clone(), chapter, start, end, spoken.position)
        };
        let elapsed = (position - start).max(0.0);
        let total = (end - start).max(0.0);
        let changed = {
            let mut state = self.state.borrow_mut();
            let mark = format!("{title}\n{chapter}");
            let changed = state.announced != mark;
            state.announced = mark;
            if let Some(media) = state.media.as_mut() {
                if changed {
                    let shown = if chapter.is_empty() { &title } else { &chapter };
                    media.song(shown, &author, &title, total, None);
                }
                media.playback(playing, elapsed);
            }
            changed
        };
        self.each_player(|player, _| {
            player.set_active(true);
            player.set_spoken(true);
            player.set_playing(playing);
            player.set_artist((&author).into());
            player.set_chapter((&chapter).into());
            player.set_remaining(((total - elapsed) / 60.0).ceil() as i32);
            player.set_progress(if total > 0.0 { (elapsed / total) as f32 } else { 0.0 });
            player.set_elapsed(clock(elapsed).into());
            player.set_total(clock(total).into());
        });
        if changed {
            self.show_items();
        }
    }

    fn song_changed(self: &Rc<Self>, song: &Song) {
        self.load_lyrics();
        self.each_player(|player, _| {
            player.set_title((&song.title).into());
            player.set_artist((&song.artist).into());
            player.set_chapter("".into());
            player.set_cover(Image::default());
        });
        if matches!(self.main.get_page().as_str(), "album" | "artist" | "favourites" | "search" | "replay" | "smart-edit") {
            self.show_tracks();
        }
        if self.main.get_panel() == 1 {
            self.show_queue();
        }
        let Some(client) = self.state.borrow().client.clone() else {
            return;
        };
        let (now, id) = (client.clone(), song.id.clone());
        std::thread::spawn(move || now.scrobble(&id, false));
        let meta = [song.title.clone(), song.artist.clone(), song.album.clone()];
        let saved = {
            let state = self.state.borrow();
            let group =
                state.downloads.groups.iter().find(|g| !g.cover.is_empty() && g.songs.iter().any(|s| s.id == song.id));
            group.map(|g| g.cover.clone())
        };
        match saved {
            Some(file) => self.load_player_cover(Source::File, file, meta),
            None => self.load_player_cover(Source::Music(Some(client)), song.cover_art.clone(), meta),
        }
    }

    /// Carátula grande, color de acento y datos para el sistema de lo que empieza a sonar.
    fn load_player_cover(&self, source: Source, cover: String, meta: [String; 3]) {
        let (ticket, session) = {
            let mut state = self.state.borrow_mut();
            state.cover_ticket += 1;
            (state.cover_ticket, state.session)
        };
        // Una por ventana y en el orden de `each_player`: principal, barra mini, carátula y libro.
        let shown = [
            (self.main.window(), 64.0),
            (self.bar.window(), 80.0),
            (self.cover.window(), 320.0),
            (self.book.window(), 88.0),
        ];
        let sides = shown.map(|(window, side): (&slint::Window, f32)| (side * window.scale_factor()).round() as i32);
        std::thread::spawn(move || {
            let result = source.cover(&cover, PLAYER_COVER_SIZE).and_then(|bytes| {
                let image = image::load_from_memory(&bytes).ok()?;
                let images = sides.map(|side| scaled(&image, side));
                // Para el sistema (MPRIS): un archivo local, nunca la URL del servidor.
                let file = config::cache_dir().and_then(|dir| {
                    std::fs::create_dir_all(&dir).ok()?;
                    let path = dir.join("now-playing");
                    std::fs::write(&path, &bytes).ok()?;
                    Some(path)
                });
                Some((images, file))
            });
            let _ = slint::invoke_from_event_loop(move || {
                with_app(|app| {
                    let current = {
                        let state = app.state.borrow();
                        state.cover_ticket == ticket && state.session == session
                    };
                    let Some((images, file)) = result.filter(|_| current) else { return };
                    if let Some(media) = app.state.borrow_mut().media.as_mut() {
                        media.song(&meta[0], &meta[1], &meta[2], 0.0, file.as_deref());
                    }
                    app.paint(images);
                })
            });
        });
    }

    fn paint(&self, images: [Pixels; 4]) {
        let tone = accent(&images[2]);
        let images = images.map(Image::from_rgba8);
        let window = std::cell::Cell::new(0);
        self.each_player(|player, theme| {
            player.set_cover(images[window.replace(window.get() + 1)].clone());
            let (hue, strength) = tone.unwrap_or((55.0, 0.6));
            let saturation = 0.25 + 0.3 * strength;
            theme.set_accent(slint::Color::from_hsva(hue, saturation, 0.88, 1.0));
            theme.set_on_accent(slint::Color::from_hsva(hue, 0.9, 0.2, 1.0));
            theme.set_tint(slint::Color::from_hsva(hue, saturation * 0.6, 0.11, 1.0));
        });
    }

    fn open_mini(&self) {
        let (spoken, large) = {
            let state = self.state.borrow();
            (state.spoken.is_some(), state.mini_large)
        };
        let shown = if spoken {
            self.book.show()
        } else if large {
            self.cover.show()
        } else {
            self.bar.show()
        };
        if shown.is_ok() {
            let _ = self.main.hide();
        }
    }

    fn switch_mini(&self) {
        let large = {
            let mut state = self.state.borrow_mut();
            state.mini_large = !state.mini_large;
            state.mini_large
        };
        let (from, to) =
            if large { (self.bar.window(), self.cover.window()) } else { (self.cover.window(), self.bar.window()) };
        to.set_position(from.position());
        let _ = to.show();
        let _ = from.hide();
    }

    fn restore(&self) {
        if self.main.show().is_ok() {
            let _ = self.bar.hide();
            let _ = self.cover.hide();
            let _ = self.book.hide();
        }
    }
}

const TICK: Duration = Duration::from_millis(250);

fn drag(window: &slint::Window, x: f32, y: f32) {
    let position = window.position();
    let scale = window.scale_factor();
    window.set_position(slint::PhysicalPosition::new(position.x + (x * scale) as i32, position.y + (y * scale) as i32));
}

/// Cuatro hilos para carátulas; las más recientes primero son las que se ven.
fn cover_workers() -> mpsc::Sender<(u64, Source, String)> {
    let (sender, receiver) = mpsc::channel::<(u64, Source, String)>();
    let receiver = Arc::new(Mutex::new(receiver));
    for _ in 0..4 {
        let receiver = receiver.clone();
        std::thread::spawn(move || {
            loop {
                let job = receiver.lock().ok().and_then(|r| r.recv().ok());
                let Some((session, source, key)) = job else {
                    return;
                };
                let (side, id) = key.split_once('|').unwrap_or(("300", &key));
                let side: i32 = side.parse().unwrap_or(300);
                let plain = id
                    .strip_prefix("abs:")
                    .or_else(|| id.strip_prefix("url:"))
                    .or_else(|| id.strip_prefix("dl:"))
                    .unwrap_or(id);
                let asked = side.unsigned_abs().max(COVER_SIZE);
                let image = source.cover(plain, asked).and_then(|b| image::load_from_memory(&b).ok());
                let pixels = image.map(|i| scaled(&i, side));
                let _ = slint::invoke_from_event_loop(move || {
                    with_app(|app| {
                        if app.state.borrow().session == session {
                            app.store_cover(key, pixels);
                        }
                    })
                });
            }
        });
    }
    sender
}

fn main() -> Result<(), slint::PlatformError> {
    // Por software gasta menos memoria que con OpenGL; SLINT_BACKEND permite cambiarlo.
    if std::env::var_os("SLINT_BACKEND").is_none() {
        let _ = slint::BackendSelector::new().renderer_name("software".into()).select();
    }
    let main = AppWindow::new()?;
    let bar = MiniBar::new()?;
    let cover = MiniCover::new()?;
    let book = MiniBook::new()?;
    let spanish = sys_locale::get_locale().is_some_and(|l| l.starts_with("es"));
    if spanish {
        let _ = slint::select_bundled_translation("es");
    }

    let mut config = Config::load();
    if config.device.is_empty() {
        config.device = format!("{:016x}", rand::random::<u64>());
        config.save();
    }
    // Un solo hilo para lo que hay que contar al servidor, en orden.
    let (reports, report_jobs) = mpsc::channel::<Job>();
    let reporter = std::thread::spawn(move || {
        for job in report_jobs {
            job();
        }
    });
    main.set_abs_server((&config.abs_server).into());
    main.set_abs_user((&config.abs_user).into());
    main.set_server((&config.server).into());
    main.set_user((&config.user).into());
    main.set_gain_index(GAINS.iter().position(|g| *g == config.gain).unwrap_or(2) as i32);

    // El dibujado por software solo compone transparencia en X11; en Wayland y Windows las esquinas
    // saldrían negras.
    let rounded = cfg!(target_os = "linux") && std::env::var_os("WAYLAND_DISPLAY").is_none_or(|d| d.is_empty());
    bar.set_rounded(rounded);
    cover.set_rounded(rounded);
    book.set_rounded(rounded);
    main.set_tags_server((&config.tags_url).into());
    main.set_logos(config.logos);
    main.set_lrclib(config.lrclib);
    main.set_translate(config.translate);
    main.set_eq_preset(config.eq);
    main.set_eq_gains(ModelRc::new(VecModel::from(config.eq_gains.to_vec())));

    let mpv = mpv::Mpv::new();
    if let Some(mpv) = &mpv {
        mpv.set("replaygain", &config.gain);
        mpv.set("af", &eq::filter(config.eq, &config.eq_gains));
    }
    let volume = config.volume;
    let columns = main.get_columns() as usize;
    let app = Rc::new(App {
        main,
        bar,
        cover,
        book,
        mpv,
        state: RefCell::new(State {
            config: config.clone(),
            columns,
            media: media::Media::new(),
            downloads: downloads::Library::load(),
            reports: Some(reports),
            smart: discover::load_smart(spanish),
            plays: replay::load(discover::plays_file().as_deref()),
            replay_period: 1,
            ..State::default()
        }),
        fetch: cover_workers(),
        spanish,
    });
    APP.with(|a| *a.borrow_mut() = Some(app.clone()));

    app.set_volume(volume);
    app.each_player(|player, _| player.set_speed(config.speed));
    app.each_player(|player, _| {
        player.on_toggle(|| with_app(|a| a.toggle()));
        player.on_previous(|| with_app(|a| a.previous()));
        player.on_next(|| with_app(|a| a.next()));
        player.on_seek(|v| with_app(|a| a.seek(v)));
        player.on_set_volume(|v| with_app(|a| a.set_volume(v)));
        player.on_cycle_speed(|| with_app(|a| a.cycle_speed()));
        player.on_cycle_sleep(|| with_app(|a| a.cycle_sleep()));
    });
    let ui = &app.main;
    ui.on_connect(|| with_app(|a| a.connect()));
    ui.on_disconnect(|| with_app(|a| a.disconnect()));
    ui.on_connect_abs_now(|| with_app(|a| a.connect_abs()));
    ui.on_disconnect_abs(|| {
        with_app(|a| {
            a.forget_spoken_downloads();
            a.sign_out_abs();
        })
    });
    ui.on_open_album(|album| with_app(|a| a.open_card(album)));
    ui.on_back(|| with_app(|a| a.back()));
    ui.on_play_card(|card| with_app(|a| a.play_card(card)));
    ui.on_set_home_filter(|filter| {
        with_app(|a| {
            a.state.borrow_mut().home_filter = filter;
            a.show_home();
        })
    });
    ui.on_set_replay_period(|period| {
        with_app(|a| {
            a.state.borrow_mut().replay_period = period;
            a.show_replay();
        })
    });
    ui.on_save_as_playlist(|| with_app(|a| a.save_as_playlist()));
    ui.on_smart_edit(|| with_app(|a| a.edit_smart()));
    ui.on_smart_done(|| with_app(|a| a.finish_smart()));
    ui.on_smart_remove(|| with_app(|a| a.delete_smart()));
    ui.on_smart_renamed(|name| with_app(|a| a.change_smart(false, |l| l.name = name.to_string())));
    ui.on_smart_rule_edited(|i, value| {
        with_app(|a| {
            a.change_smart(false, |l| {
                if let Some(rule) = l.rules.get_mut(i.max(0) as usize) {
                    rule.value = value.to_string();
                }
            })
        })
    });
    ui.on_smart_rule_removed(|i| {
        with_app(|a| {
            a.change_smart(true, |l| {
                if (i as usize) < l.rules.len() {
                    l.rules.remove(i as usize);
                }
            })
        })
    });
    ui.on_smart_rule_added(|i| {
        with_app(|a| {
            a.change_smart(true, |l| {
                if let Some(kind) = smart::KINDS.get(i.max(0) as usize) {
                    l.rules.push(smart::Rule::new(*kind));
                }
            })
        })
    });
    ui.on_smart_sorted(|i| {
        with_app(|a| a.change_smart(false, |l| l.sort = smart::SORTS[(i.max(0) as usize).min(smart::SORTS.len() - 1)]))
    });
    ui.on_smart_limited(|i| {
        with_app(|a| a.change_smart(false, |l| l.limit = smart::LIMITS[(i.max(0) as usize).min(smart::LIMITS.len() - 1)]))
    });
    ui.on_play_all(|shuffle| with_app(|a| a.play_all(shuffle)));
    ui.on_shuffle_all(|| with_app(|a| a.shuffle_all()));
    ui.on_open_artist(|| with_app(|a| a.open_album_artist()));
    ui.on_album_favourite(|| with_app(|a| a.album_favourite()));
    ui.on_album_rate(|n| with_app(|a| a.album_rate(n)));
    ui.on_album_queue(|next| with_app(|a| a.album_queue(next)));
    ui.on_album_link(|| with_app(|a| a.album_link()));
    ui.on_artist_favourite(|| with_app(|a| a.artist_favourite()));
    ui.on_artist_mix(|| with_app(|a| a.artist_mix()));
    ui.on_song_favourite(|i| with_app(|a| a.song_favourite(i.max(0) as usize)));
    ui.on_open_menu(|i| with_app(|a| a.open_menu(i.max(0) as usize)));
    ui.on_menu_pick(|what| with_app(|a| a.menu_pick(&what)));
    ui.on_menu_rate(|n| with_app(|a| a.menu_rate(n)));
    ui.on_menu_add_to(|i| with_app(|a| a.menu_add_to(i.max(0) as usize)));
    ui.on_save_queue(|name| with_app(|a| a.save_queue(name.to_string())));
    ui.on_sort_changed(|i| with_app(|a| a.sort_albums(i)));
    ui.on_toggle_download(|| with_app(|a| a.toggle_download()));
    ui.on_episode_download(|i| with_app(|a| a.toggle_episode_download(i.max(0) as usize)));
    ui.on_add_bookmark(|| with_app(|a| a.add_bookmark()));
    ui.on_delete_bookmark(|i| with_app(|a| a.delete_bookmark(i.max(0) as usize)));
    ui.on_play_bookmark(|i| with_app(|a| a.play_bookmark(i.max(0) as usize)));
    ui.on_toggle_finished(|| with_app(|a| a.toggle_finished()));
    ui.on_rename_playlist(|name| with_app(|a| a.rename_playlist(name.to_string())));
    ui.on_delete_playlist(|| with_app(|a| a.delete_playlist()));
    ui.on_eq_changed(|preset| with_app(|a| a.set_eq(preset, None)));
    ui.on_eq_band(|band, gain| with_app(|a| a.set_eq(eq::CUSTOM, Some((band.max(0) as usize, gain)))));
    ui.on_save_options(|| with_app(|a| a.save_options()));
    ui.on_translate_toggled(|on| {
        with_app(|a| {
            let mut state = a.state.borrow_mut();
            state.config.translate = on;
            state.config.save();
        })
    });
    ui.on_play_track(|i| {
        with_app(|a| {
            let row = i.max(0) as usize;
            if a.main.get_page() == "item" { a.play_item(Some(row)) } else { a.play_from(row) }
        })
    });
    ui.on_resume(|| with_app(|a| a.play_item(None)));
    ui.on_open_mini(|| with_app(|a| a.open_mini()));
    ui.on_search_all(|text| with_app(|a| a.search_all(text.to_string())));
    ui.on_toggle_panel(|panel| with_app(|a| a.toggle_panel(panel)));
    ui.on_play_queued(|i| with_app(|a| a.play_queue(i.max(0) as usize)));
    ui.on_seek_lyric(|i| with_app(|a| a.seek_lyric(i.max(0) as usize)));
    ui.on_go(|page| with_app(|a| a.go(&page)));
    ui.on_search(|text| {
        with_app(|a| {
            a.state.borrow_mut().filter = text.to_string();
            a.show_grid();
        })
    });
    ui.on_columns_changed(|n| {
        with_app(|a| {
            a.state.borrow_mut().columns = n.max(1) as usize;
            a.show_grid();
        })
    });
    ui.on_gain_changed(|i| {
        with_app(|a| {
            let gain = GAINS[i.clamp(0, 2) as usize];
            let mut state = a.state.borrow_mut();
            state.config.gain = gain.into();
            state.config.save();
            if let Some(mpv) = &a.mpv
                && state.spoken.is_none()
            {
                mpv.set("replaygain", gain);
            }
        })
    });
    ui.on_art(|id, _generation, side| {
        let mut image = Image::default();
        with_app(|a| image = a.art(&id, side));
        image
    });

    app.bar.on_drag(|x, y| with_app(|a| drag(a.bar.window(), x, y)));
    app.cover.on_drag(|x, y| with_app(|a| drag(a.cover.window(), x, y)));
    app.book.on_drag(|x, y| with_app(|a| drag(a.book.window(), x, y)));
    app.book.on_restore(|| with_app(|a| a.restore()));
    app.bar.on_restore(|| with_app(|a| a.restore()));
    app.cover.on_restore(|| with_app(|a| a.restore()));
    app.bar.on_change_style(|| with_app(|a| a.switch_mini()));
    app.cover.on_change_style(|| with_app(|a| a.switch_mini()));
    // Cerrar desde un minirreproductor (Alt+F4) vuelve a la ventana principal.
    for window in [app.bar.window(), app.cover.window(), app.book.window()] {
        window.on_close_requested(|| {
            with_app(|a| {
                let _ = a.main.show();
            });
            slint::CloseRequestResponse::HideWindow
        });
    }
    app.main.window().on_close_requested(|| {
        let _ = slint::quit_event_loop();
        slint::CloseRequestResponse::HideWindow
    });

    // Sesiones guardadas. El llavero puede no responder: el formulario no lo espera.
    if !config.server.is_empty() && !config.user.is_empty() {
        let saved = config.clone();
        background(
            &app,
            move || saved.password(),
            |app, password| {
                if let Some(password) = password.filter(|_| app.state.borrow().client.is_none()) {
                    let config = app.state.borrow().config.clone();
                    app.start(Client::new(&config.server, &config.user, &password));
                    if app.main.get_page() == "connect" {
                        app.go("home");
                    }
                }
            },
        );
    }
    if !config.abs_server.is_empty() && !config.abs_user.is_empty() {
        let saved = config.clone();
        background(
            &app,
            move || saved.tokens(),
            |app, tokens| {
                if let Some(tokens) = tokens.filter(|_| app.state.borrow().abs.is_none()) {
                    app.start_abs(tokens);
                    if app.main.get_page() == "connect" {
                        app.go("home");
                    }
                }
            },
        );
    }

    let timer = slint::Timer::default();
    timer.start(slint::TimerMode::Repeated, TICK, || with_app(|a| a.tick()));

    app.main.show()?;
    slint::run_event_loop_until_quit()?;
    app.state.borrow().config.save();
    // Guardar por dónde iba antes de salir.
    app.stop_playback();
    app.state.borrow_mut().reports = None;
    let deadline = std::time::Instant::now() + Duration::from_secs(5);
    while !reporter.is_finished() && std::time::Instant::now() < deadline {
        std::thread::sleep(Duration::from_millis(50));
    }
    APP.with(|a| a.borrow_mut().take());
    Ok(())
}
