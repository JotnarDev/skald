package dev.jotnar.skald.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcTest {
    @Test fun syncedLinesAreSortedAndRepeatedStampsExpand() {
        val l = Lrc.parse("\uFEFF[ar:Someone]\n[00:12.5]second\n[00:01.20][00:30.00]chorus\n")!!
        assertTrue(l.synced)
        assertEquals(listOf(1200L, 12500L, 30000L), l.lines.map { it.startMs })
        assertEquals(listOf("chorus", "second", "chorus"), l.lines.map { it.text })
    }

    @Test fun plainTextKeepsLinesWithoutTimes() {
        val l = Lrc.parse("\nfirst line\n\nsecond line\n\n")!!
        assertFalse(l.synced)
        assertEquals(listOf("first line", "", "second line"), l.lines.map { it.text })
        assertNull(l.lines.first().startMs)
    }

    @Test fun emptyFileHasNoLyrics() {
        assertNull(Lrc.parse("[ti:Only tags]\n\n"))
    }
}
