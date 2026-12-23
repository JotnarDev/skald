@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import dev.jotnar.skald.core.suspendRunCatching
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.SessionCommand
import dev.jotnar.skald.data.settings.Listening
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/** Órdenes del temporizador entre la UI y el servicio. */
object Sleep {
    const val SET = "skald.sleep.set"
    const val CANCEL = "skald.sleep.cancel"
    const val EXTEND = "skald.sleep.extend"
    const val UNDO = "skald.sleep.undo"
    val setCommand = SessionCommand(SET, Bundle.EMPTY)
    val cancelCommand = SessionCommand(CANCEL, Bundle.EMPTY)
    val extendCommand = SessionCommand(EXTEND, Bundle.EMPTY)
    val undoCommand = SessionCommand(UNDO, Bundle.EMPTY)

    // Argumentos de SET y extras de la sesión (estado para la UI)
    const val MODE = "sleep.mode"            // "minutes" | "track" | "chapter" | ausente = apagado
    const val MINUTES = "sleep.minutes"
    const val ENDS_AT = "sleep.endsAt"       // hora del reloj (ms) en que se apaga, modo "minutes"
    const val CHAPTER_END = "sleep.chapterEnd" // segundo del libro en que termina el capítulo
    // Último "más tiempo": cuándo (reloj, ms), cuántos minutos y si fue agitando el teléfono.
    const val EXTENDED_AT = "sleep.extendedAt"
    const val EXTENDED_MIN = "sleep.extendedMin"
    const val EXTENDED_SHAKE = "sleep.extendedShake"

    const val FADE_MS = 10_000L
    /** Agitar funciona el último minuto y hasta 30 s después de que se pare. */
    const val SHAKE_BEFORE_MS = 60_000L
    const val SHAKE_AFTER_MS = 30_000L
}

/**
 * Temporizador para dormir dentro del servicio (sigue aunque se cierre la app): por minutos, al
 * acabar la canción o al acabar el capítulo. Los últimos 10 s baja el volumen poco a poco.
 * Con "Shake to add time" (lienzo "Sleep timer · shake to add time", aprobado), agitar el teléfono al
 * final, o justo después de que pare, suma minutos y vuelve a sonar; se puede deshacer.
 */
class SleepTimer(
    private val context: Context,
    private val player: ExoPlayer,
    private val scope: CoroutineScope,
    private val prefs: () -> Listening,
    private val onFired: () -> Unit,
    private val publish: (Bundle) -> Unit,
) : Player.Listener, SensorEventListener {
    private data class State(val mode: String?, val endsAt: Long, val chapterEnd: Double)

    private var job: Job? = null
    private var mode: String? = null
    private var endsAt = 0L
    private var chapterEnd = 0.0
    private var firedAt = 0L
    private var fired: State? = null
    private var undo: Pair<State, Boolean>? = null
    private var extended: Bundle = Bundle.EMPTY
    private var afterJob: Job? = null

    private val sensors = context.getSystemService(SensorManager::class.java)
    private var listening = false
    private var lastPeak = 0L
    private var lastShake = 0L

    init { player.addListener(this) }

    fun set(args: Bundle) {
        cancel(publishState = false)
        mode = args.getString(Sleep.MODE) ?: return publishState()
        when (mode) {
            "minutes" -> endsAt = System.currentTimeMillis() + args.getInt(Sleep.MINUTES, 15) * 60_000L
            "track" -> player.pauseAtEndOfMediaItems = true
            "chapter" -> chapterEnd = args.getDouble(Sleep.CHAPTER_END, 0.0)
        }
        start()
        publishState()
    }

    private fun start() { if (mode == "minutes" || mode == "chapter") job = scope.launch { loop() } }

    fun cancel(publishState: Boolean = true) {
        job?.cancel(); job = null
        if (mode == "track") player.pauseAtEndOfMediaItems = false
        mode = null
        player.volume = 1f
        listen(false)
        if (publishState) publishState()
    }

    /** Suma [minutes] a lo que quede (o vuelve a sonar si acaba de parar). [shake]: lo pidió agitando. */
    fun extend(minutes: Int, shake: Boolean = false) {
        val now = System.currentTimeMillis()
        val justFired = fired != null && now - firedAt < Sleep.SHAKE_AFTER_MS
        if (mode == null && !justFired) return
        undo = (if (justFired) fired!! else State(mode, endsAt, chapterEnd)) to justFired
        val left = if (justFired) 0L else leftMs().coerceAtLeast(0)
        job?.cancel(); job = null
        if (mode == "track") player.pauseAtEndOfMediaItems = false
        mode = "minutes"
        endsAt = now + left + minutes * 60_000L
        fired = null; afterJob?.cancel()
        player.volume = 1f
        if (justFired) player.play()
        listen(false)
        start()
        extended = Bundle().apply { putLong(Sleep.EXTENDED_AT, now); putInt(Sleep.EXTENDED_MIN, minutes); putBoolean(Sleep.EXTENDED_SHAKE, shake) }
        publishState()
    }

    /** Deshace el último [extend]: vuelve el temporizador de antes (y si ya había parado, para otra vez). */
    fun undoExtend() {
        val (state, wasFired) = undo ?: return
        undo = null
        job?.cancel(); job = null
        extended = Bundle.EMPTY
        if (wasFired) { mode = null; player.pause(); player.volume = 1f; publishState(); return }
        mode = state.mode; endsAt = state.endsAt; chapterEnd = state.chapterEnd
        if (mode == "track") player.pauseAtEndOfMediaItems = true
        start()
        publishState()
    }

    private fun leftMs(): Long = when (mode) {
        "minutes" -> endsAt - System.currentTimeMillis()
        "chapter" -> ((chapterEnd - globalSec()) * 1000 / player.playbackParameters.speed).toLong()
        else -> Long.MAX_VALUE
    }

    private suspend fun CoroutineScope.loop() {
        while (isActive) {
            val left = leftMs()
            if (left <= 0) { fire(); return }
            // Solo baja el volumen mientras suena; en pausa el tiempo sigue corriendo (modo minutos).
            player.volume = if (left < Sleep.FADE_MS && player.isPlaying) (left.toFloat() / Sleep.FADE_MS).coerceIn(0.05f, 1f) else 1f
            listen(left < Sleep.SHAKE_BEFORE_MS && player.isPlaying)
            delay(200)
        }
    }

    private fun globalSec(): Double {
        val off = player.currentMediaItem?.mediaMetadata?.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
        return off + player.currentPosition / 1000.0
    }

    private fun fire() {
        val state = State(mode, endsAt, chapterEnd)
        player.pause()
        onFired()
        cancel()
        // Un rato después de parar todavía se puede agitar para seguir escuchando.
        if (prefs().shake) {
            fired = state; firedAt = System.currentTimeMillis()
            listen(true)
            afterJob?.cancel()
            afterJob = scope.launch { delay(Sleep.SHAKE_AFTER_MS); fired = null; if (mode == null) listen(false) }
        }
    }

    // --- Agitar ---
    private fun listen(on: Boolean) {
        val want = on && prefs().shake
        if (want == listening) return
        val accel = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        listening = want
        if (want) sensors.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME) else sensors.unregisterListener(this)
    }

    /** Dos sacudidas fuertes (más de 2,3 g) en menos de medio segundo = agitar. */
    override fun onSensorChanged(event: SensorEvent) {
        val (x, y, z) = event.values
        val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        if (g < SHAKE_G) return
        val now = System.currentTimeMillis()
        if (now - lastShake < 1_500) return
        if (now - lastPeak in 80..500) {
            lastShake = now
            buzz()
            extend(prefs().shakeMinutes, shake = true)
        }
        lastPeak = now
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun buzz() = suspendRunCatching {
        // Android 9-11 (teles): sin VibratorManager ni efectos predefinidos.
        val vibrator = if (android.os.Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(android.os.Vibrator::class.java)
        val effect = if (android.os.Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
            else VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
        vibrator?.vibrate(effect)
    }

    /** "Al acabar la canción": ExoPlayer pausa solo al final del elemento; entonces se apaga el modo. */
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (mode == "track" && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) cancel()
    }

    private fun publishState() = publish(Bundle().apply {
        mode?.let { putString(Sleep.MODE, it) }
        if (mode == "minutes") putLong(Sleep.ENDS_AT, endsAt)
        if (mode == "chapter") putDouble(Sleep.CHAPTER_END, chapterEnd)
        putAll(extended)
    })

    fun release() { cancel(publishState = false); afterJob?.cancel(); listen(false); player.removeListener(this) }

    companion object { private const val SHAKE_G = 2.3f }
}
