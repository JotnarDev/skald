package dev.jotnar.skald.ui.home

import dev.jotnar.skald.data.music.Suggestions
import dev.jotnar.skald.data.music.suggest
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.history.ListeningHistory
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.LOCAL
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.ui.books.StartsPlayback
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Una tarjeta de "Continue listening": un libro, un episodio o la última música. */
sealed interface ContinueItem {
    val at: Long
    data class Spoken(val item: InProgress) : ContinueItem {
        override val at get() = (item.episode?.progress ?: item.book?.progress)?.updatedAt ?: 0
    }
    data class Music(val last: LastMusic) : ContinueItem { override val at get() = last.at }

    val kind: ContinueKind get() = when {
        this is Music -> ContinueKind.Music
        this is Spoken && item.episode != null -> ContinueKind.Podcasts
        else -> ContinueKind.Audiobooks
    }
}

/** Filtros de "Continue listening" (píldoras). */
enum class ContinueKind(private val res: Int) { Music(R.string.kind_music), Audiobooks(R.string.kind_books), Podcasts(R.string.kind_podcasts); val label get() = str(res) }

/** Qué fuentes están activas y conectadas (decide qué secciones se piden). */
data class HomeSources(val server: Boolean, val local: Boolean, val abs: Boolean) {
    val any get() = server || local || abs
}

class HomeViewModel(
    private val music: MusicRepository,
    private val books: BookRepository,
    private val history: ListeningHistory,
    settings: SettingsStore,
) : StartsPlayback(books, settings) {
    var continueItems by mutableStateOf<List<ContinueItem>>(emptyList()); private set
    /** null = todo. Se queda mientras la app esté abierta. */
    var continueFilter by mutableStateOf<ContinueKind?>(null)
    var recentlyPlayed by mutableStateOf<List<Album>>(emptyList()); private set
    var recentlyAdded by mutableStateOf<List<Album>>(emptyList()); private set
    var newEpisodes by mutableStateOf<List<InProgress>>(emptyList()); private set
    /** Mixes y álbumes por descubrir (teléfono y tablet). */
    var suggestions by mutableStateOf(Suggestions()); private set
    private var suggest = false
    /** Libros a medias (rediseño del teléfono: "Your books"). */
    var yourBooks by mutableStateOf<List<dev.jotnar.skald.data.books.Book>>(emptyList()); private set
    /** true hasta la primera carga completa (para no enseñar "nada aún" mientras llega). */
    var loading by mutableStateOf(true); private set
    var refreshing by mutableStateOf(false); private set

    private var sources: HomeSources? = null
    private var lastLoad = 0L

    /** Al entrar en Inicio: primera carga, o recarga silenciosa si han pasado 20 s (el progreso cambia al escuchar). */
    fun show(s: HomeSources, withSuggestions: Boolean = false) {
        suggest = withSuggestions
        val changed = s != sources
        sources = s
        if (changed || System.currentTimeMillis() - lastLoad > 20_000) load()
    }

    fun refresh() { refreshing = true; load() }

    private fun load() = viewModelScope.launch {
        val s = sources ?: return@launch
        lastLoad = System.currentTimeMillis()
        if (suggest) loadSuggestions(s.server)
        val cont = async { if (s.abs) suspendRunCatching { books.continueListening() }.getOrDefault(emptyList()) else emptyList() }
        val last = async { history.load() }
        val played = async { if (s.server) suspendRunCatching { music.recentlyPlayed() }.getOrDefault(emptyList()) else emptyList() }
        val added = async { if (s.server) suspendRunCatching { music.recentlyAdded() }.getOrDefault(emptyList()) else emptyList() }
        val eps = async { if (s.abs) suspendRunCatching { books.newEpisodes().take(8) }.getOrDefault(emptyList()) else emptyList() }

        val lastMusic = last.await()?.takeIf { lm ->
            val id = lm.current?.id ?: return@takeIf false
            if (id.startsWith(LOCAL)) s.local else s.server
        }
        continueItems = (cont.await().filter { it.book != null || it.episode != null }.map { ContinueItem.Spoken(it) } +
            listOfNotNull(lastMusic?.let { ContinueItem.Music(it) })).sortedByDescending { it.at }.take(12)
        yourBooks = cont.await().mapNotNull { it.book }
        recentlyPlayed = played.await()
        recentlyAdded = added.await()
        newEpisodes = eps.await()
        loading = false
        refreshing = false
        warmUp(s)
    }

    private var suggesting: Job? = null

    /** Aparte de lo demás: con una biblioteca grande, pedir todas las canciones tarda. */
    private fun loadSuggestions(server: Boolean) {
        suggesting?.cancel()
        if (!server) { suggestions = Suggestions(); return }
        suggesting = viewModelScope.launch {
            val songs = suspendRunCatching { music.songIndex(SUGGESTIONS_AGE) }.getOrNull() ?: return@launch
            suggestions = withContext(Dispatchers.Default) { suggest(songs, System.currentTimeMillis(), LocalDate.now().toEpochDay()) }
        }
    }

    /**
     * Una vez por arranque, en segundo plano: pide las bibliotecas completas para que la copia sin
     * conexión esté al día aunque no se haya abierto cada pestaña.
     */
    private fun warmUp(s: HomeSources) {
        if (warmed) return
        warmed = true
        viewModelScope.launch {
            if (s.abs) { suspendRunCatching { books.books() }; suspendRunCatching { books.podcasts() } }
            if (s.server) suspendRunCatching { music.albums(SourceFilter.Server, includeLocal = false) }
        }
    }

    private companion object { var warmed = false }
}

/** Cada cuánto se vuelven a pedir las canciones para las recomendaciones. */
const val SUGGESTIONS_AGE = 60 * 60_000L
