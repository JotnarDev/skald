//! Recomendaciones de Inicio. Todo se calcula aquí, con las escuchas, favoritas y valoraciones que ya
//! tiene el servidor: se empuja lo poco escuchado hacia los gustos de quien escucha.

use crate::smart::{DAY, noise, timestamp};
use crate::subsonic::Song;
use std::cmp::Reverse;
use std::collections::{HashMap, HashSet};

pub struct Mix {
    pub id: String,
    pub title: String,
    pub subtitle: String,
    pub songs: Vec<Song>,
}

#[derive(Clone)]
pub struct Pick {
    pub id: String,
    pub name: String,
    pub artist: String,
    pub cover: String,
}

/// Cuánto gusta cada artista y cada género, de 0 a 1.
pub struct Taste {
    artists: HashMap<String, f32>,
    genres: HashMap<String, f32>,
    /// Hasta cuántas escuchas se considera "poco escuchada".
    low: u32,
}

fn normalize(map: &mut HashMap<String, f32>) {
    let max = map.values().copied().fold(0f32, f32::max);
    if max > 0.0 {
        map.values_mut().for_each(|v| *v /= max);
    }
}

impl Taste {
    pub fn of(songs: &[Song]) -> Self {
        let (mut artists, mut genres) = (HashMap::new(), HashMap::new());
        for s in songs {
            let mut weight = s.play_count as f32;
            if !s.starred.is_empty() {
                weight += 3.0;
            }
            if s.user_rating >= 4 {
                weight += 2.0;
            }
            if weight > 0.0 {
                *artists.entry(s.artist.clone()).or_insert(0.0) += weight;
                if !s.genre.is_empty() {
                    *genres.entry(s.genre.clone()).or_insert(0.0) += weight;
                }
            }
        }
        normalize(&mut artists);
        normalize(&mut genres);
        let mut plays: Vec<u32> = songs.iter().map(|s| s.play_count).collect();
        plays.sort_unstable();
        // La quinta parte menos escuchada, y como poco las de dos escuchas o menos.
        let low = plays.get(plays.len() / 5).copied().unwrap_or(0).max(2);
        Taste { artists, genres, low }
    }

    fn artist(&self, name: &str) -> f32 {
        self.artists.get(name).copied().unwrap_or(0.0)
    }

    fn genre(&self, name: &str) -> f32 {
        self.genres.get(name).copied().unwrap_or(0.0)
    }

    /// Poco escuchada y sin una mala valoración.
    fn fresh(&self, song: &Song) -> bool {
        song.play_count <= self.low && !matches!(song.user_rating, 1 | 2)
    }

    fn affinity(&self, artist: &str, genre: &str, seed: u64, id: &str) -> f32 {
        let random = (noise(seed, id) % 1000) as f32 / 1000.0;
        self.genre(genre) + 0.5 * self.artist(artist) + 0.8 * random
    }
}

/// Ordenadas por puntuación, con como mucho `cap` por artista; si faltan, se completa con el resto.
fn spread(ranked: Vec<&Song>, cap: usize, limit: usize) -> Vec<&Song> {
    let mut count: HashMap<&str, usize> = HashMap::new();
    let (mut chosen, mut rest) = (Vec::new(), Vec::new());
    for song in ranked {
        let n = count.entry(song.artist.as_str()).or_insert(0);
        if *n < cap && chosen.len() < limit {
            *n += 1;
            chosen.push(song);
        } else {
            rest.push(song);
        }
    }
    let missing = limit.saturating_sub(chosen.len());
    chosen.extend(rest.into_iter().take(missing));
    chosen
}

fn ranked<'a>(taste: &Taste, songs: impl Iterator<Item = &'a Song>, seed: u64) -> Vec<&'a Song> {
    let mut scored: Vec<(f32, &Song)> = songs.map(|s| (taste.affinity(&s.artist, &s.genre, seed, &s.id), s)).collect();
    scored.sort_by(|a, b| b.0.total_cmp(&a.0));
    scored.into_iter().map(|s| s.1).collect()
}

fn owned(songs: Vec<&Song>) -> Vec<Song> {
    songs.into_iter().cloned().collect()
}

fn artists_line(songs: &[Song]) -> String {
    let mut names: Vec<&str> = Vec::new();
    for s in songs {
        if !names.contains(&s.artist.as_str()) {
            names.push(&s.artist);
        }
        if names.len() == 3 {
            break;
        }
    }
    names.join(", ")
}

pub fn mixes(songs: &[Song], now: i64, seed: u64, spanish: bool) -> Vec<Mix> {
    let say = |en: &str, es: &str| if spanish { es.to_string() } else { en.to_string() };
    let taste = Taste::of(songs);
    let mut out = Vec::new();
    let add = |out: &mut Vec<Mix>, id: &str, title: String, subtitle: String, songs: Vec<Song>, min: usize| {
        if songs.len() >= min {
            out.push(Mix { id: id.into(), title, subtitle, songs });
        }
    };

    let discover = owned(spread(ranked(&taste, songs.iter().filter(|s| taste.fresh(s)), seed), 3, 30));
    add(
        &mut out,
        "discover",
        say("Discover", "Descubrimiento"),
        say("Barely played songs", "Casi sin escuchar"),
        discover,
        1,
    );

    // Un mix por cada uno de los géneros que más se escuchan: conocidas con otras por descubrir.
    let mut genres: Vec<(&String, f32)> = taste.genres.iter().map(|(g, w)| (g, *w)).collect();
    genres.sort_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(b.0)));
    let mut number = 0;
    for (genre, _) in genres {
        let of_genre = || songs.iter().filter(|s| s.genre == *genre && !matches!(s.user_rating, 1 | 2));
        if of_genre().count() < 8 {
            continue;
        }
        let known = spread(ranked(&taste, of_genre().filter(|s| !taste.fresh(s)), seed), 6, 18);
        let new = spread(ranked(&taste, of_genre().filter(|s| taste.fresh(s)), seed ^ 1), 4, 30 - known.len());
        let mut all: Vec<&Song> = known.into_iter().chain(new).collect();
        all.sort_by_cached_key(|s| noise(seed ^ 2, &s.id));
        number += 1;
        let list = owned(all);
        let subtitle = format!("{genre} · {}", artists_line(&list));
        let title = format!("{} {number}", say("Daily mix", "Mix diario"));
        add(&mut out, &format!("daily:{genre}"), title, subtitle, list, 8);
        if number == 3 {
            break;
        }
    }

    let age = |s: &Song| timestamp(&s.played).map(|t| now - t);
    let shuffled = |filter: &dyn Fn(&Song) -> bool, limit: usize| -> Vec<Song> {
        let mut found: Vec<&Song> = songs.iter().filter(|s| filter(s)).collect();
        found.sort_by_cached_key(|s| noise(seed ^ 3, &s.id));
        owned(found.into_iter().take(limit).collect())
    };
    let unheard = shuffled(&|s| s.play_count == 0 && !matches!(s.user_rating, 1 | 2), 50);
    add(
        &mut out,
        "unheard",
        say("Never played", "Sin estrenar"),
        say("Waiting for a first listen", "Esperan su primera escucha"),
        unheard,
        5,
    );
    let forgotten = shuffled(&|s| (!s.starred.is_empty() || s.user_rating >= 4) && age(s).is_none_or(|a| a > 60 * DAY), 50);
    add(
        &mut out,
        "forgotten",
        say("Forgotten favourites", "Favoritas olvidadas"),
        say("You loved them once", "Te encantaban"),
        forgotten,
        3,
    );
    let mut repeat: Vec<&Song> =
        songs.iter().filter(|s| s.play_count >= 3 && age(s).is_some_and(|a| a <= 30 * DAY)).collect();
    repeat.sort_by_key(|s| Reverse(s.play_count));
    repeat.truncate(50);
    add(
        &mut out,
        "repeat",
        say("On repeat", "En bucle"),
        say("What you keep playing", "Lo que no paras de poner"),
        owned(repeat),
        5,
    );
    out
}

struct Record<'a> {
    first: &'a Song,
    plays: u32,
    songs: u32,
}

fn albums<'a>(songs: impl Iterator<Item = &'a Song>) -> Vec<Record<'a>> {
    let mut found: HashMap<&str, Record> = HashMap::new();
    for s in songs.filter(|s| !s.album_id.is_empty()) {
        let record = found.entry(&s.album_id).or_insert(Record { first: s, plays: 0, songs: 0 });
        record.plays += s.play_count;
        record.songs += 1;
    }
    found.into_values().collect()
}

impl Record<'_> {
    fn average(&self) -> f32 {
        self.plays as f32 / self.songs as f32
    }
}

/// Álbumes poco escuchados que encajan con los gustos; como mucho dos por artista.
fn best(taste: &Taste, mut records: Vec<Record>, every: &[Record], seed: u64, limit: usize) -> Vec<Pick> {
    // "Poco" es relativo: la parte menos escuchada de la biblioteca, por álbumes.
    let mut averages: Vec<f32> = every.iter().map(Record::average).collect();
    averages.sort_by(f32::total_cmp);
    let low = averages.get(averages.len() * 2 / 5).copied().unwrap_or(0.0).max(taste.low as f32);
    records.retain(|r| r.average() <= low);
    let score = |r: &Record| {
        let s = r.first;
        taste.affinity(&s.artist, &s.genre, seed, &s.album_id) - 0.2 * r.average()
    };
    let mut scored: Vec<(f32, Record)> = records.into_iter().map(|r| (score(&r), r)).collect();
    scored.sort_by(|a, b| b.0.total_cmp(&a.0).then_with(|| a.1.first.album_id.cmp(&b.1.first.album_id)));
    let mut count: HashMap<&str, usize> = HashMap::new();
    scored
        .iter()
        .filter(|(_, r)| {
            let n = count.entry(r.first.artist.as_str()).or_insert(0);
            *n += 1;
            *n <= 2
        })
        .take(limit)
        .map(|(_, r)| Pick {
            id: r.first.album_id.clone(),
            name: r.first.album.clone(),
            artist: r.first.artist.clone(),
            cover: r.first.cover_art.clone(),
        })
        .collect()
}

pub fn albums_to_discover(songs: &[Song], seed: u64) -> Vec<Pick> {
    let every = albums(songs.iter());
    best(&Taste::of(songs), albums(songs.iter()), &every, seed, 24)
}

/// "Porque escuchas X": álbumes poco escuchados de otros artistas de sus géneros. Cambia de artista
/// cada día entre los tres que más se escuchan.
pub fn because(songs: &[Song], seed: u64) -> Option<(String, Vec<Pick>)> {
    let taste = Taste::of(songs);
    let mut top: Vec<(&String, f32)> = taste.artists.iter().map(|(a, w)| (a, *w)).collect();
    top.sort_by(|a, b| b.1.total_cmp(&a.1).then_with(|| a.0.cmp(b.0)));
    top.truncate(3);
    let every = albums(songs.iter());
    // Si el de hoy no tiene a nadie parecido, se prueba con los otros dos.
    (0..top.len()).find_map(|turn| {
        let artist = top[(seed as usize + turn) % top.len()].0;
        let genres: HashSet<&str> =
            songs.iter().filter(|s| s.artist == *artist && !s.genre.is_empty()).map(|s| s.genre.as_str()).collect();
        let similar = songs.iter().filter(|s| s.artist != *artist && genres.contains(s.genre.as_str()));
        let picks = best(&taste, albums(similar), &every, seed, 12);
        (!picks.is_empty()).then(|| (artist.clone(), picks))
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn library() -> Vec<Song> {
        let mut songs = Vec::new();
        for (artist, genre, plays) in [("A", "Folk", 20), ("B", "Folk", 0), ("C", "Metal", 0), ("D", "Folk", 15)] {
            for i in 0..10 {
                songs.push(Song {
                    id: format!("{artist}{i}"),
                    album_id: format!("{artist}-album"),
                    artist: artist.into(),
                    genre: genre.into(),
                    play_count: plays,
                    ..Song::default()
                });
            }
        }
        songs
    }

    #[test]
    fn recommends_the_little_played() {
        let songs = library();
        let mixes = mixes(&songs, 0, 7, true);
        let discover = mixes.iter().find(|m| m.id == "discover").unwrap();
        assert!(discover.songs.iter().all(|s| s.play_count == 0));
        // Lo afín a los gustos va primero.
        assert_eq!(discover.songs[0].artist, "B");
        assert!(mixes.iter().any(|m| m.id == "daily:Folk" && m.title == "Mix diario 1"));
        let picks = albums_to_discover(&songs, 7);
        assert_eq!(picks[0].artist, "B");
        assert!(picks.iter().all(|p| p.artist != "A" && p.artist != "D"));
        let (artist, similar) = because(&songs, 0).unwrap();
        assert!(artist == "A" && similar.iter().all(|p| p.artist == "B"));
    }

    #[test]
    fn an_empty_library_recommends_nothing() {
        assert!(mixes(&[], 0, 1, false).is_empty());
        assert!(albums_to_discover(&[], 1).is_empty());
        assert!(because(&[], 1).is_none());
    }
}
