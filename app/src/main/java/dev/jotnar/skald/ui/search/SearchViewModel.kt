package dev.jotnar.skald.ui.search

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
) : StartsPlayback(books, settings) {
    val query = TextFieldState()
    var results by mutableStateOf<SearchResults?>(null); private set
    var searching by mutableStateOf(false); private set

    init {
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }.distinctUntilChanged().debounce(300).collectLatest { q ->
                if (q.length < 2) { results = null; searching = false; return@collectLatest }
                searching = true
                val m = async { runCatching { music.search(q, server, local) } }
                val b = async { if (abs) runCatching { books.search(q) } else Result.success(emptyList<Book>() to emptyList()) }
                val mr = m.await(); val br = b.await()
                results = SearchResults(
                    mr.getOrDefault(MusicResults()),
                    br.getOrNull()?.first.orEmpty(), br.getOrNull()?.second.orEmpty(),
                    listOfNotNull("music server".takeIf { mr.isFailure }, "Audiobookshelf".takeIf { br.isFailure }),
                )
                searching = false
            }
        }
    }
}

