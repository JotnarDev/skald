package dev.jotnar.skald.data.eq

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import dev.jotnar.skald.playback.EqProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class EqTest {
    private val sample = """
        Preamp: -6.6 dB
        Filter 1: ON LSC Fc 105 Hz Gain 8.2 dB Q 0.70
        Filter 2: ON PK Fc 105 Hz Gain -6.9 dB Q 0.37
        Filter 3: ON PK Fc 8263 Hz Gain 6.3 dB Q 1.29
        Filter 6: ON HSC Fc 10000 Hz Gain -6.4 dB Q 0.70
        Filter 7: OFF PK Fc 4463 Hz Gain -1.7 dB Q 5.45
    """.trimIndent()

    @Test fun readsAutoEqFiles() {
        val p = parseParametricEq(sample, "x", "1MORE Quad Driver", "AutoEQ · oratory1990")
        assertNotNull(p); p!!
        assertEquals(-6.6, p.preamp, 1e-9)
        assertEquals(4, p.filters.size) // el OFF no cuenta
        assertEquals(EqFilter(FilterType.LowShelf, 105.0, 8.2, 0.7), p.filters[0])
        assertEquals(FilterType.HighShelf, p.filters[3].type)
        assertNull(parseParametricEq("hello", "x", "x", null))
    }

    @Test fun curveMatchesTheFilters() {
        val peak = EqPreset("p", "p", 0.0, listOf(EqFilter(FilterType.Peak, 1000.0, 6.0, 1.0)))
        assertEquals(6.0, peak.responseDb(1000.0), 0.05)
        assertEquals(0.0, peak.responseDb(50.0), 0.2)
        val shelf = EqPreset("s", "s", -2.0, listOf(EqFilter(FilterType.LowShelf, 200.0, 6.0, 0.7)))
        assertEquals(4.0, shelf.responseDb(25.0), 0.2) // +6 abajo, con el preamp
        assertEquals(-2.0, shelf.responseDb(8000.0), 0.2)
        assertEquals(-6.0, EqPreset("b", "b", 0.0, listOf(EqFilter(FilterType.Peak, 100.0, 6.0, 1.0))).safePreamp(), 0.1)
    }

    @Test fun readsTheAutoEqIndex() {
        val idx = AutoEq.parseIndex(
            "# Index\nThis is a list\n\n- [AKG K7XX](./oratory1990/over-ear/AKG%20K7XX) by oratory1990\n" +
                "- [AKG K7XX](./crinacle/GRAS%2043AG-7%20over-ear/AKG%20K7XX) by crinacle on GRAS 43AG-7\n",
        )
        assertEquals(2, idx.size)
        assertEquals(AutoEqEntry("AKG K7XX", "oratory1990/over-ear/AKG%20K7XX", "oratory1990"), idx[0])
        assertEquals("crinacle on GRAS 43AG-7", idx[1].source)
    }

    /** Una onda de 1 kHz con un realce de +6 dB a 1 kHz sale al doble; sin ajuste, igual. */
    @Test fun processorBoostsTheRightFrequency() {
        fun run(p: EqPreset?): Double {
            val eq = EqProcessor().apply { preset = p }
            eq.configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
            eq.flush(AudioProcessor.StreamMetadata.DEFAULT)
            val n = 48_000
            val inBuf = ByteBuffer.allocateDirect(n * 2).order(ByteOrder.nativeOrder())
            for (i in 0 until n) inBuf.putShort((8000 * sin(2 * PI * 1000 * i / 48_000.0)).toInt().toShort())
            inBuf.flip()
            eq.queueInput(inBuf)
            val out = eq.output
            var peak = 0
            var i = 0
            while (out.remaining() >= 2) { val s = out.short.toInt(); if (i++ > n / 2) peak = maxOf(peak, abs(s)) }
            return peak.toDouble()
        }
        val flat = run(null)
        val boosted = run(EqPreset("p", "p", 0.0, listOf(EqFilter(FilterType.Peak, 1000.0, 6.02, 1.0))))
        assertEquals(8000.0, flat, 2.0)
        assertTrue("boosted=$boosted", abs(boosted / flat - 2.0) < 0.03)
    }
}
