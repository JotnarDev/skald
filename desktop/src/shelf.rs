//! Marcadores y "terminado" de los audiolibros, guardados en Audiobookshelf.

use crate::{App, Mark, background, clock, error_code};
use slint::{ModelRc, VecModel};
use std::rc::Rc;

impl App {
    /// El libro abierto (los podcasts no tienen marcadores).
    fn book(&self) -> Option<String> {
        let state = self.state.borrow();
        state.detail.as_ref().filter(|d| !d.item.podcast).map(|d| d.item.id.clone())
    }

    pub fn show_book_state(&self) {
        let (finished, playing) = {
            let state = self.state.borrow();
            let Some(detail) = &state.detail else { return };
            let id = &detail.item.id;
            let finished = state.progress.get(id).is_some_and(|p| p.finished);
            (finished, state.spoken.as_ref().is_some_and(|s| s.key == *id))
        };
        self.main.set_book_finished(finished);
        self.main.set_book_playing(playing);
    }

    pub fn load_bookmarks(self: &Rc<Self>) {
        let (Some(client), Some(id)) = (self.state.borrow().abs.clone(), self.book()) else { return };
        let asked = id.clone();
        background(
            self,
            move || client.bookmarks(&asked),
            move |app, result| {
                if app.book().as_ref() != Some(&id) {
                    return;
                }
                let Ok(marks) = result else { return };
                let shown: Vec<Mark> =
                    marks.iter().map(|(at, title)| Mark { title: title.as_str().into(), time: clock(*at).into() }).collect();
                app.state.borrow_mut().marks = marks.into_iter().map(|m| m.0).collect();
                app.main.set_marks(ModelRc::new(VecModel::from(shown)));
            },
        );
    }

    /// Marca el punto que suena, con el capítulo como texto.
    pub fn add_bookmark(self: &Rc<Self>) {
        let (client, id, at, title) = {
            let state = self.state.borrow();
            let (Some(client), Some(spoken)) = (state.abs.clone(), state.spoken.as_ref()) else { return };
            let chapter = spoken.span().2.unwrap_or(&spoken.session.title).to_string();
            (client, spoken.key.clone(), spoken.position.max(0.0) as u64, chapter)
        };
        background(
            self,
            move || client.add_bookmark(&id, at, &title),
            |app, result| match result {
                Ok(()) => app.load_bookmarks(),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn delete_bookmark(self: &Rc<Self>, index: usize) {
        let at = self.state.borrow().marks.get(index).copied();
        let (Some(client), Some(id), Some(at)) = (self.state.borrow().abs.clone(), self.book(), at) else { return };
        background(
            self,
            move || client.delete_bookmark(&id, at),
            |app, result| match result {
                Ok(()) => app.load_bookmarks(),
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }

    pub fn play_bookmark(self: &Rc<Self>, index: usize) {
        let at = self.state.borrow().marks.get(index).copied();
        if let (Some(id), Some(at)) = (self.book(), at) {
            self.play_at(id, None, Some(at));
        }
    }

    pub fn toggle_finished(self: &Rc<Self>) {
        let (Some(client), Some(id)) = (self.state.borrow().abs.clone(), self.book()) else { return };
        let finished = !self.main.get_book_finished();
        // Si está sonando, su sesión volvería a escribir la posición: se cierra antes.
        if self.state.borrow().spoken.as_ref().is_some_and(|s| s.key == id) {
            self.stop_playback();
            self.each_player(|player, _| player.set_active(false));
        }
        background(
            self,
            move || client.set_finished(&id, finished).map(|_| id),
            move |app, result| match result {
                Ok(id) => {
                    let mut state = app.state.borrow_mut();
                    let progress =
                        state.progress.entry(id).or_insert(crate::abs::Progress { fraction: 0.0, finished, updated: 0 });
                    progress.finished = finished;
                    if finished {
                        progress.fraction = 1.0;
                    }
                    drop(state);
                    app.show_items();
                }
                Err(e) => app.main.set_notice(error_code(e)),
            },
        );
    }
}
