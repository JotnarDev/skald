@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.data.downloads

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.SongMeta
import dev.jotnar.skald.data.music.SourceFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Lo que falta por tener en el teléfono y cuánto ocupa (aproximado si el servidor no da tamaños). */
class LibraryPlan(
    val songFiles: List<PlannedFile>,
    val songs: Int,
    val musicBytes: Long,
    val books: List<Book>,
    val bookBytes: Long,
    val free: Long,
)

/** Preparando la cola: libros ya pedidos al servidor, de cuántos. */
data class Preparing(val done: Int, val total: Int)

/**
 * "Descargar toda la biblioteca": la música del servidor (se ve en Descargas por álbumes) y los
 * audiolibros. Los podcasts no: tienen su propia descarga automática.
 */
class LibraryDownload(
    private val downloads: () -> Downloads,
    private val music: MusicRepository,
    private val books: BookRepository,
    private val scope: CoroutineScope,
) {
    private val _preparing = MutableStateFlow<Preparing?>(null)
    val preparing: StateFlow<Preparing?> = _preparing
    private val _missed = MutableStateFlow(0)
    /** Libros que el servidor no dejó preparar la última vez. */
    val missed: StateFlow<Int> = _missed
    private var job: Job? = null

    suspend fun measure(): LibraryPlan {
        val d = downloads()
        val have = d.completed.value
        val songs = if (music.hasServer()) music.songIndex(0).filter { it.track.uri.startsWith("http") } else emptyList()
        val albums = if (songs.isEmpty()) emptyList() else music.albums(SourceFilter.Server, includeLocal = false)
        val missingSongs = songs.filter { it.track.id !in have }
        val missingBooks = books.books().filter { d.group(Downloads.bookGroup(it.id))?.complete != true }
        return LibraryPlan(
            albumFiles(songs, albums), missingSongs.size, missingSongs.sumOf(::songBytes),
            missingBooks, missingBooks.sumOf(::bookBytes), d.storage().free,
        )
    }

    fun start(plan: LibraryPlan, withMusic: Boolean, withBooks: Boolean) {
        job?.cancel()
        job = scope.launch {
            try {
                val d = downloads()
                val wanted = if (withBooks) plan.books else emptyList()
                _missed.value = 0
                _preparing.value = Preparing(0, wanted.size)
                if (withMusic) d.addAll(plan.songFiles)
                val files = wanted.flatMapIndexed { i, b ->
                    _preparing.value = Preparing(i, wanted.size)
                    val s = suspendRunCatching { books.sessionForDownload(b.id, null) }.getOrNull()?.takeIf { it.tracks.isNotEmpty() }
                    if (s == null) { _missed.value++; emptyList() } else d.sessionFiles(s, s.author)
                }
                if (files.isNotEmpty()) d.addAll(files)
            } finally {
                _preparing.value = null
            }
        }
    }

    fun cancel() {
        job?.cancel()
        scope.launch { downloads().cancelPending() }
    }
}

/** Las canciones por álbum y en orden, con los mismos grupos que descargar cada álbum a mano. */
internal fun albumFiles(songs: List<SongMeta>, albums: List<Album>): List<PlannedFile> {
    val byId = albums.associateBy { it.id }
    return songs.map { it.track }.distinctBy { it.id }.groupBy { it.albumId ?: it.id }.flatMap { (albumId, tracks) ->
        val album = byId[albumId]
        tracks.sortedWith(compareBy({ it.disc ?: 1 }, { it.trackNo ?: Int.MAX_VALUE }, { it.title })).mapIndexed { i, t ->
            val group = Downloads.albumGroup(albumId)
            PlannedFile(t.id, t.uri, DownloadMeta(
                group, "album", album?.title ?: t.album, album?.artist ?: t.artist, album?.cover ?: t.cover, i, track = t, openId = albumId,
            ))
        }
    }
}

/** Bytes de una canción; sin dato, como un MP3 de 256 kbps. */
internal fun songBytes(s: SongMeta): Long = s.size ?: (s.track.durationMs * 32)

/** Bytes de un libro; sin dato, a 128 kbps. */
internal fun bookBytes(b: Book): Long = b.size.takeIf { it > 0 } ?: (b.durationSec * 16_000).toLong()
