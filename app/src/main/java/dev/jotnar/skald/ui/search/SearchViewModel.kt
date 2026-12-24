package dev.jotnar.skald.ui.search

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.books.Podcast
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.MusicResults
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.ui.books.StartsPlayback
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

data class SearchResults(
    val music: MusicResults = MusicResults(),
    val books: List<Book> = emptyList(),
    val podcasts: List<Podcast> = emptyList(),
    /** Fuentes que fallaron (se avisa sin ocultar el resto). */
    val failed: List<String> = emptyList(),
) {
    val isEmpty get() = music.artists.isEmpty() && music.albums.isEmpty() && music.tracks.isEmpty() && books.isEmpty() && podcasts.isEmpty()
}

/** Busca en todas las fuentes activas a la vez, 300 ms después de dejar de escribir. */
@OptIn(FlowPreview::class)
class SearchViewModel(
    private val music: MusicRepository,
    private val books: BookRepository,
    settings: SettingsStore,
    private val server: Boolean,
    private val local: Boolean,
    private val abs: Boolean,
    /** Teléfono (rediseño): búsquedas recientes y atajos cuando no hay nada escrito. */
    val recent: dev.jotnar.skald.data.search.RecentSearches? = null,
    private val replay: dev.jotnar.skald.data.replay.ReplayStore? = null,
    /** Tarjetas de género de Edda (color y portada); sin Edda se usa el color automático. */
    private val genreLook: dev.jotnar.skald.data.music.GenreCardSource? = null,
) : StartsPlayback(books, settings) {
    /** Un atajo de la pantalla vacía: álbum, libro o episodio para seguir. */
    data class Shortcut(val kind: String, val id: String, val cover: String?, val title: String, val subtitle: String, val podcastId: String? = null)
    var shortcuts by mutableStateOf<List<Shortcut>>(emptyList()); private set
    var artists by mutableStateOf<List<dev.jotnar.skald.data.music.Artist>>(emptyList()); private set
    var genres by mutableStateOf<List<String>>(emptyList()); private set
    var genreCards by mutableStateOf<Map<String, dev.jotnar.skald.data.music.GenreCard>>(emptyMap()); private set

    /** Carga los atajos (una vez) para la pantalla sin texto. */
    fun loadIdle() {
        if (idleLoaded || recent == null) return
        idleLoaded = true
        if (server && genreLook != null) viewModelScope.launch {
            genreCards = genreLook.cached()
            genreLook.fetch()?.let { genreCards = it }
        }
        viewModelScope.launch {
            val played = async { if (server) suspendRunCatching { music.recentlyPlayed(8) }.getOrDefault(emptyList()) else emptyList() }
            val cont = async { if (abs) suspendRunCatching { books.continueListening() }.getOrDefault(emptyList()) else emptyList() }
            val spoken = cont.await().mapNotNull { c ->
                c.episode?.let { e -> Shortcut("episode", e.id, c.podcast?.cover, e.title, c.podcast?.title.orEmpty(), c.podcast?.id) }
                    ?: c.book?.let { b -> Shortcut("book", b.id, b.cover, b.title, b.author) }
            }
            val albums = played.await().map { Shortcut("album", it.id, it.cover, it.title, it.artist) }
            shortcuts = (albums.take(2) + spoken.take(2) + albums.drop(2) + spoken.drop(2)).take(10)
            // Tus artistas: los más escuchados en Replay; si no hay, los de lo escuchado hace poco.
            val all = suspendRunCatching { music.artists(dev.jotnar.skald.data.music.SourceFilter.All, local) }.getOrDefault(emptyList())
            val byId = all.associateBy { it.id }
            val top = replay?.plays?.value.orEmpty().groupBy { it.artistId }.filterKeys { it != null }
                .entries.sortedByDescending { e -> e.value.sumOf { it.ms } }.mapNotNull { byId[it.key] }
            val fromAlbums = played.await().mapNotNull { a -> a.artistId?.let(byId::get) }
            artists = (top + fromAlbums).distinctBy { it.id }.take(10)
            if (server) genres = suspendRunCatching {
                music.songIndex().mapNotNull { it.genre?.takeIf { g -> g.isNotBlank() } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key }
            }.getOrDefault(emptyList())
        }
    }
    private var idleLoaded = false

    val query = TextFieldState()
    var results by mutableStateOf<SearchResults?>(null); private set
    var searching by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }.distinctUntilChanged().debounce(300).collectLatest { q ->
                if (q.length < 2) { results = null; searching = false; return@collectLatest }
                searching = true
                val m = async { suspendRunCatching { music.search(q, server, local) } }
                val b = async { if (abs) suspendRunCatching { books.search(q) } else Result.success(emptyList<Book>() to emptyList()) }
                val mr = m.await(); val br = b.await()
                results = SearchResults(
                    mr.getOrDefault(MusicResults()),
                    br.getOrNull()?.first.orEmpty(), br.getOrNull()?.second.orEmpty(),
                    listOfNotNull(str(R.string.music_server_2).takeIf { mr.isFailure }, "Audiobookshelf".takeIf { br.isFailure }),
                )
                searching = false
            }
        }
    }
}

