package dev.jotnar.skald.data.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterTest {
    private val starts = listOf(0.0, 100.0, 200.0)

    @Test fun `next goes to the following chapter and stops at the last`() {
        assertEquals(100.0, chapterTarget(starts, 50.0, forward = true))
        assertEquals(200.0, chapterTarget(starts, 100.0, forward = true))
        assertNull(chapterTarget(starts, 250.0, forward = true))
    }

    @Test fun `previous returns to the start of this one first`() {
        assertEquals(100.0, chapterTarget(starts, 150.0, forward = false))
        assertEquals(0.0, chapterTarget(starts, 101.0, forward = false))
        assertEquals(0.0, chapterTarget(starts, 2.0, forward = false))
    }
}
