@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.ExoPlayer
import dev.jotnar.skald.data.downloads.Downloads
import dev.jotnar.skald.data.settings.DataPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/**
 * "Get ahead" (lienzo "Settings · data & storage", aprobado): mientras suena algo, guarda en la caché
 * de streaming las siguientes canciones o los próximos minutos del libro, para túneles y zonas sin
 * cobertura. Lo ya descargado no se vuelve a guardar.
 */
class Prefetcher(
    private val player: ExoPlayer,
    private val downloads: Downloads,
    upstream: DataSource.Factory,
    private val prefs: () -> DataPrefs,
    private val scope: CoroutineScope,
) : Player.Listener {
    private val factory = downloads.streamFactory(upstream)
    private var job: Job? = null
    @Volatile private var writer: CacheWriter? = null

    init { player.addListener(this) }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = schedule()
    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying && job?.isActive != true) schedule() }

    /** Empieza unos segundos después, para no competir con lo que acaba de empezar a sonar. */
    fun schedule() {
        stop()
        job = scope.launch {
            delay(START_DELAY_MS)
            val item = player.currentMediaItem ?: return@launch
            if (item.absItem() != null) bookAhead() else songsAhead()
        }
    }

    private suspend fun songsAhead() {
        val n = prefs().aheadSongs.takeIf { it > 0 } ?: return
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        val repeat = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        var i = player.currentMediaItemIndex
        val uris = buildList {
            repeat(n) {
                i = timeline.getNextWindowIndex(i, repeat, player.shuffleModeEnabled)
                if (i == C.INDEX_UNSET) return@buildList
                player.getMediaItemAt(i).localConfiguration?.uri?.let { add(it) }
            }
        }
        for (uri in uris) {
            if (uri.scheme?.startsWith("http") != true || downloads.isDownloaded(uri.toString())) continue
            write(downloads.resolveForCache(uri))
        }
    }

    /** Libros y podcasts: los próximos minutos del archivo, calculando los bytes por su duración. */
    private suspend fun CoroutineScope.bookAhead() {
        while (isActive) {
            val minutes = prefs().aheadMinutes.takeIf { it > 0 } ?: return
            val uri = player.currentMediaItem?.localConfiguration?.uri ?: return
            if (uri.scheme?.startsWith("http") != true || downloads.isDownloaded(uri.toString())) return
            val length = ContentMetadata.getContentLength(downloads.streamCache.getContentMetadata(uri.toString()))
            val duration = player.duration
            if (length > 0 && duration > 0) {
                val perMs = length.toDouble() / duration
                val start = (player.currentPosition * perMs).toLong().coerceIn(0, length)
                val size = (minutes * 60_000L * perMs).toLong().coerceAtMost(length - start)
                if (size > 0) write(DataSpec.Builder().setUri(uri).setPosition(start).setLength(size).build())
                delay(BOOK_REFRESH_MS)
            } else delay(RETRY_MS) // aún no se sabe el tamaño: el reproductor lo apunta al abrir el archivo
        }
    }

    private suspend fun write(spec: DataSpec) {
        val w = CacheWriter(factory.createDataSourceForDownloading(), spec, null, null)
        writer = w
        try {
            runInterruptible(Dispatchers.IO) { w.cache() }
        } catch (e: CancellationException) {
            w.cancel(); throw e
        } catch (_: Exception) {
            // Sin red o el servidor no respondió: ya se intentará con la siguiente.
        } finally {
            writer = null
        }
    }

    fun stop() { job?.cancel(); writer?.cancel(); job = null }

    fun release() { stop(); player.removeListener(this) }

    private companion object {
        const val START_DELAY_MS = 4_000L
        const val BOOK_REFRESH_MS = 5 * 60_000L
        const val RETRY_MS = 30_000L
    }
}
