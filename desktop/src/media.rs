//! Teclas multimedia y panel del sistema (MPRIS en Linux). En Windows está pendiente.

use std::path::Path;

// Fuera de Linux todavía no hay quien los emita.
#[cfg_attr(not(target_os = "linux"), allow(dead_code))]
pub enum Event {
    Toggle,
    Play,
    Pause,
    Next,
    Previous,
    SeekTo(f64),
    Raise,
}

#[cfg(target_os = "linux")]
mod imp {
    use super::{Event, Path};
    use souvlaki::{MediaControlEvent as E, MediaControls, MediaMetadata, MediaPlayback, MediaPosition, PlatformConfig};
    use std::sync::mpsc::{Receiver, channel};
    use std::time::Duration;

    pub struct Media {
        controls: MediaControls,
        events: Receiver<Event>,
        last: Option<(bool, u64)>,
    }

    impl Media {
        pub fn new() -> Option<Self> {
            let config = PlatformConfig { display_name: "Skald", dbus_name: "skald", hwnd: None };
            let mut controls = MediaControls::new(config).ok()?;
            let (sender, events) = channel();
            controls
                .attach(move |event| {
                    let event = match event {
                        E::Toggle => Event::Toggle,
                        E::Play => Event::Play,
                        E::Pause | E::Stop => Event::Pause,
                        E::Next => Event::Next,
                        E::Previous => Event::Previous,
                        E::SetPosition(MediaPosition(p)) => Event::SeekTo(p.as_secs_f64()),
                        E::Raise => Event::Raise,
                        _ => return,
                    };
                    let _ = sender.send(event);
                })
                .ok()?;
            Some(Media { controls, events, last: None })
        }

        pub fn events(&self) -> Vec<Event> {
            self.events.try_iter().collect()
        }

        pub fn song(&mut self, title: &str, artist: &str, album: &str, seconds: f64, cover: Option<&Path>) {
            let cover = cover.map(|p| format!("file://{}", p.display()));
            let _ = self.controls.set_metadata(MediaMetadata {
                title: Some(title),
                artist: Some(artist),
                album: Some(album),
                duration: Some(Duration::from_secs_f64(seconds.max(0.0))),
                cover_url: cover.as_deref(),
            });
            self.last = None;
        }

        pub fn playback(&mut self, playing: bool, seconds: f64) {
            // Una vez por segundo basta.
            let now = (playing, seconds.max(0.0) as u64);
            if self.last == Some(now) {
                return;
            }
            self.last = Some(now);
            let progress = Some(MediaPosition(Duration::from_secs_f64(seconds.max(0.0))));
            let state = if playing { MediaPlayback::Playing { progress } } else { MediaPlayback::Paused { progress } };
            let _ = self.controls.set_playback(state);
        }

        pub fn stopped(&mut self) {
            if self.last.take().is_some() {
                let _ = self.controls.set_playback(MediaPlayback::Stopped);
            }
        }
    }
}

#[cfg(not(target_os = "linux"))]
mod imp {
    use super::{Event, Path};

    pub struct Media;

    impl Media {
        pub fn new() -> Option<Self> {
            None
        }
        pub fn events(&self) -> Vec<Event> {
            Vec::new()
        }
        pub fn song(&mut self, _: &str, _: &str, _: &str, _: f64, _: Option<&Path>) {}
        pub fn playback(&mut self, _: bool, _: f64) {}
        pub fn stopped(&mut self) {}
    }
}

pub use imp::Media;
