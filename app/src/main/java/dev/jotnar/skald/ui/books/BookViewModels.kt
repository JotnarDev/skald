@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

import kotlinx.coroutines.withContext
import dev.jotnar.skald.data.cache.SavedOnly
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.books.BookSeries
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.books.BookDetail
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.books.PlaybackSession
import dev.jotnar.skald.data.books.Podcast
import dev.jotnar.skald.data.books.PodcastDetail
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.ui.music.Loadable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal fun Throwable.friendly() = message ?: javaClass.simpleName

/** Abrir sesión en el servidor y entregarla al reproductor, con estado "abriendo…" y errores. */
open class StartsPlayback(val absRepo: BookRepository, private val settings: SettingsStore) : ViewModel() {
    /** Clave del elemento que se está abriendo (para el indicador del botón). */
    var starting by mutableStateOf<String?>(null); private set
    var playError by mutableStateOf<String?>(null)

    fun start(itemId: String, episodeId: String?, play: (PlaybackSession, Float) -> Unit) {
        if (starting != null) return
        starting = episodeId ?: itemId
        viewModelScope.launch {
            suspendRunCatching { absRepo.startSession(itemId, episodeId) }
                .onSuccess { s -> if (s == null || s.tracks.isEmpty()) playError = str(R.string.this_item_has_no_playable_audio) else play(s, settings.sound(itemId).first().speed) }
                .onFailure { playError = str(R.string.couldnt_start_playback, it.friendly()) }
            starting = null
        }
    }
}

/** Descarga un libro o episodio: pide la ficha y encola sus archivos. */
fun StartsPlayback.download(itemId: String, episodeId: String?, downloads: dev.jotnar.skald.data.downloads.Downloads?) {
    downloads ?: return
    viewModelScope.launch {
        suspendRunCatching { absRepo.sessionForDownload(itemId, episodeId) }
            .onSuccess { s -> if (s == null || s.tracks.isEmpty()) playError = str(R.string.this_item_has_no_audio_to) else downloads.downloadSession(s, s.author) }
            .onFailure { playError = str(R.string.couldnt_start_the_download, it.friendly()) }
    }
}

/** Filtros de Audiobooks (chips). */
enum class BookFilter(private val res: Int) { All(R.string.filter_all), InProgress(R.string.filter_in_progress), NotStarted(R.string.filter_not_started), Finished(R.string.filter_finished); val label get() = str(res) }

/** Orden de Audiobooks (botón de la cabecera). */
enum class BookSort(private val res: Int) { Recent(R.string.booksort_recent), Added(R.string.booksort_added), Title(R.string.booksort_title), Author(R.string.booksort_author); val label get() = str(res) }

fun Book.matches(f: BookFilter): Boolean {
    val p = progress
    return when (f) {
        BookFilter.All -> true
        BookFilter.InProgress -> p != null && !p.finished && p.currentSec > 0
        BookFilter.NotStarted -> p == null || (!p.finished && p.currentSec <= 0)
        BookFilter.Finished -> p?.finished == true
    }
}

fun List<Book>.sortedFor(s: BookSort): List<Book> = when (s) {
    BookSort.Recent -> sortedWith(compareByDescending<Book> { it.progress?.updatedAt ?: 0L }.thenBy { it.title.lowercase() })
    BookSort.Added -> sortedByDescending { it.addedAt }
    BookSort.Title -> sortedBy { it.title.lowercase() }
    BookSort.Author -> sortedWith(compareBy({ it.author.lowercase() }, { it.title.lowercase() }))
}

class BooksViewModel(private val repo: BookRepository, settings: SettingsStore) : StartsPlayback(repo, settings) {
    var books by mutableStateOf<Loadable<List<Book>>>(Loadable.Loading); private set
    var filter by mutableStateOf(BookFilter.All)
    var sort by mutableStateOf(BookSort.Recent)
    var continueItems by mutableStateOf<List<Book>>(emptyList()); private set
    var refreshing by mutableStateOf(false); private set
    /** Null mientras no se haya pedido: solo hace falta al abrir "Series". Vacía si no se pudo. */
    var series by mutableStateOf<List<BookSeries>?>(null); private set
    init { load() }
    fun refresh() { refreshing = true; load(); if (series != null) loadSeries() }
    fun loadSeries() = viewModelScope.launch { series = suspendRunCatching { repo.series() }.getOrDefault(emptyList()) }
    fun load() = viewModelScope.launch {
        if (!refreshing) {
            books = Loadable.Loading
            withContext(SavedOnly) {
                suspendRunCatching { repo.books() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { books = Loadable.Ready(it) }
                suspendRunCatching { repo.continueListening() }.getOrNull()?.let { continueItems = it.mapNotNull(InProgress::book) }
            }
        }
        val cont = async { suspendRunCatching { repo.continueListening() }.getOrDefault(emptyList()) }
        books = suspendRunCatching { Loadable.Ready(repo.books()) }.getOrElse { Loadable.Failed(it.friendly()) }
        continueItems = cont.await().mapNotNull(InProgress::book)
        refreshing = false
    }
}

class PodcastsViewModel(private val repo: BookRepository, settings: SettingsStore) : StartsPlayback(repo, settings) {
    var podcasts by mutableStateOf<Loadable<List<Podcast>>>(Loadable.Loading); private set
    var continueItems by mutableStateOf<List<InProgress>>(emptyList()); private set
    /** "Latest episodes": los empezados y los nuevos, lo más reciente primero. */
    var latest by mutableStateOf<List<InProgress>>(emptyList()); private set
    var refreshing by mutableStateOf(false); private set
    init { load() }
    fun refresh() { refreshing = true; load() }
    fun load() = viewModelScope.launch {
        if (!refreshing) {
            podcasts = Loadable.Loading
            withContext(SavedOnly) {
                suspendRunCatching { repo.podcasts() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { podcasts = Loadable.Ready(it) }
                suspendRunCatching { repo.continueListening() }.getOrNull()?.let { c -> continueItems = c.filter { it.podcast != null && it.episode != null } }
            }
        }
        val cont = async { suspendRunCatching { repo.continueListening() }.getOrDefault(emptyList()) }
        podcasts = suspendRunCatching { Loadable.Ready(repo.podcasts()) }.getOrElse { Loadable.Failed(it.friendly()) }
        continueItems = cont.await().filter { it.podcast != null && it.episode != null }
        val fresh = suspendRunCatching { repo.newEpisodes() }.getOrDefault(emptyList())
        latest = (continueItems + fresh).distinctBy { it.episode!!.id }
            .sortedByDescending { maxOf(it.episode!!.publishedAt ?: 0, it.episode.progress?.updatedAt ?: 0) }
            .take(4)
        refreshing = false
    }
}

class BookDetailViewModel(private val repo: BookRepository, settings: SettingsStore, private val id: String) : StartsPlayback(repo, settings) {
    var state by mutableStateOf<Loadable<BookDetail>>(Loadable.Loading); private set
    init { load() }

    /** Marca el libro como terminado (o lo deshace) en Audiobookshelf y recarga la ficha. */
    fun setFinished(finished: Boolean) = viewModelScope.launch {
        suspendRunCatching { repo.setFinished(id, null, finished) }
            .onSuccess { load() }
            .onFailure { playError = str(R.string.couldnt_update_the_book, it.friendly()) }
    }
    fun load() = viewModelScope.launch {
        if (state !is Loadable.Ready) state = Loadable.Loading
        state = suspendRunCatching { repo.book(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed(str(R.string.book_not_found)) }.getOrElse { Loadable.Failed(it.friendly()) }
    }
}

class PodcastDetailViewModel(
    private val repo: BookRepository, val settings: SettingsStore, private val id: String,
    val offline: dev.jotnar.skald.data.downloads.OfflineController? = null,
) : StartsPlayback(repo, settings) {
    var state by mutableStateOf<Loadable<PodcastDetail>>(Loadable.Loading); private set
    init { load() }
    fun load() = viewModelScope.launch {
        if (state !is Loadable.Ready) state = Loadable.Loading
        state = suspendRunCatching { repo.podcast(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed(str(R.string.podcast_not_found)) }.getOrElse { Loadable.Failed(it.friendly()) }
    }
}
