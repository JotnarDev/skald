@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.jotnar.skald.data.settings.MusicPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** ¿Se funde el paso de [current] a [next]? No con libros, ni (si se pide) dentro de un álbum en orden. */
fun shouldCrossfade(current: MediaItem?, next: MediaItem?, shuffle: Boolean, prefs: MusicPrefs): Boolean {
    if (prefs.crossfadeSec <= 0 || current == null || next == null) return false
    if (current.mediaId.startsWith("abs:") || next.mediaId.startsWith("abs:")) return false
    if (prefs.gaplessAlbums && !shuffle) {
        val a = current.mediaMetadata.extras?.getString(EXTRA_ALBUM_ID)
        if (a != null && a == next.mediaMetadata.extras?.getString(EXTRA_ALBUM_ID)) return false
    }
    return true
}

/**
 * Crossfade (fase 5): en los últimos segundos de una canción, un segundo reproductor empieza la
 * siguiente mientras el volumen pasa de uno a otro (curva de igual potencia). Al acabar la canción, el
 * reproductor principal salta al mismo punto de la siguiente y el segundo se calla. Cualquier gesto
 * (pausa, saltar, buscar) cancela el fundido.
 */
class Crossfader(
    private val player: ExoPlayer,
    private val makeSecond: () -> ExoPlayer,
    private val prefs: () -> MusicPrefs,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var second: ExoPlayer? = null
    private var watch: Job? = null
    private var fade: Job? = null
    /** Fundido en marcha / ya en el paso al reproductor principal. */
    private var fading = false
    private var handing = false

    init { player.addListener(this) }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) startWatch()
        else if (fading && !handing && !player.playWhenReady) abort("pause")
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (!fading) return
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !handing) handOver() else if (!handing) abort("transition $reason")
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (fading && !handing && reason == Player.DISCONTINUITY_REASON_SEEK) abort("seek")
    }

    private fun startWatch() {
        if (watch?.isActive == true) return
        watch = scope.launch {
            while (isActive && player.isPlaying) {
                if (!fading) maybeStart()
                delay(200)
            }
        }
    }

    private fun maybeStart() {
        val p = prefs()
        val fadeMs = p.crossfadeSec * 1000L
        val duration = player.duration.takeIf { it > 0 } ?: return
        if (player.repeatMode == Player.REPEAT_MODE_ONE || !player.hasNextMediaItem()) return
        if (duration < fadeMs * 2 + 2000) return
        val left = duration - player.currentPosition
        if (left > fadeMs || left < 400) return
        val next = player.getMediaItemAt(player.nextMediaItemIndex)
        if (!shouldCrossfade(player.currentMediaItem, next, player.shuffleModeEnabled, p)) return
        start(next, left)
    }

    private fun start(next: MediaItem, fadeMs: Long) {
        val s = second ?: makeSecond().also { second = it }
        fading = true
        s.volume = 0f
        s.setMediaItem(next)
        s.prepare()
        s.play()
        Log.d(TAG, "fade ${fadeMs}ms → ${next.mediaMetadata.title}")
        fade = scope.launch {
            val t0 = System.currentTimeMillis()
            while (isActive) {
                val t = ((System.currentTimeMillis() - t0).toFloat() / fadeMs).coerceIn(0f, 1f)
                player.volume = cos(t * PI / 2).toFloat()
                s.volume = sin(t * PI / 2).toFloat()
                if (t >= 1f) break
                delay(40)
            }
        }
    }

    /** La canción acabó: el principal (ya en la siguiente, en silencio) salta adonde va el segundo. */
    private fun handOver() {
        val s = second ?: return abort("no second")
        handing = true
        fade?.cancel()
        player.volume = 0f
        s.volume = 1f
        scope.launch {
            // Primero un salto con margen (la carga tarda) y, ya con datos, un ajuste fino.
            player.seekTo(s.currentPosition + 300)
            repeat(2) {
                waitReady()
                val diff = player.currentPosition - s.currentPosition
                if (abs(diff) > 60) player.seekTo(s.currentPosition + 40)
            }
            waitReady()
            Log.d(TAG, "hand over, off by ${player.currentPosition - s.currentPosition} ms")
            player.volume = 1f
            s.stop(); s.clearMediaItems()
            fading = false; handing = false
        }
    }

    private suspend fun waitReady() {
        var waited = 0
        while (player.playbackState != Player.STATE_READY && waited < 3000) { delay(20); waited += 20 }
    }

    private fun abort(why: String) {
        Log.d(TAG, "abort: $why")
        fade?.cancel()
        second?.run { stop(); clearMediaItems() }
        player.volume = 1f
        fading = false; handing = false
    }

    fun close() {
        watch?.cancel(); fade?.cancel()
        player.removeListener(this)
        player.volume = 1f
        second?.release(); second = null
    }

    private companion object { const val TAG = "Crossfade" }
}
