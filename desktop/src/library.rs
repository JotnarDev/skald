//! Música: navegación, páginas de álbum y artista, favoritos y menú de canción.

use crate::subsonic::{self, Song};
use crate::{Album, AlbumPageData, AlbumRow, App, ArtistPageData, Source, background, error_code, tags::Tags};
use rand::seq::SliceRandom;
use slint::{Model, ModelRc, VecModel};
use std::rc::Rc;

/// Dónde estaba el usuario, para poder volver.
#[derive(Clone)]
pub enum View {
    Grid(String),
    /// Álbum, lista de reproducción o búsqueda.
    Songs(Album),
    Artist(String, String),
    Search(String),
}

#[derive(Default)]
pub struct ArtistView {
    pub id: String,
    pub favourite: bool,
    pub similar: Vec<subsonic::Artist>,
    pub albums: Vec<subsonic::Album>,
    pub missing: Vec<crate::tags::Release>,
}

pub fn album_card(a: &subsonic::Album, subtitle: &str) -> Album {
    Album {
        kind: "album".into(),
        id: (&a.id).into(),
        title: (&a.name).into(),
        artist: subtitle.into(),
        cover: (&a.cover_art).into(),
    }
}

pub fn artist_card(a: &subsonic::Artist, subtitle: String) -> Album {
    Album {
        kind: "artist".into(),
        id: (&a.id).into(),
        title: (&a.name).into(),
        artist: subtitle.into(),
        cover: (&a.cover_art).into(),
    }
}

fn rows(cards: &[Album], columns: usize) -> ModelRc<AlbumRow> {
    let rows: Vec<AlbumRow> =
        cards.chunks(columns.max(1)).map(|c| AlbumRow { albums: ModelRc::new(VecModel::from(c.to_vec())) }).collect();
    ModelRc::new(VecModel::from(rows))
}

/// La biografía del servidor viene con etiquetas y un enlace al final.
pub fn plain_text(html: &str) -> String {
    let cut = html.find("<a ").map_or(html, |i| &html[..i]);
    let mut text = String::new();
    let mut tag = false;
    for c in cut.chars() {
        match c {
            '<' => tag = true,
            '>' => tag = false,
            _ if !tag => text.push(c),
            _ => {}
        }
    }
    text.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").trim().to_string()
}

impl App {
    /// El puñado de textos que se componen aquí; el resto se traduce en Slint.
    pub fn say<'a>(&self, english: &'a str, spanish: &'a str) -> &'a str {
        if self.spanish { spanish } else { english }
    }

    fn client(&self) -> Option<subsonic::Client> {
        self.state.borrow().client.clone()
    }

    /// Cambia de vista recordando la actual.
    pub fn visit(self: &Rc<Self>, view: View) {
        {
            let mut state = self.state.borrow_mut();
            if let Some(current) = state.view.take() {
                state.history.push(current);
            }
        }
        self.show(view);
    }

    /// El editor no entra en el historial: se vuelve a lo que había debajo.
    pub fn finish_smart(self: &Rc<Self>) {
        let view = self.state.borrow().view.clone();
        match view {
            Some(view) => self.show(view),
            None => self.go("playlists"),
        }
    }

    pub fn back(self: &Rc<Self>) {
        // Un libro o podcast no entra en el historial: se vuelve a la vista desde la que se abrió.
        if self.main.get_page() == "item" {
            let view = self.state.borrow().view.clone();
            match view {
                Some(view) => return self.show(view),
                None => return self.go("home"),
            }
        }
        let previous = self.state.borrow_mut().history.pop();
        match previous {
            Some(view) => self.show(view),
            None => self.go("home"),
        }
    }

    fn show(self: &Rc<Self>, view: View) {
        self.state.borrow_mut().view = Some(view.clone());
        self.main.set_menu_index(-1);
        match view {
            View::Grid(page) => self.show_page(&page),
            View::Songs(card) => self.open_songs(card),
            View::Artist(id, name) => self.open_artist(id, name),
            View::Search(query) => self.open_search(query),
        }
    }

    pub fn open_card(self: &Rc<Self>, card: Album) {
        match card.kind.as_str() {
            "artist" => self.visit(View::Artist(card.id.to_string(), card.title.to_string())),
            "album" | "playlist" | "download" | "mix" | "smart" => self.visit(View::Songs(card)),
            "new-smart" => self.new_smart(),
            "page" => self.go(&card.id),
            "release" => {
                let _ = open::that_detached(format!("https://musicbrainz.org/release-group/{}", card.id));
            }
            _ => self.open_item(card),
        }
    }

    /// Canciones de un álbum, una lista o una búsqueda.
    fn open_songs(self: &Rc<Self>, card: Album) {
        if card.kind == "download" {
            return self.open_download(card);
        }
        if card.kind == "mix" || card.kind == "smart" {
            return self.open_computed(card);
        }
        let Some(client) = self.client() else { return };
        let (kind, id) = (card.kind.to_string(), card.id.to_string());
        let ticket = self.new_view();
        self.main.set_album(card);
        self.main.set_album_page(AlbumPageData::default());
        self.prepare("album");
        self.show_download_button();
        background(
            self,
            move || match kind.as_str() {
                "playlist" => client.playlist_songs(&id).map(|s| (None, s)),
                _ => client.album(&id).map(|mut a| {
                    let songs = std::mem::take(&mut a.song);
                    (Some(a), songs)
                }),
            },
            move |app, result| {
                if app.state.borrow().view_ticket != ticket {
                    return;
                }
                app.main.set_busy(false);
                match result {
                    Ok((album, songs)) => {
                        app.state.borrow_mut().album_songs = songs;
                        app.show_tracks();
                        if let Some(album) = album {
                            app.show_album_facts(album, ticket);
                        }
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    pub fn new_view(&self) -> u64 {
        let mut state = self.state.borrow_mut();
        state.view_ticket += 1;
        state.album_songs.clear();
        state.view_ticket
    }

    pub fn prepare(&self, page: &str) {
        self.main.set_tracks(ModelRc::default());
        self.main.set_busy(true);
        self.main.set_notice(if self.mpv.is_some() { 0 } else { 5 });
        self.main.set_page(page.into());
    }

    fn show_album_facts(self: &Rc<Self>, album: subsonic::Album, ticket: u64) {
        let mut facts = Vec::new();
        if album.year > 0 {
            facts.push(album.year.to_string());
        }
        if !album.genre.is_empty() {
            facts.push(album.genre.clone());
        }
        let count = self.say("songs", "canciones");
        facts.push(format!("{} {count}", album.song_count));
        facts.push(format!("{} min", album.duration.div_ceil(60)));
        // La tarjeta de origen puede traer otro subtítulo (el año, en la página del artista).
        let mut card = self.main.get_album();
        card.artist = (&album.artist).into();
        card.title = (&album.name).into();
        self.main.set_album(card);
        self.main.set_album_page(AlbumPageData {
            artist_id: (&album.artist_id).into(),
            facts: facts.join(" · ").into(),
            favourite: !album.starred.is_empty(),
            rating: album.user_rating as i32,
            ..AlbumPageData::default()
        });
        let (tags, artist, name) = (self.state.borrow().tags.clone(), album.artist.clone(), album.name.clone());
        self.state.borrow_mut().album = album;
        background(
            self,
            move || tags.album(&artist, &name),
            move |app, found| {
                let Some(found) = found.filter(|_| app.state.borrow().view_ticket == ticket) else { return };
                let mut page = app.main.get_album_page();
                page.fact = found.fact.trim().into();
                page.about = found.about.trim().into();
                page.has_link = found.url.starts_with("https://");
                app.state.borrow_mut().album_link = found.url;
                app.main.set_album_page(page);
            },
        );
    }

    pub fn album_link(&self) {
        let url = self.state.borrow().album_link.clone();
        if url.starts_with("https://") {
            let _ = open::that_detached(url);
        }
    }

    pub fn open_album_artist(self: &Rc<Self>) {
        let (id, name) = {
            let state = self.state.borrow();
            (state.album.artist_id.clone(), state.album.artist.clone())
        };
        if !id.is_empty() {
            self.visit(View::Artist(id, name));
        }
    }

    fn open_artist(self: &Rc<Self>, id: String, name: String) {
        let Some(client) = self.client() else { return };
        let ticket = self.new_view();
        self.state.borrow_mut().artist = ArtistView { id: id.clone(), ..ArtistView::default() };
        self.main.set_artist_page(ArtistPageData { name: name.as_str().into(), loading: true, ..Default::default() });
        self.show_artist_grids();
        self.prepare("artist");
        let (tags, logos) = {
            let state = self.state.borrow();
            (state.tags.clone(), state.config.logos)
        };

        // Lo del servidor de música llega primero.
        let asked = (client.clone(), id.clone());
        background(
            self,
            move || asked.0.artist(&asked.1),
            move |app, result| {
                if app.state.borrow().view_ticket != ticket {
                    return;
                }
                app.main.set_busy(false);
                let mut page = app.main.get_artist_page();
                page.loading = false;
                match result {
                    Ok(mut artist) => {
                        artist.album.sort_by(|a, b| b.year.cmp(&a.year).then_with(|| a.name.cmp(&b.name)));
                        page.name = artist.name.as_str().into();
                        page.photo = artist.cover_art.as_str().into();
                        page.favourite = !artist.starred.is_empty();
                        let mut state = app.state.borrow_mut();
                        state.artist.favourite = page.favourite;
                        state.artist.albums = artist.album;
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
                app.main.set_artist_page(page);
                app.show_artist_grids();
            },
        );

        let (songs_client, songs_name) = (client.clone(), name.clone());
        background(
            self,
            move || songs_client.top_songs(&songs_name).unwrap_or_default(),
            move |app, songs| {
                if app.state.borrow().view_ticket == ticket {
                    app.state.borrow_mut().album_songs = songs;
                    app.show_tracks();
                }
            },
        );

        // Biografía y parecidos; la de Music Tags manda sobre la del servidor.
        let (info_client, info_id, info_tags, info_name) = (client, id, tags.clone(), name.clone());
        let logo_name = name.clone();
        background(
            self,
            move || (info_client.artist_info(&info_id).unwrap_or_default(), info_tags.artist(&info_name)),
            move |app, (info, facts)| {
                if app.state.borrow().view_ticket != ticket {
                    return;
                }
                let mut page = app.main.get_artist_page();
                page.summary = plain_text(&info.biography).into();
                let mut logo = None;
                if let Some(facts) = facts {
                    if !facts.summary.trim().is_empty() {
                        page.summary = facts.summary.trim().into();
                    }
                    page.line = app.artist_line(&facts).into();
                    let genres: Vec<&str> = facts.genre.split([',', ';']).map(str::trim).filter(|g| !g.is_empty()).collect();
                    page.genres = genres.join(" · ").into();
                    logo = facts.logo_url;
                }
                if let Some(url) = &logo {
                    page.logo = format!("url:{url}").into();
                }
                app.main.set_artist_page(page);
                app.state.borrow_mut().artist.similar = info.similar_artist;
                app.show_artist_grids();
                if logo.is_none() && logos {
                    app.find_logo(logo_name, ticket);
                }
            },
        );

        background(
            self,
            move || tags.discography(&name),
            move |app, found| {
                let Some(found) = found.filter(|_| app.state.borrow().view_ticket == ticket) else { return };
                let mut page = app.main.get_artist_page();
                if let Some(studio) = found.summary.get("studio").filter(|c| c.total > 0) {
                    page.discography = if found.complete {
                        app.say("Complete discography", "Discografía completa").into()
                    } else {
                        format!("{} {}/{}", app.say("Discography", "Discografía"), studio.have, studio.total).into()
                    };
                }
                app.main.set_artist_page(page);
                let mut missing: Vec<_> = found
                    .groups
                    .into_iter()
                    .filter(|g| g.have.is_none() && (g.upcoming || g.kind == "studio" || g.kind == "ep"))
                    .collect();
                missing.sort_by_key(|g| g.upcoming);
                app.state.borrow_mut().artist.missing = missing;
                app.show_artist_grids();
            },
        );
    }

    fn artist_line(&self, facts: &crate::tags::ArtistFacts) -> String {
        let years = match (facts.started.as_str(), facts.ended.as_str()) {
            ("", "") => String::new(),
            (from, "") => format!("{} {from}", self.say("since", "desde")),
            ("", to) => format!("{} {to}", self.say("until", "hasta")),
            (from, to) => format!("{from} – {to}"),
        };
        let active = if facts.active { self.say("still active", "en activo") } else { "" };
        [facts.country.trim(), years.as_str(), active].into_iter().filter(|s| !s.is_empty()).collect::<Vec<_>>().join(" · ")
    }

    fn find_logo(self: &Rc<Self>, name: String, ticket: u64) {
        background(
            self,
            move || crate::tags::logo(&name),
            move |app, url| {
                if let Some(url) = url.filter(|_| app.state.borrow().view_ticket == ticket) {
                    let mut page = app.main.get_artist_page();
                    page.logo = format!("url:{url}").into();
                    app.main.set_artist_page(page);
                }
            },
        );
    }

    pub fn show_artist_grids(&self) {
        let (albums, missing, similar, columns) = {
            let state = self.state.borrow();
            let artist = &state.artist;
            let albums: Vec<Album> = artist
                .albums
                .iter()
                .map(|a| album_card(a, &if a.year > 0 { a.year.to_string() } else { String::new() }))
                .collect();
            let missing: Vec<Album> = artist
                .missing
                .iter()
                .map(|r| Album {
                    kind: "release".into(),
                    id: (&r.id).into(),
                    title: (&r.title).into(),
                    artist: if r.upcoming {
                        let when = if r.date.is_empty() { &r.year } else { &r.date };
                        format!("{} · {when}", self.say("Upcoming", "Próximo")).into()
                    } else {
                        (&r.year).into()
                    },
                    cover: r
                        .cover_url
                        .as_ref()
                        .map(|u| format!("url:{}", u.replace("front-250", "front-500")))
                        .unwrap_or_default()
                        .into(),
                })
                .collect();
            let similar: Vec<Album> =
                artist.similar.iter().filter(|a| !a.id.is_empty()).map(|a| artist_card(a, String::new())).collect();
            (albums, missing, similar, state.columns)
        };
        self.main.set_artist_albums(rows(&albums, columns));
        self.main.set_artist_missing(rows(&missing, columns));
        self.main.set_artist_similar(rows(&similar, columns));
    }

    pub fn load_artists(self: &Rc<Self>) {
        let Some(client) = self.client() else { return };
        self.main.set_busy(self.state.borrow().artists.is_empty());
        background(
            self,
            move || client.artists(),
            |app, result| {
                let visible = app.main.get_page() == "artists";
                if visible {
                    app.main.set_busy(false);
                }
                match result {
                    Ok(artists) => {
                        app.state.borrow_mut().artists = artists;
                        app.show_grid();
                    }
                    Err(e) if visible => app.main.set_notice(error_code(e)),
                    Err(_) => {}
                }
            },
        );
    }

    pub fn show_artists(&self) {
        let cards: Vec<Album> = {
            let state = self.state.borrow();
            let filter = state.filter.to_lowercase();
            let word = self.say("albums", "álbumes");
            state
                .artists
                .iter()
                .filter(|a| a.name.to_lowercase().contains(&filter))
                .map(|a| artist_card(a, format!("{} {word}", a.album_count)))
                .collect()
        };
        self.set_cards(cards);
    }

    pub fn load_favourites(self: &Rc<Self>) {
        let Some(client) = self.client() else { return };
        let ticket = self.new_view();
        self.main.set_tracks(ModelRc::default());
        self.main.set_busy(true);
        background(
            self,
            move || client.starred(),
            move |app, result| {
                if app.state.borrow().view_ticket != ticket {
                    return;
                }
                app.main.set_busy(false);
                match result {
                    Ok(starred) => {
                        app.state.borrow_mut().album_songs = starred.songs;
                        app.show_tracks();
                    }
                    Err(e) => app.main.set_notice(error_code(e)),
                }
            },
        );
    }

    /// Marca o desmarca en el servidor; `done` solo si lo aceptó.
    fn star(self: &Rc<Self>, param: &'static str, id: String, on: bool, done: impl FnOnce(&Rc<App>) + Send + 'static) {
        let Some(client) = self.client() else { return };
        background(
            self,
            move || client.star(param, &id, on),
            move |app, result| match result {
                Ok(()) => done(app),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn song_favourite(self: &Rc<Self>, index: usize) {
        let song = self.state.borrow().album_songs.get(index).cloned();
        let Some(song) = song else { return };
        let on = song.starred.is_empty();
        let id = song.id.clone();
        self.star("id", song.id, on, move |app| {
            {
                let mut state = app.state.borrow_mut();
                let state = &mut *state;
                let lists = state.album_songs.iter_mut().chain(state.queue.iter_mut()).chain(state.all_songs.iter_mut());
                for s in lists.filter(|s| s.id == id) {
                    s.starred = if on { "yes".into() } else { String::new() };
                }
            }
            app.show_tracks();
        });
    }

    pub fn album_favourite(self: &Rc<Self>) {
        let (id, on) = (self.state.borrow().album.id.clone(), !self.main.get_album_page().favourite);
        self.star("albumId", id, on, move |app| {
            let mut page = app.main.get_album_page();
            page.favourite = on;
            app.main.set_album_page(page);
        });
    }

    pub fn artist_favourite(self: &Rc<Self>) {
        let (id, on) = {
            let state = self.state.borrow();
            (state.artist.id.clone(), !state.artist.favourite)
        };
        self.star("artistId", id, on, move |app| {
            app.state.borrow_mut().artist.favourite = on;
            let mut page = app.main.get_artist_page();
            page.favourite = on;
            app.main.set_artist_page(page);
        });
    }

    fn rate(self: &Rc<Self>, id: String, rating: i32, done: impl FnOnce(&Rc<App>) + Send + 'static) {
        let Some(client) = self.client() else { return };
        background(
            self,
            move || client.set_rating(&id, rating.max(0) as u32),
            move |app, result| match result {
                Ok(()) => done(app),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn album_rate(self: &Rc<Self>, rating: i32) {
        let id = self.state.borrow().album.id.clone();
        self.rate(id, rating, move |app| {
            let mut page = app.main.get_album_page();
            page.rating = rating;
            app.main.set_album_page(page);
        });
    }

    pub fn play_all(&self, shuffle: bool) {
        let mut songs = self.state.borrow().album_songs.clone();
        if shuffle {
            songs.shuffle(&mut rand::rng());
        }
        self.play_songs(songs, 0);
    }

    pub fn shuffle_all(self: &Rc<Self>) {
        let Some(client) = self.client() else { return };
        background(
            self,
            move || client.random_songs(),
            |app, result| match result {
                Ok(mut songs) => {
                    songs.shuffle(&mut rand::rng());
                    app.play_songs(songs, 0);
                }
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    /// Mezcla: la canción (si la hay) seguida de parecidas.
    fn mix(self: &Rc<Self>, id: String, first: Option<Song>) {
        let Some(client) = self.client() else { return };
        background(
            self,
            move || client.similar_songs(&id),
            move |app, result| match result {
                Ok(mut songs) => {
                    if let Some(first) = first {
                        songs.retain(|s| s.id != first.id);
                        songs.insert(0, first);
                    }
                    app.play_songs(songs, 0);
                }
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn artist_mix(self: &Rc<Self>) {
        let id = self.state.borrow().artist.id.clone();
        self.mix(id, None);
    }

    /// Pone canciones a continuación o al final; sin música sonando, las reproduce.
    pub fn enqueue(&self, songs: Vec<Song>, next: bool) {
        let Some(mpv) = &self.mpv else { return };
        let active = {
            let state = self.state.borrow();
            state.spoken.is_none() && !state.queue.is_empty()
        } && mpv.get("idle-active").as_deref() != Some("yes");
        let Some(client) = self.client() else { return };
        if !active {
            return self.play_songs(songs, 0);
        }
        for (k, song) in songs.into_iter().enumerate() {
            mpv.command(&["loadfile", &self.source_of(&client, &song.id), "append"]);
            let mut state = self.state.borrow_mut();
            let at = if next { (state.index + 1 + k).min(state.queue.len()) } else { state.queue.len() };
            if at < state.queue.len() {
                mpv.command(&["playlist-move", &state.queue.len().to_string(), &at.to_string()]);
            }
            state.queue.insert(at, song);
        }
        if self.main.get_panel() == 1 {
            self.show_queue();
        }
    }

    pub fn album_queue(&self, next: bool) {
        let songs = self.state.borrow().album_songs.clone();
        self.enqueue(songs, next);
    }

    pub fn open_menu(self: &Rc<Self>, index: usize) {
        let song = self.state.borrow().album_songs.get(index).cloned();
        let Some(song) = song else { return };
        let page = self.main.get_page();
        let here = self.state.borrow().album.id.clone();
        self.main.set_menu_title((&song.title).into());
        self.main.set_menu_rating(song.user_rating as i32);
        self.main.set_menu_has_album(!song.album_id.is_empty() && !(page == "album" && here == song.album_id));
        self.main.set_menu_has_artist(!song.artist_id.is_empty());
        self.state.borrow_mut().menu_song = Some(song);
        self.main.set_menu_index(index as i32);
        self.load_playlists();
    }

    pub fn menu_pick(self: &Rc<Self>, what: &str) {
        let index = self.main.get_menu_index();
        self.main.set_menu_index(-1);
        let Some(song) = self.state.borrow().menu_song.clone() else { return };
        match what {
            "next" => self.enqueue(vec![song], true),
            "queue" => self.enqueue(vec![song], false),
            "remove" => self.remove_from_playlist(index.max(0) as usize),
            "mix" => self.mix(song.id.clone(), Some(song)),
            "album" => {
                let card = Album {
                    kind: "album".into(),
                    id: (&song.album_id).into(),
                    title: (&song.album).into(),
                    artist: (&song.artist).into(),
                    cover: (&song.cover_art).into(),
                };
                self.visit(View::Songs(card));
            }
            "artist" => self.visit(View::Artist(song.artist_id.clone(), song.artist.clone())),
            _ => {}
        }
    }

    pub fn menu_rate(self: &Rc<Self>, rating: i32) {
        let Some(id) = self.state.borrow().menu_song.as_ref().map(|s| s.id.clone()) else { return };
        let song = id.clone();
        self.main.set_menu_rating(rating);
        self.rate(id, rating, move |app| {
            let mut state = app.state.borrow_mut();
            let state = &mut *state;
            for s in state.album_songs.iter_mut().chain(state.all_songs.iter_mut()).filter(|s| s.id == song) {
                s.user_rating = rating.max(0) as u32;
            }
        });
    }

    pub fn menu_add_to(self: &Rc<Self>, playlist: usize) {
        self.main.set_menu_index(-1);
        let (song, id) = {
            let state = self.state.borrow();
            (state.menu_song.as_ref().map(|s| s.id.clone()), state.playlists.get(playlist).map(|p| p.id.clone()))
        };
        let (Some(client), Some(song), Some(id)) = (self.client(), song, id) else { return };
        background(
            self,
            move || client.add_to_playlist(&id, &song),
            |app, result| {
                if let Err(e) = result {
                    app.main.set_notice(error_code(e));
                }
            },
        );
    }

    pub fn save_queue(self: &Rc<Self>, name: String) {
        let ids: Vec<String> = self.state.borrow().queue.iter().map(|s| s.id.clone()).collect();
        let Some(client) = self.client() else { return };
        background(
            self,
            move || client.create_playlist(name.trim(), &ids),
            |app, result| match result {
                Ok(()) => app.load_playlists(),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn sort_albums(&self, order: i32) {
        self.state.borrow_mut().sort = order;
        self.show_grid();
    }

    /// Rehace la conexión con Music Tags tras cambiar de cuenta o de ajustes.
    pub fn load_tags(self: &Rc<Self>) {
        let config = self.state.borrow().config.clone();
        self.state.borrow_mut().tags = Tags::new(&config.tags_url, &config.server, String::new());
        // El llavero puede tardar: fuera del hilo de la interfaz.
        background(
            self,
            move || (config.tags_token(), config),
            |app, (token, config)| {
                app.main.set_tags_token(token.as_str().into());
                app.state.borrow_mut().tags = Tags::new(&config.tags_url, &config.server, token);
            },
        );
    }

    pub fn save_options(self: &Rc<Self>) {
        let token = self.main.get_tags_token().trim().to_string();
        let config = {
            let mut state = self.state.borrow_mut();
            state.config.tags_url = self.main.get_tags_server().trim().to_string();
            state.config.logos = self.main.get_logos();
            state.config.lrclib = self.main.get_lrclib();
            state.config.save();
            state.lyrics_for.clear();
            // Las imágenes que fallaron se vuelven a pedir.
            state.covers.clear();
            state.cover_order.clear();
            state.cover_bytes = 0;
            state.pending.clear();
            state.config.clone()
        };
        background(
            self,
            move || config.set_tags_token(&token),
            |app, saved| {
                if !saved {
                    app.main.set_notice(6);
                }
                app.load_tags();
                app.main.set_tags_saved(true);
            },
        );
    }

    /// Fuente de una carátula según su prefijo.
    pub fn cover_source(&self, id: &str) -> Source {
        let state = self.state.borrow();
        if id.starts_with("dl:") {
            Source::File
        } else if id.starts_with("abs:") {
            Source::Abs(state.abs.clone())
        } else if id.starts_with("url:") {
            Source::Web(state.tags.clone())
        } else {
            Source::Music(state.client.clone())
        }
    }

    pub fn playlist_names(&self) {
        let names: Vec<slint::SharedString> = self.state.borrow().playlists.iter().map(|p| (&p.name).into()).collect();
        let model = self.main.get_playlist_names();
        if model.row_count() != names.len() {
            self.main.set_playlist_names(ModelRc::new(VecModel::from(names)));
        }
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn biography() {
        assert_eq!(super::plain_text("Una <b>banda</b> &amp; más. <a href=\"x\">Read more</a>"), "Una banda & más.");
    }
}
