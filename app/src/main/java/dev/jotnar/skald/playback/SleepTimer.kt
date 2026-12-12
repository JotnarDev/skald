@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import android.os.Bundle
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.SessionCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Órdenes del temporizador entre la UI y el servicio. */
object Sleep {
    const val SET = "skald.sleep.set"
    const val CANCEL = "skald.sleep.cancel"
    val setCommand = SessionCommand(SET, Bundle.EMPTY)
    val cancelCommand = SessionCommand(CANCEL, Bundle.EMPTY)

    // Argumentos de SET y extras de la sesión (estado para la UI)
    const val MODE = "sleep.mode"            // "minutes" | "track" | "chapter" | ausente = apagado
    const val MINUTES = "sleep.minutes"
    const val ENDS_AT = "sleep.endsAt"       // hora del reloj (ms) en que se apaga, modo "minutes"
    const val CHAPTER_END = "sleep.chapterEnd" // segundo del libro en que termina el capítulo

    const val FADE_MS = 10_000L
}

/**
 * Temporizador para dormir dentro del servicio (sigue aunque se cierre la app): por minutos, al
 * acabar la canción o al acabar el capítulo. Los últimos 10 s baja el volumen poco a poco.
 */
class SleepTimer(
    private val player: ExoPlayer,
    private val scope: CoroutineScope,
    private val publish: (Bundle) -> Unit,
) : Player.Listener {
    private var job: Job? = null
    private var mode: String? = null
    private var endsAt = 0L
    private var chapterEnd = 0.0

    init { player.addListener(this) }

    fun set(args: Bundle) {
        cancel(publishState = false)
        mode = args.getString(Sleep.MODE) ?: return publishState()
        when (mode) {
            "minutes" -> endsAt = System.currentTimeMillis() + args.getInt(Sleep.MINUTES, 15) * 60_000L
            "track" -> player.pauseAtEndOfMediaItems = true
            "chapter" -> chapterEnd = args.getDouble(Sleep.CHAPTER_END, 0.0)
        }
        if (mode != "track") job = scope.launch { loop() }
        publishState()
    }

    fun cancel(publishState: Boolean = true) {
        job?.cancel(); job = null
        if (mode == "track") player.pauseAtEndOfMediaItems = false
        mode = null
        player.volume = 1f
        if (publishState) publishState()
    }

    private suspend fun kotlinx.coroutines.CoroutineScope.loop() {
        while (isActive) {
            val left = when (mode) {
                "minutes" -> endsAt - System.currentTimeMillis()
                "chapter" -> ((chapterEnd - globalSec()) * 1000 / player.playbackParameters.speed).toLong()
                else -> return
            }
            if (left <= 0) { fire(); return }
            // Solo baja el volumen mientras suena; en pausa el tiempo sigue corriendo (modo minutos).
            player.volume = if (left < Sleep.FADE_MS && player.isPlaying) (left.toFloat() / Sleep.FADE_MS).coerceIn(0.05f, 1f) else 1f
            delay(200)
        }
    }

    private fun globalSec(): Double {
        val off = player.currentMediaItem?.mediaMetadata?.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
        return off + player.currentPosition / 1000.0
    }

    private fun fire() {
        player.pause()
        cancel()
    }

    /** "Al acabar la canción": ExoPlayer pausa solo al final del elemento; entonces se apaga el modo. */
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (mode == "track" && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) cancel()
    }

    private fun publishState() = publish(Bundle().apply {
        mode?.let { putString(Sleep.MODE, it) }
        if (mode == "minutes") putLong(Sleep.ENDS_AT, endsAt)
        if (mode == "chapter") putDouble(Sleep.CHAPTER_END, chapterEnd)
    })

    fun release() { cancel(publishState = false); player.removeListener(this) }
}
