//! Replay: lo escuchado en este equipo, una línea por canción, y sus resúmenes.

use chrono::{Datelike, Days, Months, NaiveDate, TimeZone, Timelike};
use serde::{Deserialize, Serialize};
use std::cmp::Reverse;
use std::collections::{HashMap, HashSet};
use std::io::Write;
use std::path::Path;

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Play {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub artist_id: String,
    pub album: String,
    pub album_id: String,
    pub cover: String,
    pub duration: u32,
    /// Segundos desde 1970 al empezar.
    pub at: i64,
    pub ms: u64,
}

/// Una sesión de escucha de Audiobookshelf.
#[derive(Debug, Clone)]
pub struct Spoken {
    pub item: String,
    pub episode: String,
    pub title: String,
    pub author: String,
    pub seconds: f64,
    pub at: i64,
    pub podcast: bool,
}

/// Como en el móvil: media canción o 30 segundos.
pub fn counts(listened: f64, duration: u32) -> bool {
    let need = if duration > 0 { (f64::from(duration) / 2.0).min(30.0) } else { 30.0 };
    listened >= need
}

pub fn load(path: Option<&Path>) -> Vec<Play> {
    let Some(text) = path.and_then(|p| std::fs::read_to_string(p).ok()) else { return Vec::new() };
    text.lines().filter_map(|l| serde_json::from_str(l).ok()).collect()
}

pub fn append(path: &Path, play: &Play) {
    let Ok(mut line) = serde_json::to_string(play) else { return };
    line.push('\n');
    if path.parent().is_some_and(|d| std::fs::create_dir_all(d).is_ok())
        && let Ok(mut file) = std::fs::OpenOptions::new().create(true).append(true).open(path)
    {
        let _ = file.write_all(line.as_bytes());
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum Period {
    Week,
    Month,
    Year,
    All,
}

pub type Range = std::ops::Range<i64>;

/// El periodo en curso y el anterior. Las semanas empiezan el lunes.
pub fn range<Z: TimeZone>(period: Period, now: &chrono::DateTime<Z>) -> (Range, Option<Range>) {
    let today = now.date_naive();
    let midnight = |day: NaiveDate| {
        let time = day.and_hms_opt(0, 0, 0).unwrap_or_default();
        // Si el cambio de hora se salta la medianoche, vale la de UTC.
        now.timezone().from_local_datetime(&time).earliest().map_or(time.and_utc().timestamp(), |t| t.timestamp())
    };
    let bounds = match period {
        Period::Week => {
            let start = today - Days::new(u64::from(today.weekday().num_days_from_monday()));
            Some((start - Days::new(7), start, start + Days::new(7)))
        }
        Period::Month => today.with_day(1).map(|start| (start - Months::new(1), start, start + Months::new(1))),
        Period::Year => today.with_ordinal(1).map(|start| (start - Months::new(12), start, start + Months::new(12))),
        Period::All => None,
    };
    match bounds {
        Some((before, start, end)) => (midnight(start)..midnight(end), Some(midnight(before)..midnight(start))),
        None => (i64::MIN..i64::MAX, None),
    }
}

pub struct TopArtist {
    pub name: String,
    pub id: String,
    pub cover: String,
    pub minutes: u64,
}

#[derive(Default)]
pub struct Summary {
    pub music_minutes: u64,
    pub spoken_minutes: u64,
    /// Frente al periodo anterior, en tanto por ciento.
    pub change: Option<i64>,
    pub songs: usize,
    pub artists: usize,
    pub albums: usize,
    pub books: usize,
    pub episodes: usize,
    pub top_songs: Vec<(Play, usize)>,
    pub top_artists: Vec<TopArtist>,
    /// Minutos por hora del día.
    pub clock: [u64; 24],
    /// Una fila por libro o podcast, con el total del periodo.
    pub spoken: Vec<Spoken>,
}

pub fn summarize<Z: TimeZone>(plays: &[Play], spoken: &[Spoken], period: Period, now: &chrono::DateTime<Z>) -> Summary {
    let (current, previous) = range(period, now);
    let minutes = |range: &Range| {
        let music: u64 = plays.iter().filter(|p| range.contains(&p.at)).map(|p| p.ms).sum();
        let talk: f64 = spoken.iter().filter(|s| range.contains(&s.at)).map(|s| s.seconds).sum();
        (music / 60_000, (talk / 60.0) as u64)
    };
    let inside: Vec<&Play> = plays.iter().filter(|p| current.contains(&p.at)).collect();
    let talk: Vec<&Spoken> = spoken.iter().filter(|s| current.contains(&s.at)).collect();
    let (music_minutes, spoken_minutes) = minutes(&current);
    let change = previous
        .map(|r| minutes(&r))
        .map(|(m, s)| m + s)
        .filter(|p| *p > 0)
        .map(|before| ((music_minutes + spoken_minutes) as i64 - before as i64) * 100 / before as i64);

    let key = |p: &Play| if p.artist_id.is_empty() { p.artist.clone() } else { p.artist_id.clone() };
    let mut songs: HashMap<&str, Vec<&Play>> = HashMap::new();
    let mut artists: HashMap<String, Vec<&Play>> = HashMap::new();
    let mut clock = [0u64; 24];
    let hour = |at: i64| now.timezone().timestamp_opt(at, 0).earliest().map_or(0, |t| t.hour() as usize);
    for p in &inside {
        songs.entry(&p.id).or_default().push(p);
        artists.entry(key(p)).or_default().push(p);
        clock[hour(p.at)] += (p.ms / 60_000).max(1);
    }
    for s in &talk {
        clock[hour(s.at)] += (s.seconds / 60.0) as u64;
    }

    let mut top_songs: Vec<(Play, usize)> =
        songs.values().filter_map(|l| l.iter().max_by_key(|p| p.at).map(|p| ((*p).clone(), l.len()))).collect();
    top_songs.sort_by_key(|(p, count)| (Reverse(*count), Reverse(p.at)));
    top_songs.truncate(10);
    let mut top_artists: Vec<TopArtist> = artists
        .values()
        .filter_map(|l| {
            let last = l.iter().max_by_key(|p| p.at)?;
            let minutes = l.iter().map(|p| p.ms).sum::<u64>() / 60_000;
            Some(TopArtist { name: last.artist.clone(), id: last.artist_id.clone(), cover: last.cover.clone(), minutes })
        })
        .filter(|a| !a.name.is_empty())
        .collect();
    top_artists.sort_by(|a, b| b.minutes.cmp(&a.minutes).then_with(|| a.name.cmp(&b.name)));
    top_artists.truncate(8);

    let mut items: HashMap<&str, Spoken> = HashMap::new();
    for s in &talk {
        let item = items.entry(&s.item).or_insert_with(|| Spoken { seconds: 0.0, ..(*s).clone() });
        item.seconds += s.seconds;
    }
    let mut per_item: Vec<Spoken> = items.into_values().collect();
    per_item.sort_by(|a, b| b.seconds.total_cmp(&a.seconds));

    let distinct = |values: Vec<&str>| values.into_iter().filter(|v| !v.is_empty()).collect::<HashSet<_>>().len();
    Summary {
        music_minutes,
        spoken_minutes,
        change,
        songs: inside.len(),
        artists: artists.len(),
        albums: distinct(
            inside.iter().map(|p| if p.album_id.is_empty() { p.album.as_str() } else { &p.album_id }).collect(),
        ),
        books: distinct(talk.iter().filter(|s| !s.podcast).map(|s| s.item.as_str()).collect()),
        episodes: distinct(talk.iter().filter(|s| s.podcast).map(|s| s.episode.as_str()).collect()),
        top_songs,
        top_artists,
        clock,
        spoken: per_item,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use chrono::Utc;

    #[test]
    fn periods_and_tops() {
        // Miércoles 10 de junio de 2026.
        let now = Utc.with_ymd_and_hms(2026, 6, 10, 12, 0, 0).unwrap();
        let play = |id: &str, day: u32, hour: u32| Play {
            id: id.into(),
            artist: "A".into(),
            album_id: "x".into(),
            at: Utc.with_ymd_and_hms(2026, 6, day, hour, 0, 0).unwrap().timestamp(),
            ms: 120_000,
            ..Play::default()
        };
        let plays = [play("1", 2, 9), play("2", 8, 9), play("2", 9, 9), play("3", 10, 22)];
        let week = summarize(&plays, &[], Period::Week, &now);
        assert_eq!((week.songs, week.music_minutes, week.change), (3, 6, Some(200)));
        assert_eq!((week.top_songs[0].0.id.as_str(), week.top_songs[0].1), ("2", 2));
        assert_eq!((week.artists, week.albums, week.clock[9], week.clock[22]), (1, 1, 4, 2));
        assert_eq!(summarize(&plays, &[], Period::Month, &now).songs, 4);
        assert_eq!(summarize(&plays, &[], Period::All, &now).change, None);
    }

    #[test]
    fn what_counts() {
        assert!(counts(30.0, 200) && !counts(29.0, 200));
        assert!(counts(10.0, 20) && !counts(5.0, 0));
    }
}
