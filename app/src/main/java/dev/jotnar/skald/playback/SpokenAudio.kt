@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import android.media.audiofx.DynamicsProcessing
import androidx.media3.common.MediaMetadata
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.jotnar.skald.data.history.PositionHistory
import dev.jotnar.skald.data.history.PositionMark
import kotlin.math.abs

/** Libro (o "libro/episodio") del elemento, o null si es música. */
fun MediaItem.spokenKey(): String? {
    val e = mediaMetadata.extras ?: return null
    val item = e.getString(EXTRA_ABS_ITEM) ?: return null
    return e.getString(EXTRA_ABS_EPISODE)?.let { "$item/$it" } ?: item
}

fun MediaItem.absItem(): String? = mediaMetadata.extras?.getString(EXTRA_ABS_ITEM)

/** Segundo del libro completo en el que está [item] a [positionMs]. */
fun MediaItem.globalSec(positionMs: Long) = (mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0) + positionMs / 1000.0

/** Salta [deltaMs] dentro del libro completo, pasando de archivo si hace falta (libros en varios archivos). */
fun Player.seekGlobalBy(deltaMs: Long) {
    val item = currentMediaItem ?: return
    if (item.absItem() == null) { seekTo((currentPosition + deltaMs).coerceAtLeast(0)); return }
    val target = (item.globalSec(currentPosition) + deltaMs / 1000.0).coerceAtLeast(0.0)
    var index = 0
    for (i in 0 until mediaItemCount) {
        if ((getMediaItemAt(i).mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0) <= target) index = i else break
    }
    val offset = getMediaItemAt(index).mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
    seekTo(index, ((target - offset) * 1000).toLong().coerceAtLeast(0))
}

/**
 * El reproductor que ven la notificación, los auriculares, el widget y el coche: "atrás" y "adelante"
 * saltan lo que diga Ajustes (en libros, sobre el libro completo).
 */
class SkipPlayer(
    player: ExoPlayer, private val back: () -> Int, private val forward: () -> Int,
    private val cover: (String) -> android.net.Uri? = { null },
) : ForwardingPlayer(player) {
    // Lo que suena, visto desde fuera: el panel del coche abre esta dirección y la del servidor pide credenciales.
    override fun getMediaMetadata(): MediaMetadata {
        val m = super.getMediaMetadata()
        val url = m.artworkUri?.takeIf { it.scheme == "http" || it.scheme == "https" } ?: return m
        return cover(url.toString())?.let { m.buildUpon().setArtworkUri(it).build() } ?: m
    }
    override fun seekBack() = seekGlobalBy(-back() * 1000L)
    override fun seekForward() = seekGlobalBy(forward() * 1000L)
    override fun getSeekBackIncrement() = back() * 1000L
    override fun getSeekForwardIncrement() = forward() * 1000L
}

/**
 * Realce de voz: compresor suave + limitador (DynamicsProcessing) sobre la salida del reproductor, para
 * que las voces flojas y fuertes queden parecidas en el coche o la calle. Se rehace si cambia la sesión de audio.
 */
class VoiceBoost(private val player: ExoPlayer) : Player.Listener {
    private var fx: DynamicsProcessing? = null
    private var on = false

    init { player.addListener(this) }

    fun set(enabled: Boolean) {
        if (enabled == on) return
        on = enabled
        if (enabled) create() else release()
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) { if (on) { release(); create() } }

    private fun create() {
        val id = player.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: return
        fx = runCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, true, 1, false, 0, true,
            ).build()
            // Un solo tramo de frecuencias: comprime 3:1 por encima de -30 dB y sube 8 dB después.
            cfg.setMbcBandAllChannelsTo(0, DynamicsProcessing.MbcBand(true, 20_000f, 5f, 120f, 3f, -30f, 6f, -90f, 1f, 0f, 8f))
            cfg.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f))
            DynamicsProcessing(0, id, cfg).apply { enabled = true }
        }.getOrNull()
    }

    private fun release() { fx?.let { runCatching { it.release() } }; fx = null }

    fun close() { release(); player.removeListener(this) }
}

/**
 * Apunta en [PositionHistory] dónde estaba un libro antes de saltar lejos (más de [JUMP_SEC]) o al pausarlo.
 * Los saltos cortos de los botones no cuentan.
 */
class PositionRecorder(private val player: ExoPlayer, private val history: PositionHistory) : Player.Listener {
    init { player.addListener(this) }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        val from = oldPosition.mediaItem ?: return
        val to = newPosition.mediaItem ?: return
        val key = from.spokenKey() ?: return
        if (to.spokenKey() != key) return
        val a = from.globalSec(oldPosition.positionMs)
        val b = to.globalSec(newPosition.positionMs)
        if (abs(b - a) > JUMP_SEC) history.record(key, PositionMark(a, PositionMark.Kind.Jump, System.currentTimeMillis(), b))
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (playWhenReady || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
        mark(PositionMark.Kind.Pause)
    }

    /** El temporizador acaba de parar el libro. */
    fun sleepFired() = mark(PositionMark.Kind.Sleep)

    private fun mark(kind: PositionMark.Kind) {
        val item = player.currentMediaItem ?: return
        val key = item.spokenKey() ?: return
        history.record(key, PositionMark(item.globalSec(player.currentPosition), kind, System.currentTimeMillis()))
    }

    fun release() = player.removeListener(this)

    companion object { const val JUMP_SEC = 65.0 }
}
