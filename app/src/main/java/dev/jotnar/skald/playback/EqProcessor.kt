@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import dev.jotnar.skald.data.eq.Coeffs
import dev.jotnar.skald.data.eq.EqPreset
import dev.jotnar.skald.data.eq.coeffs
import java.nio.ByteBuffer
import kotlin.math.pow

/**
 * Ecualizador paramétrico (fase 5) dentro de ExoPlayer: biquads en coma flotante sobre PCM de 16 bits,
 * con el preamp delante. [preset] se puede cambiar mientras suena; null = pasa el audio tal cual.
 */
class EqProcessor : BaseAudioProcessor() {
    @Volatile var preset: EqPreset? = null
    /** Consola: realce de graves (0–100 %), anchura estéreo (0–200 %) y balance (−100…100). */
    @Volatile var shape: Shape = Shape()

    data class Shape(val bass: Int = 0, val width: Int = 100, val balance: Int = 0) {
        val neutral get() = bass == 0 && width == 100 && balance == 0
    }

    /** El ajuste con el realce de graves sumado como un estante bajo (hasta +12 dB, con el preamp compensado). */
    private fun withBass(p: EqPreset?, bass: Int): EqPreset? {
        if (bass <= 0) return p
        val db = bass * 0.12
        val base = p ?: EqPreset("none", "", 0.0, emptyList())
        return base.copy(preamp = base.preamp - db * 0.8, filters = base.filters + dev.jotnar.skald.data.eq.EqFilter(dev.jotnar.skald.data.eq.FilterType.LowShelf, 90.0, db, 0.7))
    }
    private var bassFor: Pair<EqPreset?, Int>? = null
    private var bassPreset: EqPreset? = null

    private var applied: EqPreset? = null
    private var appliedRate = 0
    private var coeffs: Array<Coeffs> = emptyArray()
    private var gainLin = 1.0
    /** Estado por filtro y canal: x1, x2, y1, y2. */
    private var state: Array<DoubleArray> = emptyArray()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioProcessor.AudioFormat.NOT_SET
        return inputAudioFormat
    }

    private fun prepare(p: EqPreset, rate: Int, channels: Int) {
        if (p === applied && rate == appliedRate && state.size == p.filters.size * channels) return
        val keep = applied?.filters?.size == p.filters.size && rate == appliedRate && state.size == p.filters.size * channels
        coeffs = p.filters.map { it.coeffs(rate) }.toTypedArray()
        gainLin = 10.0.pow(p.preamp / 20)
        if (!keep) state = Array(p.filters.size * channels) { DoubleArray(4) }
        applied = p; appliedRate = rate
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val sh = shape
        val raw = preset
        if (bassFor?.first !== raw || bassFor?.second != sh.bass) { bassPreset = withBass(raw, sh.bass); bassFor = raw to sh.bass }
        val p = bassPreset
        val stereo = !sh.neutral && (sh.width != 100 || sh.balance != 0) && inputAudioFormat.channelCount == 2
        if ((p == null || p.isFlat) && !stereo) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        val eq = p != null && !p.isFlat
        if (eq) prepare(p!!, inputAudioFormat.sampleRate, channels)
        val n = if (eq) coeffs.size else 0
        val g = if (eq) gainLin else 1.0
        if (!stereo) {
            var ch = 0
            while (inputBuffer.remaining() >= 2) {
                val x = filter(inputBuffer.short / 32768.0 * g, ch, channels, n)
                out.putShort((x * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
                ch = (ch + 1) % channels
            }
        } else {
            // Estéreo: medio/lados para la anchura; el balance baja el lado contrario (el centro queda igual).
            val w = sh.width / 100.0
            val gl = if (sh.balance > 0) 1.0 - sh.balance / 100.0 else 1.0
            val gr = if (sh.balance < 0) 1.0 + sh.balance / 100.0 else 1.0
            while (inputBuffer.remaining() >= 4) {
                val l = filter(inputBuffer.short / 32768.0 * g, 0, 2, n)
                val r = filter(inputBuffer.short / 32768.0 * g, 1, 2, n)
                val mid = (l + r) / 2; val side = (l - r) / 2 * w
                out.putShort(((mid + side) * gl * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
                out.putShort(((mid - side) * gr * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
            }
        }
        out.flip()
    }

    private fun filter(input: Double, ch: Int, channels: Int, n: Int): Double {
        var x = input
        for (i in 0 until n) {
            val k = coeffs[i]
            val s = state[i * channels + ch]
            val y = k.b0 * x + k.b1 * s[0] + k.b2 * s[1] - k.a1 * s[2] - k.a2 * s[3]
            s[1] = s[0]; s[0] = x; s[3] = s[2]; s[2] = y
            x = y
        }
        return x
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) { for (s in state) s.fill(0.0) }
    override fun onReset() { applied = null; state = emptyArray(); coeffs = emptyArray() }
}
