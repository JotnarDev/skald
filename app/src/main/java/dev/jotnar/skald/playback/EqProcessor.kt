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
        val p = preset
        if (p == null || p.isFlat) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val channels = inputAudioFormat.channelCount
        prepare(p, inputAudioFormat.sampleRate, channels)
        val n = coeffs.size
        var ch = 0
        while (inputBuffer.remaining() >= 2) {
            var x = inputBuffer.short / 32768.0 * gainLin
            for (i in 0 until n) {
                val k = coeffs[i]
                val s = state[i * channels + ch]
                val y = k.b0 * x + k.b1 * s[0] + k.b2 * s[1] - k.a1 * s[2] - k.a2 * s[3]
                s[1] = s[0]; s[0] = x; s[3] = s[2]; s[2] = y
                x = y
            }
            out.putShort((x * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort())
            ch = (ch + 1) % channels
        }
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) { for (s in state) s.fill(0.0) }
    override fun onReset() { applied = null; state = emptyArray(); coeffs = emptyArray() }
}
