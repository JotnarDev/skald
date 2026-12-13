package dev.jotnar.skald.ui.offline

import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineTextTest {
    @Test fun labels() {
        assertEquals("Original", qualityText(0))
        assertEquals("128 kbps", qualityText(128))
        assertEquals("3 songs · 30 min", aheadText(3, 30))
        assertEquals("1 song", aheadText(1, 0))
        assertEquals("15 min", aheadText(0, 15))
        assertEquals("Off", aheadText(0, 0))
        assertEquals("512 MB", mbText(512))
        assertEquals("2 GB", mbText(2048))
        val now = 10_000_000_000L
        assertEquals("just now", agoText(now - 20_000, now))
        assertEquals("40 min ago", agoText(now - 40 * 60_000, now))
        assertEquals("2 h ago", agoText(now - 2 * 3_600_000 - 5 * 60_000, now))
        assertEquals("3 d ago", agoText(now - 3 * 86_400_000L, now))
    }
}
