//! Listas inteligentes: las mismas reglas que en el móvil, guardadas en este equipo.

use crate::subsonic::Song;
use serde::{Deserialize, Serialize};
use std::cmp::Reverse;
use std::path::Path;

pub const DAY: i64 = 86_400;

#[derive(Debug, Clone, Copy, PartialEq, Serialize, Deserialize)]
pub enum Kind {
    Favourite,
    NotFavourite,
    RatingAtLeast,
    Unrated,
    FromYear,
    ToYear,
    Genre,
    Artist,
    PlaysAtLeast,
    PlaysAtMost,
    PlayedWithin,
    NotPlayedFor,
    AddedWithin,
}

pub const KINDS: [Kind; 13] = [
    Kind::Favourite,
    Kind::NotFavourite,
    Kind::RatingAtLeast,
    Kind::Unrated,
    Kind::FromYear,
    Kind::ToYear,
    Kind::Genre,
    Kind::Artist,
    Kind::PlaysAtLeast,
    Kind::PlaysAtMost,
    Kind::PlayedWithin,
    Kind::NotPlayedFor,
    Kind::AddedWithin,
];

impl Kind {
    pub fn label(self, spanish: bool) -> &'static str {
        let (en, es) = match self {
            Kind::Favourite => ("Is a favourite", "Es favorita"),
            Kind::NotFavourite => ("Is not a favourite", "No es favorita"),
            Kind::RatingAtLeast => ("Stars, at least", "Estrellas, mínimo"),
            Kind::Unrated => ("Not rated", "Sin valorar"),
            Kind::FromYear => ("From the year", "Desde el año"),
            Kind::ToYear => ("Up to the year", "Hasta el año"),
            Kind::Genre => ("Genre", "Género"),
            Kind::Artist => ("Artist contains", "El artista contiene"),
            Kind::PlaysAtLeast => ("Plays, at least", "Reproducciones, mínimo"),
            Kind::PlaysAtMost => ("Plays, at most", "Reproducciones, máximo"),
            Kind::PlayedWithin => ("Played in the last (days)", "Escuchada en los últimos (días)"),
            Kind::NotPlayedFor => ("Not played for (days)", "Sin escuchar desde hace (días)"),
            Kind::AddedWithin => ("Added in the last (days)", "Añadida en los últimos (días)"),
        };
        if spanish { es } else { en }
    }

    pub fn has_value(self) -> bool {
        !matches!(self, Kind::Favourite | Kind::NotFavourite | Kind::Unrated)
    }

    pub fn default_value(self) -> &'static str {
        match self {
            Kind::RatingAtLeast => "4",
            Kind::FromYear => "2000",
            Kind::ToYear => "1999",
            Kind::PlaysAtLeast => "5",
            Kind::PlaysAtMost => "0",
            Kind::PlayedWithin | Kind::AddedWithin => "30",
            Kind::NotPlayedFor => "90",
            _ => "",
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct Rule {
    pub kind: Kind,
    #[serde(default)]
    pub value: String,
}

impl Rule {
    pub fn new(kind: Kind) -> Self {
        Rule { kind, value: kind.default_value().into() }
    }

    /// Un valor vacío o que no se entiende no filtra nada.
    fn matches(&self, song: &Song, now: i64) -> bool {
        let value = self.value.trim();
        let number = value.parse::<i64>().ok();
        let with = |test: &dyn Fn(i64) -> bool| number.is_none_or(test);
        let since = |date: &str| timestamp(date).map(|t| now - t);
        match self.kind {
            Kind::Favourite => !song.starred.is_empty(),
            Kind::NotFavourite => song.starred.is_empty(),
            Kind::RatingAtLeast => with(&|n| i64::from(song.user_rating) >= n),
            Kind::Unrated => song.user_rating == 0,
            Kind::FromYear => with(&|n| song.year > 0 && i64::from(song.year) >= n),
            Kind::ToYear => with(&|n| song.year > 0 && i64::from(song.year) <= n),
            // Varios géneros separados por comas: vale cualquiera.
            Kind::Genre => {
                let mut names = value.split(',').map(str::trim).filter(|g| !g.is_empty()).peekable();
                names.peek().is_none() || names.any(|g| g.to_lowercase() == song.genre.to_lowercase())
            }
            Kind::Artist => song.artist.to_lowercase().contains(&value.to_lowercase()),
            Kind::PlaysAtLeast => with(&|n| i64::from(song.play_count) >= n),
            Kind::PlaysAtMost => with(&|n| i64::from(song.play_count) <= n),
            Kind::PlayedWithin => with(&|n| since(&song.played).is_some_and(|s| s <= n.saturating_mul(DAY))),
            // Nunca escuchada también cuenta como "hace mucho".
            Kind::NotPlayedFor => with(&|n| since(&song.played).is_none_or(|s| s > n.saturating_mul(DAY))),
            Kind::AddedWithin => with(&|n| since(&song.created).is_some_and(|s| s <= n.saturating_mul(DAY))),
        }
    }
}

pub fn timestamp(date: &str) -> Option<i64> {
    chrono::DateTime::parse_from_rfc3339(date).ok().map(|d| d.timestamp())
}

/// Número estable a partir de una semilla y un texto: el mismo "azar" todo el día.
pub fn noise(seed: u64, text: &str) -> u64 {
    let mut hash = 0xcbf2_9ce4_8422_2325u64 ^ seed.wrapping_mul(0x9e37_79b9_7f4a_7c15);
    for byte in text.bytes() {
        hash = (hash ^ u64::from(byte)).wrapping_mul(0x0100_0000_01b3);
    }
    hash ^= hash >> 33;
    hash = hash.wrapping_mul(0xff51_afd7_ed55_8ccd);
    hash ^ (hash >> 33)
}

#[derive(Debug, Clone, Copy, PartialEq, Default, Serialize, Deserialize)]
pub enum Sort {
    #[default]
    Random,
    MostPlayed,
    LeastPlayed,
    RecentlyAdded,
    RecentlyPlayed,
    TopRated,
    Year,
    Title,
}

pub const SORTS: [Sort; 8] = [
    Sort::Random,
    Sort::MostPlayed,
    Sort::LeastPlayed,
    Sort::RecentlyAdded,
    Sort::RecentlyPlayed,
    Sort::TopRated,
    Sort::Year,
    Sort::Title,
];

/// 0 = sin límite.
pub const LIMITS: [u32; 6] = [25, 50, 100, 200, 500, 0];

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct SmartList {
    pub id: String,
    pub name: String,
    pub rules: Vec<Rule>,
    pub sort: Sort,
    pub limit: u32,
}

impl SmartList {
    pub fn new(name: &str, rules: Vec<Rule>, sort: Sort, limit: u32) -> Self {
        SmartList { id: format!("{:016x}", rand::random::<u64>()), name: name.into(), rules, sort, limit }
    }

    pub fn evaluate(&self, songs: &[Song], now: i64, seed: u64) -> Vec<Song> {
        let mut hits: Vec<&Song> = songs.iter().filter(|s| self.rules.iter().all(|r| r.matches(s, now))).collect();
        match self.sort {
            Sort::Random => hits.sort_by_cached_key(|s| noise(seed, &s.id)),
            Sort::MostPlayed => hits.sort_by_key(|s| Reverse(s.play_count)),
            Sort::LeastPlayed => hits.sort_by_key(|s| s.play_count),
            Sort::RecentlyAdded => hits.sort_by_cached_key(|s| Reverse(timestamp(&s.created))),
            Sort::RecentlyPlayed => hits.sort_by_cached_key(|s| Reverse(timestamp(&s.played))),
            Sort::TopRated => hits.sort_by_key(|s| Reverse((s.user_rating, s.play_count))),
            Sort::Year => hits.sort_by(|a, b| {
                let key = |s: &Song| (if s.year == 0 { u32::MAX } else { s.year }, s.disc_number, s.track);
                (key(a).0, &a.album, key(a)).cmp(&(key(b).0, &b.album, key(b)))
            }),
            Sort::Title => hits.sort_by_cached_key(|s| s.title.to_lowercase()),
        }
        let limit = if self.limit == 0 { usize::MAX } else { self.limit as usize };
        hits.into_iter().take(limit).cloned().collect()
    }
}

fn starters(spanish: bool) -> Vec<SmartList> {
    let say = |en, es| if spanish { es } else { en };
    let rule = |kind, value: &str| Rule { kind, value: value.into() };
    vec![
        SmartList::new(
            say("Forgotten favourites", "Favoritas olvidadas"),
            vec![rule(Kind::Favourite, ""), rule(Kind::NotPlayedFor, "90")],
            Sort::Random,
            50,
        ),
        SmartList::new(say("Never played", "Nunca escuchadas"), vec![rule(Kind::PlaysAtMost, "0")], Sort::Random, 50),
        SmartList::new(say("Top rated", "Mejor valoradas"), vec![rule(Kind::RatingAtLeast, "4")], Sort::TopRated, 100),
        SmartList::new(
            say("Recently added", "Añadidas hace poco"),
            vec![rule(Kind::AddedWithin, "30")],
            Sort::RecentlyAdded,
            0,
        ),
        SmartList::new(
            say("On repeat", "En bucle"),
            vec![rule(Kind::PlayedWithin, "30"), rule(Kind::PlaysAtLeast, "3")],
            Sort::MostPlayed,
            50,
        ),
    ]
}

/// Sin archivo se empieza con las listas de ejemplo.
pub fn load(path: Option<&Path>, spanish: bool) -> Vec<SmartList> {
    path.and_then(|p| std::fs::read(p).ok())
        .and_then(|b| serde_json::from_slice(&b).ok())
        .unwrap_or_else(|| starters(spanish))
}

pub fn save(path: &Path, lists: &[SmartList]) {
    let Some(dir) = path.parent() else { return };
    if std::fs::create_dir_all(dir).is_err() {
        return;
    }
    // Primero a un lado: un corte a medias no deja el archivo roto.
    let partial = path.with_extension("part");
    if let Ok(json) = serde_json::to_vec_pretty(lists)
        && std::fs::write(&partial, json).is_ok()
    {
        let _ = std::fs::rename(partial, path);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn song(id: &str, plays: u32, played: &str) -> Song {
        Song { id: id.into(), title: id.into(), play_count: plays, played: played.into(), ..Song::default() }
    }

    #[test]
    fn rules_and_order() {
        let now = timestamp("2026-06-01T00:00:00Z").unwrap();
        let mut fav = song("a", 9, "2026-05-31T00:00:00Z");
        fav.starred = "2026-01-01T00:00:00Z".into();
        fav.genre = "Folk".into();
        let songs = [fav, song("b", 0, ""), song("c", 2, "2025-01-01T00:00:00.123456789Z")];
        let ids = |rules: Vec<Rule>, sort| -> Vec<String> {
            SmartList::new("x", rules, sort, 0).evaluate(&songs, now, 1).into_iter().map(|s| s.id).collect()
        };
        assert_eq!(ids(vec![Rule::new(Kind::Favourite)], Sort::Title), ["a"]);
        assert_eq!(ids(vec![Rule::new(Kind::NotPlayedFor)], Sort::LeastPlayed), ["b", "c"]);
        assert_eq!(ids(vec![Rule { kind: Kind::Genre, value: "rock, folk".into() }], Sort::Title), ["a"]);
        // Un número a medio escribir no vacía la lista.
        assert_eq!(ids(vec![Rule { kind: Kind::PlaysAtLeast, value: "".into() }], Sort::MostPlayed), ["a", "c", "b"]);
        assert_eq!(SmartList::new("x", vec![], Sort::Title, 2).evaluate(&songs, now, 1).len(), 2);
    }
}
