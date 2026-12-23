@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import dev.jotnar.skald.core.suspendRunCatching
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.jotnar.skald.data.books.BookRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mantiene al día el progreso en Audiobookshelf mientras suena un libro o episodio: sincroniza cada
 * 15 s y al pausar, y cierra la sesión al cambiar a otra cosa o al parar el servicio. El tiempo
 * escuchado se cuenta en tiempo real (no en tiempo de libro), como espera el servidor.
 */
class AbsSessionTracker(
    private val player: Player,
    private val books: BookRepository,
    /** Hilo principal: lee el reproductor. */
    private val scope: CoroutineScope,
    /** Ámbito de la app: los envíos sobreviven aunque el servicio se destruya. */
    private val appScope: CoroutineScope,
) : Player.Listener {
    private var sessionId: String? = null
    private var duration = 0.0
    private var itemId: String? = null
    private var episodeId: String? = null
    private var listenedMs = 0L
    private var lastTick = 0L
    private var loop: Job? = null
    /** Última posición conocida de la sesión actual: al cambiar de elemento el reproductor ya apunta al nuevo. */
    private var lastPos = 0.0

    init { player.addListener(this) }

    private fun MediaItem?.session() = this?.mediaMetadata?.extras?.getString(EXTRA_ABS_SESSION)

    /** Posición en el libro completo (segundos). */
    fun globalSec(): Double {
        val extras = player.currentMediaItem?.mediaMetadata?.extras ?: return 0.0
        return extras.getDouble(EXTRA_TRACK_OFFSET) + player.currentPosition / 1000.0
    }

    /** Guarda la posición si lo que suena sigue siendo la sesión actual. */
    private fun sample() { if (sessionId != null && player.currentMediaItem.session() == sessionId) lastPos = globalSec() }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = check()
    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        // Saltos dentro de la misma sesión (capítulos, ±10/30 s, cambio de archivo): se toma la posición nueva.
        if (newPosition.mediaItem.session() == sessionId) sample()
        else if (oldPosition.mediaItem.session() == sessionId) {
            lastPos = (oldPosition.mediaItem?.mediaMetadata?.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0) + oldPosition.positionMs / 1000.0
        }
    }
    override fun onIsPlayingChanged(isPlaying: Boolean) {
        check()
        if (isPlaying) startLoop() else { countUntilNow(); sample(); flush(close = false) }
    }
    // Al terminar solo se sincroniza (el servidor lo marca como terminado): si se vuelve a reproducir
    // desde un capítulo, la sesión sigue abierta. Se cierra al cambiar a otra cosa o al parar el servicio.
    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) flush(close = false) }

    private fun check() {
        val now = player.currentMediaItem.session()
        if (now == sessionId) return
        if (sessionId != null) flush(close = true)
        sessionId = now
        val extras = player.currentMediaItem?.mediaMetadata?.extras
        duration = extras?.getDouble(EXTRA_TOTAL_DURATION) ?: 0.0
        itemId = extras?.getString(EXTRA_ABS_ITEM)
        episodeId = extras?.getString(EXTRA_ABS_EPISODE)
        listenedMs = 0; lastTick = System.currentTimeMillis()
        lastPos = if (now != null) globalSec() else 0.0
        if (now != null && player.isPlaying) startLoop()
    }

    /** Suma el tramo desde el último tick (se llama justo al pausar). */
    private fun countUntilNow() {
        val t = System.currentTimeMillis()
        if (lastTick != 0L) listenedMs += (t - lastTick).coerceIn(0, 1_500)
        lastTick = t
    }

    private fun startLoop() {
        if (loop?.isActive == true || sessionId == null) return
        lastTick = System.currentTimeMillis()
        loop = scope.launch {
            while (isActive && player.isPlaying && sessionId != null) {
                delay(1000)
                val t = System.currentTimeMillis()
                if (player.isPlaying) listenedMs += t - lastTick
                lastTick = t
                sample()
                if (listenedMs >= 15_000) flush(close = false)
            }
        }
    }

    /** Envía el progreso. Si falla (sin red), el tiempo escuchado se acumula para el siguiente envío. */
    fun flush(close: Boolean) {
        val id = sessionId ?: return
        sample()
        val pos = lastPos
        val listened = listenedMs / 1000.0
        listenedMs = 0
        val dur = duration
        val item = itemId; val ep = episodeId
        if (close) { sessionId = null; loop?.cancel() }
        appScope.launch(Dispatchers.IO) {
            // Sesión local (escuchando una descarga sin conexión): directo a pendientes.
            val ok = !id.startsWith("local:") && suspendRunCatching { if (close) books.close(id, pos, listened, dur) else books.sync(id, pos, listened, dur) }.isSuccess
            if (!ok) {
                // Sin conexión: la posición se guarda y se envía cuando el servidor vuelva a responder.
                if (item != null) books.keepForLater(item, ep, pos, dur)
                if (!close) withContext(Dispatchers.Main) { if (sessionId == id) listenedMs += (listened * 1000).toLong() }
            }
        }
    }

    fun release() {
        if (player.isPlaying) countUntilNow()
        flush(close = true)
        player.removeListener(this)
    }
}
