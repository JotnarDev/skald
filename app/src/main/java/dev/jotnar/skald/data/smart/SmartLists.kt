package dev.jotnar.skald.data.smart

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import dev.jotnar.skald.data.music.SongMeta
import dev.jotnar.skald.data.music.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.random.Random

/**
 * Lista inteligente: se rellena sola con las canciones del servidor que cumplen todas las reglas.
 * Vive solo en este teléfono (no crea listas en Navidrome).
 */
@Serializable
data class SmartList(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val rules: List<SmartRule> = emptyList(),
    val sort: SmartSort = SmartSort.Random,
    /** null = sin límite. */
    val limit: Int? = 50,
)

@Serializable
sealed interface SmartRule {
    @Serializable @SerialName("favourite") data class Favourite(val on: Boolean = true) : SmartRule
    @Serializable @SerialName("rating") data class RatingAtLeast(val stars: Int = 4) : SmartRule
    @Serializable @SerialName("unrated") data object Unrated : SmartRule
    @Serializable @SerialName("years") data class Years(val from: Int? = null, val to: Int? = null) : SmartRule
    @Serializable @SerialName("genre") data class Genre(val names: Set<String> = emptySet()) : SmartRule
    @Serializable @SerialName("artist") data class Artist(val name: String = "") : SmartRule
    @Serializable @SerialName("plays_min") data class PlaysAtLeast(val n: Long = 5) : SmartRule
    @Serializable @SerialName("plays_max") data class PlaysAtMost(val n: Long = 0) : SmartRule
    @Serializable @SerialName("played_within") data class PlayedWithin(val days: Int = 30) : SmartRule
    @Serializable @SerialName("not_played_for") data class NotPlayedFor(val days: Int = 90) : SmartRule
    @Serializable @SerialName("added_within") data class AddedWithin(val days: Int = 30) : SmartRule
}

@Serializable
enum class SmartSort(val label: String) {
    Random("Random"), MostPlayed("Most played"), LeastPlayed("Least played"), RecentlyAdded("Recently added"),
    RecentlyPlayed("Recently played"), TopRated("Top rated"), Year("Year"), Title("Title"),
}

object Smart {
    private const val DAY = 86_400_000L

    fun matches(rule: SmartRule, s: SongMeta, now: Long): Boolean = when (rule) {
        is SmartRule.Favourite -> s.starred == rule.on
        is SmartRule.RatingAtLeast -> s.rating >= rule.stars
        SmartRule.Unrated -> s.rating == 0
        is SmartRule.Years -> s.year != null && (rule.from == null || s.year >= rule.from) && (rule.to == null || s.year <= rule.to)
        is SmartRule.Genre -> rule.names.isEmpty() || s.genre?.let { g -> rule.names.any { it.equals(g, ignoreCase = true) } } == true
        is SmartRule.Artist -> rule.name.isBlank() || s.track.artist.contains(rule.name.trim(), ignoreCase = true)
        is SmartRule.PlaysAtLeast -> s.plays >= rule.n
        is SmartRule.PlaysAtMost -> s.plays <= rule.n
        is SmartRule.PlayedWithin -> s.lastPlayed != null && now - s.lastPlayed <= rule.days * DAY
        // Nunca escuchada también cuenta como "hace mucho".
        is SmartRule.NotPlayedFor -> s.lastPlayed == null || now - s.lastPlayed > rule.days * DAY
        is SmartRule.AddedWithin -> s.added != null && now - s.added <= rule.days * DAY
    }

    /** Las canciones de [list]: filtradas, ordenadas y recortadas. [seed] fija el orden aleatorio. */
    fun evaluate(list: SmartList, songs: List<SongMeta>, now: Long = System.currentTimeMillis(), seed: Long = now): List<Track> {
        val hits = songs.filter { s -> list.rules.all { matches(it, s, now) } }
        val sorted = when (list.sort) {
            SmartSort.Random -> hits.shuffled(Random(seed))
            SmartSort.MostPlayed -> hits.sortedByDescending { it.plays }
            SmartSort.LeastPlayed -> hits.sortedBy { it.plays }
            SmartSort.RecentlyAdded -> hits.sortedByDescending { it.added ?: 0 }
            SmartSort.RecentlyPlayed -> hits.sortedByDescending { it.lastPlayed ?: 0 }
            SmartSort.TopRated -> hits.sortedWith(compareByDescending<SongMeta> { it.rating }.thenByDescending { it.plays })
            SmartSort.Year -> hits.sortedWith(compareBy<SongMeta> { it.year ?: Int.MAX_VALUE }.thenBy { it.track.album }.thenBy { it.track.disc ?: 0 }.thenBy { it.track.trackNo ?: 0 })
            SmartSort.Title -> hits.sortedBy { it.track.title.lowercase() }
        }
        return (list.limit?.let { sorted.take(it) } ?: sorted).map { it.track }
    }

    /** Frase corta de una regla, para la lista y el editor. */
    fun describe(rule: SmartRule): String = when (rule) {
        is SmartRule.Favourite -> if (rule.on) "Favourite" else "Not a favourite"
        is SmartRule.RatingAtLeast -> "Rated ${"★".repeat(rule.stars)} or more"
        SmartRule.Unrated -> "Not rated"
        is SmartRule.Years -> when {
            rule.from != null && rule.to != null && rule.from == rule.to -> "From ${rule.from}"
            rule.from != null && rule.to != null -> "From ${rule.from}–${rule.to}"
            rule.from != null -> "From ${rule.from} on"
            rule.to != null -> "Up to ${rule.to}"
            else -> "Any year"
        }
        is SmartRule.Genre -> if (rule.names.isEmpty()) "Any genre" else "Genre: " + rule.names.sorted().joinToString(" or ")
        is SmartRule.Artist -> if (rule.name.isBlank()) "Any artist" else "Artist: ${rule.name.trim()}"
        is SmartRule.PlaysAtLeast -> "Played ${rule.n}+ times"
        is SmartRule.PlaysAtMost -> if (rule.n == 0L) "Never played" else "Played ${rule.n} times or fewer"
        is SmartRule.PlayedWithin -> "Played in the last ${days(rule.days)}"
        is SmartRule.NotPlayedFor -> "Not played for ${days(rule.days)}"
        is SmartRule.AddedWithin -> "Added in the last ${days(rule.days)}"
    }

    fun days(d: Int) = when {
        d % 365 == 0 -> if (d == 365) "year" else "${d / 365} years"
        d % 30 == 0 -> if (d == 30) "month" else "${d / 30} months"
        d % 7 == 0 -> if (d == 7) "week" else "${d / 7} weeks"
        d == 1 -> "day"
        else -> "$d days"
    }

    /** Puntos de partida de "New smart list". */
    val starters = listOf(
        SmartList(name = "Forgotten favourites", rules = listOf(SmartRule.Favourite(), SmartRule.NotPlayedFor(90)), sort = SmartSort.Random, limit = 50),
        SmartList(name = "Never played", rules = listOf(SmartRule.PlaysAtMost(0)), sort = SmartSort.Random, limit = 50),
        SmartList(name = "Top rated", rules = listOf(SmartRule.RatingAtLeast(4)), sort = SmartSort.TopRated, limit = 100),
        SmartList(name = "Recently added", rules = listOf(SmartRule.AddedWithin(30)), sort = SmartSort.RecentlyAdded, limit = null),
        SmartList(name = "On repeat", rules = listOf(SmartRule.PlayedWithin(30), SmartRule.PlaysAtLeast(3)), sort = SmartSort.MostPlayed, limit = 50),
    )
}

@Serializable
data class SmartState(val lists: List<SmartList> = emptyList())

/** files/smart-lists.json */
class SmartListStore(file: File, json: Json, scope: CoroutineScope) : SmartListStoreBase(file, Json(json) { encodeDefaults = true }, scope)

/** Guarda también los valores por defecto: así una regla guardada no cambia si cambian los de la app. */
open class SmartListStoreBase(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SmartState())
    val state: StateFlow<SmartState> = _state

    init {
        scope.launch(Dispatchers.IO) {
            suspendRunCatching { json.decodeFromString(SmartState.serializer(), file.readText()) }.getOrNull()?.let { _state.value = it }
        }
    }

    private fun change(f: (SmartState) -> SmartState) {
        _state.update(f)
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(SmartState.serializer(), _state.value)) } }
        }
    }

    fun get(id: String) = _state.value.lists.firstOrNull { it.id == id }

    /** Crea o actualiza (por id). */
    fun save(list: SmartList) = change { s ->
        if (s.lists.any { it.id == list.id }) s.copy(lists = s.lists.map { if (it.id == list.id) list else it }) else s.copy(lists = s.lists + list)
    }

    fun delete(id: String) = change { s -> s.copy(lists = s.lists.filterNot { it.id == id }) }

    /** Copia importada. */
    fun replace(saved: SmartState) = change { saved }
}
