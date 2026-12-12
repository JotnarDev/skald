@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
            runCatching { absRepo.startSession(itemId, episodeId) }
                .onSuccess { s -> if (s == null || s.tracks.isEmpty()) playError = "This item has no playable audio." else play(s, settings.speechSpeed.first()) }
                .onFailure { playError = "Couldn't start playback: ${it.friendly()}" }
            starting = null
        }
    }
}

/** Descarga un libro o episodio: pide la ficha y encola sus archivos. */
fun StartsPlayback.download(itemId: String, episodeId: String?, downloads: dev.jotnar.skald.data.downloads.Downloads?) {
    downloads ?: return
    viewModelScope.launch {
        runCatching { absRepo.sessionForDownload(itemId, episodeId) }
            .onSuccess { s -> if (s == null || s.tracks.isEmpty()) playError = "This item has no audio to download." else downloads.downloadSession(s, s.author) }
            .onFailure { playError = "Couldn't start the download: ${it.friendly()}" }
    }
}

class BooksViewModel(private val repo: BookRepository, settings: SettingsStore) : StartsPlayback(repo, settings) {
    var books by mutableStateOf<Loadable<List<Book>>>(Loadable.Loading); private set
    var continueItems by mutableStateOf<List<Book>>(emptyList()); private set
    var refreshing by mutableStateOf(false); private set
    init { load() }
    fun refresh() { refreshing = true; load() }
    fun load() = viewModelScope.launch {
        if (!refreshing) books = Loadable.Loading
        val cont = async { runCatching { repo.continueListening() }.getOrDefault(emptyList()) }
        books = runCatching { Loadable.Ready(repo.books()) }.getOrElse { Loadable.Failed(it.friendly()) }
        continueItems = cont.await().mapNotNull(InProgress::book)
        refreshing = false
    }
}

class PodcastsViewModel(private val repo: BookRepository, settings: SettingsStore) : StartsPlayback(repo, settings) {
    var podcasts by mutableStateOf<Loadable<List<Podcast>>>(Loadable.Loading); private set
    var continueItems by mutableStateOf<List<InProgress>>(emptyList()); private set
    var refreshing by mutableStateOf(false); private set
    init { load() }
    fun refresh() { refreshing = true; load() }
    fun load() = viewModelScope.launch {
        if (!refreshing) podcasts = Loadable.Loading
        val cont = async { runCatching { repo.continueListening() }.getOrDefault(emptyList()) }
        podcasts = runCatching { Loadable.Ready(repo.podcasts()) }.getOrElse { Loadable.Failed(it.friendly()) }
        continueItems = cont.await().filter { it.podcast != null && it.episode != null }
        refreshing = false
    }
}

class BookDetailViewModel(private val repo: BookRepository, settings: SettingsStore, private val id: String) : StartsPlayback(repo, settings) {
    var state by mutableStateOf<Loadable<BookDetail>>(Loadable.Loading); private set
    init { load() }
    fun load() = viewModelScope.launch {
        if (state !is Loadable.Ready) state = Loadable.Loading
        state = runCatching { repo.book(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed("Book not found") }.getOrElse { Loadable.Failed(it.friendly()) }
    }
}

class PodcastDetailViewModel(private val repo: BookRepository, settings: SettingsStore, private val id: String) : StartsPlayback(repo, settings) {
    var state by mutableStateOf<Loadable<PodcastDetail>>(Loadable.Loading); private set
    init { load() }
    fun load() = viewModelScope.launch {
        if (state !is Loadable.Ready) state = Loadable.Loading
        state = runCatching { repo.podcast(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed("Podcast not found") }.getOrElse { Loadable.Failed(it.friendly()) }
    }
}
