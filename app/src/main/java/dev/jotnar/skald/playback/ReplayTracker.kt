package dev.jotnar.skald.playback

import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.jotnar.skald.data.replay.Play
import dev.jotnar.skald.data.replay.ReplayStore

/**
 * Cuenta para Replay lo que suena de música en este teléfono: una escucha vale si pasa de 30 s
 * (o de la mitad en canciones cortas). Los libros y podcasts no se cuentan aquí: ese tiempo ya lo
 * guarda Audiobookshelf y Replay lo lee de allí.
 */
class ReplayTracker(private val player: Player, private val store: ReplayStore) : Player.Listener {
    private var item: MediaItem? = player.currentMediaItem
    private var startedAt = System.currentTimeMillis()
    private var listened = 0L
    private var since = if (player.isPlaying) SystemClock.elapsedRealtime() else 0L

    init { player.addListener(this) }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) { if (since == 0L) since = SystemClock.elapsedRealtime() } else flushTime()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flushTime()
        commit()
        item = mediaItem
        startedAt = System.currentTimeMillis()
        listened = 0
        if (player.isPlaying) since = SystemClock.elapsedRealtime()
    }

    private fun flushTime() {
        if (since > 0) listened += SystemClock.elapsedRealtime() - since
        since = if (player.isPlaying) SystemClock.elapsedRealtime() else 0L
    }

    private fun commit() {
        val it = item ?: return
        if (it.mediaId.startsWith("abs:")) return
        val t = it.toTrack() ?: return
        val need = if (t.durationMs > 0) minOf(30_000L, t.durationMs / 2) else 30_000L
        if (listened < need) return
        store.record(Play(t.id, t.title, t.artist, t.artistId, t.album, t.albumId, t.cover, startedAt, listened))
        listened = 0
    }

    fun release() {
        flushTime()
        commit()
        player.removeListener(this)
    }
}
