package dev.jotnar.skald.data.replay

import dev.jotnar.skald.l10n.L10n
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Replay (lienzo "17 · Rediseño", tableros RDReplay*): una escucha de música contada en este teléfono.
 * Solo se guarda aquí; no se envía a ningún sitio.
 */
@Serializable
data class Play(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String = "",
    val albumId: String? = null,
    val cover: String? = null,
    /** Cuándo empezó (ms). */
    val at: Long,
    /** Tiempo escuchado (ms). */
    val ms: Long,
)

/** Tiempo de libros y podcasts que guarda Audiobookshelf (solo lectura). */
data class SpokenTime(val itemId: String, val episodeId: String?, val title: String, val author: String, val sec: Double, val at: Long, val progress: Double, val podcast: Boolean)

class ReplayStore(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val _plays = MutableStateFlow<List<Play>>(emptyList())
    val plays: StateFlow<List<Play>> = _plays

    init {
        scope.launch(Dispatchers.IO) {
            val read = suspendRunCatching { file.readLines().mapNotNull { l -> suspendRunCatching { json.decodeFromString(Play.serializer(), l) }.getOrNull() } }.getOrDefault(emptyList())
            _plays.update { now -> read + now }
        }
    }

    fun record(p: Play) {
        _plays.update { it + p }
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.appendText(json.encodeToString(Play.serializer(), p) + "\n") } }
        }
    }

    fun clear() {
        _plays.value = emptyList()
        scope.launch(Dispatchers.IO) { mutex.withLock { file.delete() } }
    }
}

enum class ReplayPeriod(private val res: Int) { Week(R.string.period_week), Month(R.string.period_month), Year(R.string.period_year), All(R.string.period_all); val label get() = str(res) }

data class TopSong(val play: Play, val count: Int)
data class TopArtist(val name: String, val id: String?, val cover: String?, val minutes: Int)

/** Lo que enseña Replay para un periodo. Todo calculado aquí, sin red. */
data class ReplaySummary(
    val period: ReplayPeriod,
    /** "December", "This week", "2026", "All time". */
    val name: String,
    val musicMinutes: Int,
    val spokenMinutes: Int,
    /** Respecto al periodo anterior (null si no hay datos de antes o es "All time"). */
    val changePercent: Int?,
    val previousName: String?,
    val songsPlayed: Int,
    val topSongs: List<TopSong>,
    val topArtists: List<TopArtist>,
    /** Minutos por hora del día (0–23). */
    val clock: List<Int>,
    val artists: Int,
    val albums: Int,
    val books: Int,
    val episodes: Int,
    val spoken: List<SpokenTime>,
) {
    val minutes get() = musicMinutes + spokenMinutes
    val peakHour get() = clock.indices.maxByOrNull { clock[it] }?.takeIf { clock[it] > 0 }
    val isEmpty get() = musicMinutes == 0 && spokenMinutes == 0
}

object Replay {
    /** [start, end) en ms del periodo que contiene [now], y del anterior. */
    fun range(period: ReplayPeriod, now: Long, zone: ZoneId = ZoneId.systemDefault()): Pair<LongRange, LongRange?> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val (start, prevStart) = when (period) {
            ReplayPeriod.Week -> today.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).let { it to it.minusWeeks(1) }
            ReplayPeriod.Month -> today.withDayOfMonth(1).let { it to it.minusMonths(1) }
            ReplayPeriod.Year -> today.withDayOfYear(1).let { it to it.minusYears(1) }
            ReplayPeriod.All -> return (0L until Long.MAX_VALUE) to null
        }
        val end = when (period) {
            ReplayPeriod.Week -> start.plus(1, ChronoUnit.WEEKS)
            ReplayPeriod.Month -> start.plusMonths(1)
            else -> start.plusYears(1)
        }
        return (ms(start) until ms(end)) to (ms(prevStart) until ms(start))
    }

    fun name(period: ReplayPeriod, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (period) {
            ReplayPeriod.Week -> str(R.string.this_week)
            ReplayPeriod.Month -> d.month.getDisplayName(java.time.format.TextStyle.FULL, L10n.locale)
            ReplayPeriod.Year -> d.year.toString()
            ReplayPeriod.All -> str(R.string.all_time)
        }
    }

    private fun prevName(period: ReplayPeriod, now: Long, zone: ZoneId): String? {
        val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (period) {
            ReplayPeriod.Week -> str(R.string.last_week)
            ReplayPeriod.Month -> d.minusMonths(1).month.getDisplayName(java.time.format.TextStyle.FULL, L10n.locale)
            ReplayPeriod.Year -> (d.year - 1).toString()
            ReplayPeriod.All -> null
        }
    }

    fun summarize(plays: List<Play>, spokenAll: List<SpokenTime>, period: ReplayPeriod, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): ReplaySummary {
        val (range, prev) = range(period, now, zone)
        val inPeriod = plays.filter { it.at in range }
        val spoken = spokenAll.filter { it.at in range }
        val musicMs = inPeriod.sumOf { it.ms }
        val spokenSec = spoken.sumOf { it.sec }
        val prevMinutes = prev?.let { r -> ((plays.filter { it.at in r }.sumOf { it.ms } / 60_000) + (spokenAll.filter { it.at in r }.sumOf { it.sec } / 60).toLong()).toInt() }
        val minutes = (musicMs / 60_000).toInt() + (spokenSec / 60).toInt()
        val change = prevMinutes?.takeIf { it > 0 }?.let { ((minutes - it) * 100f / it).toInt() }
        val topSongs = inPeriod.groupBy { it.id }.map { (_, l) -> TopSong(l.maxBy { it.at }, l.size) }.sortedByDescending { it.count }.take(10)
        val topArtists = inPeriod.groupBy { it.artistId ?: it.artist }.map { (_, l) ->
            TopArtist(l.first().artist, l.first().artistId, l.maxBy { it.at }.cover, (l.sumOf { it.ms } / 60_000).toInt())
        }.filter { it.name.isNotBlank() }.sortedByDescending { it.minutes }.take(10)
        val clock = IntArray(24)
        inPeriod.forEach { p -> clock[Instant.ofEpochMilli(p.at).atZone(zone).hour] += (p.ms / 60_000).toInt().coerceAtLeast(1) }
        spoken.forEach { s -> clock[Instant.ofEpochMilli(s.at).atZone(zone).hour] += (s.sec / 60).toInt() }
        // Una fila por libro o podcast: el total del periodo y lo más reciente.
        val perItem = spoken.groupBy { it.itemId }.map { (_, l) ->
            val last = l.maxBy { it.at }
            last.copy(sec = l.sumOf { it.sec })
        }.sortedByDescending { it.sec }
        return ReplaySummary(
            period = period, name = name(period, now, zone),
            musicMinutes = (musicMs / 60_000).toInt(), spokenMinutes = (spokenSec / 60).toInt(),
            changePercent = change, previousName = prevName(period, now, zone),
            songsPlayed = inPeriod.size, topSongs = topSongs, topArtists = topArtists, clock = clock.toList(),
            artists = inPeriod.map { it.artistId ?: it.artist }.distinct().size,
            albums = inPeriod.mapNotNull { it.albumId ?: it.album.takeIf { a -> a.isNotBlank() } }.distinct().size,
            books = spoken.filter { !it.podcast }.map { it.itemId }.distinct().size,
            episodes = spoken.filter { it.podcast }.map { it.episodeId }.distinct().size,
            spoken = perItem,
        )
    }

    /** "1,240" con separador de miles en inglés. */
    fun number(n: Int): String = "%,d".format(L10n.locale, n)
}
