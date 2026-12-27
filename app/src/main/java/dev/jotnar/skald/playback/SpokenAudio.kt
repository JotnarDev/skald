@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import android.media.audiofx.DynamicsProcessing
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.history.PositionHistory
import dev.jotnar.skald.data.history.PositionMark
import kotlin.math.abs

/**
 * La app pide con esto ir a un segundo del libro completo ([ARG_SEC]). Con la barra por capítulo no puede
 * hacerlo ella: el principio del archivo que ve es el del capítulo y antes de él no hay posición que pedir.
 */
val seekBook = androidx.media3.session.SessionCommand("dev.jotnar.skald.SEEK_BOOK", android.os.Bundle.EMPTY)
const val ARG_SEC = "sec"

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
 * Lo que ven de la reproducción el coche, la notificación y la app (no los servicios internos, que leen
 * el ExoPlayer): los saltos de Ajustes, la portada por una dirección que el coche puede abrir y, en un
 * libro con capítulos, la barra del capítulo en vez de la del libro entero.
 *
 * Para el capítulo, el archivo que suena se anuncia como si empezara donde empieza el capítulo (posición
 * y [EXTRA_TRACK_OFFSET] a la vez), así las cuentas de la app sobre el libro completo siguen saliendo.
 */
class SkipPlayer(
    private val player: ExoPlayer, private val back: () -> Int, private val forward: () -> Int,
    private val cover: (String) -> android.net.Uri? = { null },
    private val chapters: (MediaItem) -> List<Chapter> = { emptyList() },
) : ForwardingSimpleBasePlayer(player) {
    private var shown: Chapter? = null

    private fun chapterNow(): Chapter? {
        val item = player.currentMediaItem ?: return null
        val all = chapters(item)
        if (all.size < 2) return null
        val pos = item.globalSec(player.currentPosition)
        val c = all[all.indexOfLast { it.startSec <= pos + 0.5 }.coerceAtLeast(0)]
        return c.takeIf { it.endSec > it.startSec }
    }

    /** Llamar a menudo mientras suena: al cambiar de capítulo nada más avisa. */
    fun refresh() {
        if (chapterNow() != shown) invalidateState()
    }

    override fun getState(): State {
        val state = super.getState()
        val index = player.currentMediaItemIndex
        val chapter = chapterNow().also { shown = it }
        val out = state.buildUpon().setSeekBackIncrementMs(back() * 1000L).setSeekForwardIncrementMs(forward() * 1000L)
        val data = state.playlist.getOrNull(index) ?: return out.build()
        val item = data.mediaItem
        val metadata = data.mediaMetadata ?: item.mediaMetadata
        // El panel del coche abre la portada por su cuenta y la del servidor pide credenciales.
        val art = metadata.artworkUri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.let { cover(it.toString()) }
        if (art == null && chapter == null) return out.build()
        val shownMetadata = metadata.buildUpon()
        art?.let { shownMetadata.setArtworkUri(it) }
        val changed = data.buildUpon()
        if (chapter != null) {
            val length = ((chapter.endSec - chapter.startSec) * 1000).toLong()
            val extras = android.os.Bundle(item.mediaMetadata.extras ?: android.os.Bundle.EMPTY)
            // Cuánto hay del principio del archivo al del capítulo (negativo si empezó en el anterior).
            val shift = ((chapter.startSec - extras.getDouble(EXTRA_TRACK_OFFSET)) * 1000).toLong()
            extras.putDouble(EXTRA_TRACK_OFFSET, chapter.startSec)
            // Media3 no compara lo que hay dentro de extras: sin otro cambio (dos capítulos igual de largos),
            // la app no recibiría el nuevo principio y contaría desde el anterior.
            val number = chapters(item).indexOf(chapter) + 1
            changed.setMediaItem(item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).setTrackNumber(number).build()).build())
                .setDurationUs(length * 1000)
            shownMetadata.setDurationMs(length).setExtras(extras)
            out.setContentPositionMs { (player.contentPosition - shift).coerceIn(0, length) }
                .setContentBufferedPositionMs { (player.contentBufferedPosition - shift).coerceIn(0, length) }
            if (state.hasPositionDiscontinuity) {
                out.setPositionDiscontinuity(state.positionDiscontinuityReason, (state.discontinuityPositionMs - shift).coerceIn(0, length))
            }
        }
        val list = state.playlist.toMutableList()
        list[index] = changed.setMediaMetadata(shownMetadata.build()).build()
        return out.setPlaylist(list).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val chapter = shown
        val item = player.currentMediaItem
        when {
            seekCommand == Player.COMMAND_SEEK_BACK -> player.seekGlobalBy(-back() * 1000L)
            seekCommand == Player.COMMAND_SEEK_FORWARD -> player.seekGlobalBy(forward() * 1000L)
            // La posición llega contada desde el principio del capítulo que se enseña.
            chapter != null && item != null && mediaItemIndex == player.currentMediaItemIndex && positionMs != C.TIME_UNSET ->
                player.seekGlobalBy(((chapter.startSec - item.globalSec(player.currentPosition)) * 1000).toLong() + positionMs)
            else -> return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
        }
        return Futures.immediateVoidFuture()
    }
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
