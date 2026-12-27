package dev.jotnar.skald.data.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterNameTest {
    private fun book(vararg titles: String) = titles.mapIndexed { i, t -> Chapter(i, i * 60.0, (i + 1) * 60.0, t) }
    private fun name(c: List<Chapter>, i: Int) = chapterName(c, i) { "Ch. $it" }

    @Test fun `manda el titulo del libro, no la posicion`() {
        val c = book("Prologue", "Part I", "Chapter 1")
        assertEquals("Chapter 1", name(c, 2))
        assertNull(chapterPosition(c, 0))
    }

    @Test fun `sin titulo se usa la posicion`() {
        val c = book("", "  ")
        assertEquals("Ch. 2", name(c, 1))
        assertEquals(2, chapterPosition(c, 1))
    }
}
