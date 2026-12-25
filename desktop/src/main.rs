#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]

mod config;
mod media;
mod mpv;
mod subsonic;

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
/// Carátulas decodificadas que se guardan en memoria (256 px: unos 32 MB).
const COVER_LIMIT: usize = 128;
const COVER_SIZE: u32 = 256;
const PLAYER_COVER_SIZE: u32 = 640;

type Pixels = SharedPixelBuffer<Rgba8Pixel>;

struct App {
    main: AppWindow,
    bar: MiniBar,
    cover: MiniCover,
    mpv: Option<mpv::Mpv>,
    state: RefCell<State>,
    fetch: mpsc::Sender<(u64, Client, String)>,
}

#[derive(Default)]
struct State {
    config: Config,
    client: Option<Client>,
    /// Sube al cambiar de cuenta: descarta respuestas que llegan tarde.
    session: u64,
    albums: Vec<subsonic::Album>,
    filter: String,
    columns: usize,
    album_id: String,
    album_songs: Vec<Song>,
    queue: Vec<Song>,
    index: usize,
    /// Canción ya anunciada al servidor y si ya se contó como escuchada.
    announced: String,
    counted: bool,
    listened: f64,
    covers: HashMap<String, Image>,
    cover_order: VecDeque<String>,
    pending: HashSet<String>,
    http_confirmed: String,
    mini_large: bool,
    media: Option<media::Media>,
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

fn decode(bytes: &[u8]) -> Option<Pixels> {
    let image = image::load_from_memory(bytes).ok()?.into_rgba8();
    Some(Pixels::clone_from_slice(image.as_raw(), image.width(), image.height()))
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
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    fn start(self: &Rc<Self>, client: Client) {
        self.state.borrow_mut().client = Some(client.clone());
        self.main.set_page("albums".into());
        self.main.set_busy(true);
        self.main.set_notice(if self.mpv.is_some() { 0 } else { 5 });
        background(
            self,
            move || client.albums(),
            |app, result| {
                app.main.set_busy(false);
                match result {
                    Ok(albums) => {
                        app.state.borrow_mut().albums = albums;
                        app.show_albums();
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    fn disconnect(&self) {
        if let Some(mpv) = &self.mpv {
            mpv.command(&["stop"]);
        }
        let config = {
            let mut state = self.state.borrow_mut();
            let config = state.config.clone();
            state.session += 1;
            state.client = None;
            state.albums.clear();
            state.queue.clear();
            state.covers.clear();
            state.cover_order.clear();
            state.pending.clear();
            state.announced.clear();
            config.save();
            config
        };
        std::thread::spawn(move || config.forget_password());
        self.each_player(|player, _| player.set_active(false));
        self.main.set_busy(false);
        self.main.set_notice(0);
        self.main.set_page("connect".into());
    }

    fn show_albums(&self) {
        let state = self.state.borrow();
        let filter = state.filter.to_lowercase();
        let matching: Vec<Album> = state
            .albums
            .iter()
            .filter(|a| {
                filter.is_empty() || a.name.to_lowercase().contains(&filter) || a.artist.to_lowercase().contains(&filter)
            })
            .map(|a| Album {
                id: (&a.id).into(),
                title: (&a.name).into(),
                artist: (&a.artist).into(),
                cover: (&a.cover_art).into(),
            })
            .collect();
        let rows: Vec<AlbumRow> = matching
            .chunks(state.columns.max(1))
            .map(|c| AlbumRow { albums: ModelRc::new(VecModel::from(c.to_vec())) })
            .collect();
        self.main.set_rows(ModelRc::new(VecModel::from(rows)));
    }

    /// Carátula desde la caché; si falta, la pide y la vista se repinta al llegar.
    fn art(&self, id: &str) -> Image {
        if id.is_empty() {
            return Image::default();
        }
        let mut state = self.state.borrow_mut();
        if let Some(image) = state.covers.get(id) {
            return image.clone();
        }
        if let Some(client) = state.client.clone()
            && state.pending.insert(id.to_string())
        {
            let _ = self.fetch.send((state.session, client, id.to_string()));
        }
        Image::default()
    }

    fn store_cover(&self, id: String, pixels: Option<Pixels>) {
        {
            let mut state = self.state.borrow_mut();
            // Si falló, se queda una imagen vacía para no pedirla sin parar.
            let image = pixels.map(Image::from_rgba8).unwrap_or_default();
            state.covers.insert(id.clone(), image);
            state.cover_order.push_back(id);
            while state.cover_order.len() > COVER_LIMIT {
                if let Some(old) = state.cover_order.pop_front() {
                    state.covers.remove(&old);
                    state.pending.remove(&old);
                }
            }
        }
        self.main.set_cover_generation(self.main.get_cover_generation().wrapping_add(1));
    }

    fn open_album(self: &Rc<Self>, album: Album) {
        let id = album.id.to_string();
        let Some(client) = self.state.borrow().client.clone() else {
            return;
        };
        self.state.borrow_mut().album_id = id.clone();
        self.state.borrow_mut().album_songs.clear();
        self.main.set_album(album);
        self.main.set_tracks(ModelRc::default());
        self.main.set_busy(true);
        self.main.set_notice(if self.mpv.is_some() { 0 } else { 5 });
        self.main.set_page("album".into());
        let asked = id.clone();
        background(
            self,
            move || client.album_songs(&asked),
            move |app, result| {
                if app.state.borrow().album_id != id {
                    return;
                }
                app.main.set_busy(false);
                match result {
                    Ok(songs) => {
                        app.state.borrow_mut().album_songs = songs;
                        app.show_tracks();
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    fn show_tracks(&self) {
        let state = self.state.borrow();
        let current = state.queue.get(state.index).map(|s| s.id.as_str());
        let tracks: Vec<Track> = state
            .album_songs
            .iter()
            .map(|s| Track {
                title: (&s.title).into(),
                artist: (&s.artist).into(),
                length: clock(s.duration as f64).into(),
                number: s.track as i32,
                current: current == Some(s.id.as_str()),
            })
            .collect();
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
        let Some(mpv) = &self.mpv else { return };
        {
            let mut state = self.state.borrow_mut();
            let Some(client) = state.client.clone() else {
                return;
            };
            if index >= state.album_songs.len() {
                return;
            }
            state.queue = state.album_songs.clone();
            state.index = index;
            state.announced.clear();
            mpv.set("pause", "yes");
            for (i, song) in state.queue.iter().enumerate() {
                mpv.command(&["loadfile", &client.stream_url(&song.id), if i == 0 { "replace" } else { "append" }]);
            }
        }
        mpv.command(&["playlist-play-index", &index.to_string()]);
        mpv.set("pause", "no");
    }

    fn toggle(&self) {
        if let Some(mpv) = &self.mpv {
            mpv.command(&["cycle", "pause"]);
        }
    }

    fn previous(&self) {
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
        if let Some(mpv) = &self.mpv {
            mpv.command(&["playlist-next"]);
        }
    }

    fn seek(&self, fraction: f32) {
        if let Some(mpv) = &self.mpv {
            mpv.command(&["seek", &format!("{:.2}", fraction * 100.0), "absolute-percent"]);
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
        let events = self.state.borrow().media.as_ref().map(media::Media::events).unwrap_or_default();
        for event in events {
            match event {
                media::Event::Toggle => self.toggle(),
                media::Event::Play => mpv.set("pause", "no"),
                media::Event::Pause => mpv.set("pause", "yes"),
                media::Event::Next => self.next(),
                media::Event::Previous => self.previous(),
                media::Event::SeekTo(seconds) => mpv.command(&["seek", &format!("{seconds:.2}"), "absolute"]),
                media::Event::Raise => self.restore(),
            }
        }

        let position = mpv.number("playlist-pos").filter(|p| *p >= 0.0).map(|p| p as usize);
        let idle = mpv.get("idle-active").as_deref() == Some("yes");
        let song = position.filter(|_| !idle).and_then(|p| self.state.borrow().queue.get(p).cloned());
        let Some(song) = song else {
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
            {
                let mut state = self.state.borrow_mut();
                state.index = position.unwrap_or(0);
                state.announced = song.id.clone();
                state.counted = false;
                state.listened = 0.0;
                if let Some(media) = state.media.as_mut() {
                    media.song(&song.title, &song.artist, &song.album, total, None);
                }
            }
            self.song_changed(&song, total);
        }

        let progress = if total > 0.0 { (elapsed / total) as f32 } else { 0.0 };
        self.each_player(|player, _| {
            player.set_active(true);
            player.set_playing(playing);
            player.set_progress(progress);
            player.set_elapsed(clock(elapsed).into());
            player.set_total(clock(total).into());
        });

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
            }
            state.client.clone().filter(|_| due)
        };
        if let Some(client) = report {
            std::thread::spawn(move || client.scrobble(&song.id, true));
        }
    }

    fn song_changed(self: &Rc<Self>, song: &Song, total: f64) {
        self.each_player(|player, _| {
            player.set_title((&song.title).into());
            player.set_artist((&song.artist).into());
            player.set_cover(Image::default());
        });
        self.show_tracks();
        let Some(client) = self.state.borrow().client.clone() else {
            return;
        };
        let song = song.clone();
        let (now, id) = (client.clone(), song.id.clone());
        std::thread::spawn(move || now.scrobble(&id, false));
        let cover = song.cover_art.clone();
        background(
            self,
            move || {
                let bytes = client.cover(&cover, PLAYER_COVER_SIZE)?;
                let pixels = decode(&bytes)?;
                // Para el sistema (MPRIS): un archivo local, nunca la URL con el token.
                let file = config::cache_dir().and_then(|dir| {
                    std::fs::create_dir_all(&dir).ok()?;
                    let path = dir.join("now-playing");
                    std::fs::write(&path, &bytes).ok()?;
                    Some(path)
                });
                Some((pixels, file))
            },
            move |app, result| {
                if app.state.borrow().announced != song.id {
                    return;
                }
                let Some((pixels, file)) = result else { return };
                if let Some(media) = app.state.borrow_mut().media.as_mut() {
                    media.song(&song.title, &song.artist, &song.album, total, file.as_deref());
                }
                let tone = accent(&pixels);
                let image = Image::from_rgba8(pixels);
                app.each_player(|player, theme| {
                    player.set_cover(image.clone());
                    let (hue, strength) = tone.unwrap_or((55.0, 0.6));
                    let saturation = 0.25 + 0.3 * strength;
                    theme.set_accent(slint::Color::from_hsva(hue, saturation, 0.88, 1.0));
                    theme.set_on_accent(slint::Color::from_hsva(hue, 0.9, 0.2, 1.0));
                    theme.set_tint(slint::Color::from_hsva(hue, saturation * 0.6, 0.11, 1.0));
                });
            },
        );
    }

    fn open_mini(&self) {
        let large = self.state.borrow().mini_large;
        let shown = if large { self.cover.show() } else { self.bar.show() };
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
fn cover_workers() -> mpsc::Sender<(u64, Client, String)> {
    let (sender, receiver) = mpsc::channel::<(u64, Client, String)>();
    let receiver = Arc::new(Mutex::new(receiver));
    for _ in 0..4 {
        let receiver = receiver.clone();
        std::thread::spawn(move || {
            loop {
                let job = receiver.lock().ok().and_then(|r| r.recv().ok());
                let Some((session, client, id)) = job else {
                    return;
                };
                let pixels = client.cover(&id, COVER_SIZE).and_then(|b| decode(&b));
                let _ = slint::invoke_from_event_loop(move || {
                    with_app(|app| {
                        if app.state.borrow().session == session {
                            app.store_cover(id, pixels);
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
    if sys_locale::get_locale().is_some_and(|l| l.starts_with("es")) {
        let _ = slint::select_bundled_translation("es");
    }

    let config = Config::load();
    main.set_server((&config.server).into());
    main.set_user((&config.user).into());
    main.set_gain_index(GAINS.iter().position(|g| *g == config.gain).unwrap_or(2) as i32);

    let mpv = mpv::Mpv::new();
    if let Some(mpv) = &mpv {
        mpv.set("replaygain", &config.gain);
    }
    let volume = config.volume;
    let columns = main.get_columns() as usize;
    let app = Rc::new(App {
        main,
        bar,
        cover,
        mpv,
        state: RefCell::new(State { config: config.clone(), columns, media: media::Media::new(), ..State::default() }),
        fetch: cover_workers(),
    });
    APP.with(|a| *a.borrow_mut() = Some(app.clone()));

    app.set_volume(volume);
    app.each_player(|player, _| {
        player.on_toggle(|| with_app(|a| a.toggle()));
        player.on_previous(|| with_app(|a| a.previous()));
        player.on_next(|| with_app(|a| a.next()));
        player.on_seek(|v| with_app(|a| a.seek(v)));
        player.on_set_volume(|v| with_app(|a| a.set_volume(v)));
    });
    let ui = &app.main;
    ui.on_connect(|| with_app(|a| a.connect()));
    ui.on_disconnect(|| with_app(|a| a.disconnect()));
    ui.on_open_album(|album| with_app(|a| a.open_album(album)));
    ui.on_play_track(|i| with_app(|a| a.play_from(i.max(0) as usize)));
    ui.on_open_mini(|| with_app(|a| a.open_mini()));
    ui.on_go(|page| {
        with_app(|a| {
            a.main.set_busy(false);
            a.main.set_page(page);
            a.show_albums();
        })
    });
    ui.on_search(|text| {
        with_app(|a| {
            a.state.borrow_mut().filter = text.to_string();
            a.show_albums();
        })
    });
    ui.on_columns_changed(|n| {
        with_app(|a| {
            a.state.borrow_mut().columns = n.max(1) as usize;
            a.show_albums();
        })
    });
    ui.on_gain_changed(|i| {
        with_app(|a| {
            let gain = GAINS[i.clamp(0, 2) as usize];
            let mut state = a.state.borrow_mut();
            state.config.gain = gain.into();
            state.config.save();
            if let Some(mpv) = &a.mpv {
                mpv.set("replaygain", gain);
            }
        })
    });
    ui.on_art(|id, _generation| {
        let mut image = Image::default();
        with_app(|a| image = a.art(&id));
        image
    });

    app.bar.on_drag(|x, y| with_app(|a| drag(a.bar.window(), x, y)));
    app.cover.on_drag(|x, y| with_app(|a| drag(a.cover.window(), x, y)));
    app.bar.on_restore(|| with_app(|a| a.restore()));
    app.cover.on_restore(|| with_app(|a| a.restore()));
    app.bar.on_change_style(|| with_app(|a| a.switch_mini()));
    app.cover.on_change_style(|| with_app(|a| a.switch_mini()));
    // Cerrar desde un minirreproductor (Alt+F4) vuelve a la ventana principal.
    for window in [app.bar.window(), app.cover.window()] {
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

    // Sesión guardada. El llavero puede no responder: el formulario no lo espera.
    if !config.server.is_empty() && !config.user.is_empty() {
        let saved = config.clone();
        background(
            &app,
            move || saved.password(),
            |app, password| {
                let waiting = app.state.borrow().client.is_none() && !app.main.get_busy();
                if let Some(password) = password.filter(|_| waiting) {
                    let config = app.state.borrow().config.clone();
                    app.start(Client::new(&config.server, &config.user, &password));
                }
            },
        );
    }

    let timer = slint::Timer::default();
    timer.start(slint::TimerMode::Repeated, TICK, || with_app(|a| a.tick()));

    app.main.show()?;
    slint::run_event_loop_until_quit()?;
    app.state.borrow().config.save();
    APP.with(|a| a.borrow_mut().take());
    Ok(())
}
