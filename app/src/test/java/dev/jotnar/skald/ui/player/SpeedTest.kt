package dev.jotnar.skald.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedTest {
    @Test fun snapsToTwentiethsWithinRange() {
        assertEquals(1.25f, snapSpeed(1.26f), 0f)
        assertEquals(1.05f, snapSpeed(1f + 0.05f), 0f)
        assertEquals(0.5f, snapSpeed(0.1f), 0f)
        assertEquals(3f, snapSpeed(9f), 0f)
    }

    @Test fun labels() {
        assertEquals("1.0×", speedText(1f))
        assertEquals("1.25×", speedText(1.25f))
        assertEquals("1.5×", speedText(1.5f))
        assertEquals("0.85×", speedText(0.85f))
    }
}
