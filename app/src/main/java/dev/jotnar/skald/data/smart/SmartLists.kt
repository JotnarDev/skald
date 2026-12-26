package dev.jotnar.skald.data.smart

import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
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
enum class SmartSort(private val res: Int) {
    Random(R.string.sort_random), MostPlayed(R.string.sort_most_played), LeastPlayed(R.string.sort_least_played), RecentlyAdded(R.string.sort_recently_added),
    RecentlyPlayed(R.string.sort_recently_played), TopRated(R.string.sort_top_rated), Year(R.string.sort_year), Title(R.string.sort_title);

    val label get() = str(res)
}

/** Lo más escuchado: la carpeta de Música y la sección de Inicio. */
fun mostPlayedList() = SmartList("preset-most", str(R.string.most_played), listOf(SmartRule.PlaysAtLeast(1)), SmartSort.MostPlayed, 100)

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
        is SmartRule.Favourite -> if (rule.on) str(R.string.favourite) else str(R.string.not_a_favourite)
        is SmartRule.RatingAtLeast -> str(R.string.rated_or_more, "★".repeat(rule.stars))
        SmartRule.Unrated -> str(R.string.not_rated)
        is SmartRule.Years -> when {
            rule.from != null && rule.to != null && rule.from == rule.to -> str(R.string.from, rule.from)
            rule.from != null && rule.to != null -> str(R.string.from_2, rule.from, rule.to)
            rule.from != null -> str(R.string.from_on, rule.from)
            rule.to != null -> str(R.string.up_to, rule.to)
            else -> str(R.string.any_year)
        }
        is SmartRule.Genre -> if (rule.names.isEmpty()) str(R.string.any_genre) else str(R.string.genre) + rule.names.sorted().joinToString(str(R.string.or))
        is SmartRule.Artist -> if (rule.name.isBlank()) str(R.string.any_artist) else str(R.string.artist, rule.name.trim())
        is SmartRule.PlaysAtLeast -> str(R.string.played_times, rule.n)
        is SmartRule.PlaysAtMost -> if (rule.n == 0L) str(R.string.never_played) else str(R.string.played_times_or_fewer, rule.n)
        is SmartRule.PlayedWithin -> str(R.string.played_in_the_last, days(rule.days))
        is SmartRule.NotPlayedFor -> str(R.string.not_played_for, days(rule.days))
        is SmartRule.AddedWithin -> str(R.string.added_in_the_last, days(rule.days))
    }

    fun days(d: Int) = when {
        d % 365 == 0 -> plural(R.plurals.span_years, d / 365)
        d % 30 == 0 -> plural(R.plurals.span_months, d / 30)
        d % 7 == 0 -> plural(R.plurals.span_weeks, d / 7)
        else -> plural(R.plurals.span_days, d)
    }

    /** Puntos de partida de "New smart list". */
    val starters get() = listOf(
        SmartList(name = str(R.string.forgotten_favourites), rules = listOf(SmartRule.Favourite(), SmartRule.NotPlayedFor(90)), sort = SmartSort.Random, limit = 50),
        SmartList(name = str(R.string.never_played), rules = listOf(SmartRule.PlaysAtMost(0)), sort = SmartSort.Random, limit = 50),
        SmartList(name = str(R.string.top_rated), rules = listOf(SmartRule.RatingAtLeast(4)), sort = SmartSort.TopRated, limit = 100),
        SmartList(name = str(R.string.recently_added), rules = listOf(SmartRule.AddedWithin(30)), sort = SmartSort.RecentlyAdded, limit = null),
        SmartList(name = str(R.string.on_repeat), rules = listOf(SmartRule.PlayedWithin(30), SmartRule.PlaysAtLeast(3)), sort = SmartSort.MostPlayed, limit = 50),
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
