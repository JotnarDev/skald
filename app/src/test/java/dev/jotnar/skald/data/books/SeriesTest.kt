package dev.jotnar.skald.data.books

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesTest {
    private fun book(id: String, series: String?) = Book(id, "lib", id, "Author", null, series, null, "", 1.0, null)

    private fun shape(groups: List<Pair<BookSeries, List<Book>>>) = groups.map { (s, l) -> s.name to l.map { it.id } }

    private val books = listOf(
        book("eight", "Discworld #8, City Watch #1"),
        book("three", "Discworld #3"),
        book("fifteen", "Discworld #15, City Watch #2"),
        book("alone", null),
    )

    @Test fun `a book shows in every series it belongs to, in the server's order`() {
        val server = listOf(
            BookSeries("2", "Discworld", listOf("three", "eight", "fifteen")),
            BookSeries("1", "City Watch", listOf("eight", "fifteen")),
            BookSeries("3", "Not loaded", listOf("elsewhere")),
        )
        assertEquals(
            listOf("City Watch" to listOf("eight", "fifteen"), "Discworld" to listOf("three", "eight", "fifteen")),
            shape(groupBySeries(books, server)),
        )
    }

    @Test fun `without the server's list, series are read from each book and sorted by number`() {
        assertEquals(
            listOf("City Watch" to listOf("eight", "fifteen"), "Discworld" to listOf("three", "eight", "fifteen")),
            shape(groupBySeries(books, emptyList())),
        )
    }

    @Test fun `omnibus and unnumbered volumes`() {
        val list = listOf(book("extra", "Saga"), book("omnibus", "Saga #1-3"), book("four", "Saga #4"), book("half", "Saga #0.5"))
        assertEquals(listOf("Saga" to listOf("half", "omnibus", "four", "extra")), shape(groupBySeries(list, emptyList())))
    }

    private fun read(id: String, fraction: Double = 0.0) =
        book(id, null).copy(progress = if (fraction > 0) Progress(fraction, fraction, fraction >= 1.0, 0) else null)

    @Test fun `the number comes from the matching series`() {
        val b = book("a", "Discworld #8, City Watch #1")
        assertEquals("1", seriesNumber(b, "City Watch"))
        assertEquals("8", seriesNumber(b, "Discworld"))
        assertNull(seriesNumber(b, "Other"))
        assertNull(seriesNumber(book("b", "Saga"), "Saga"))
    }

    @Test fun `continues the book in progress before the first unfinished one`() {
        assertEquals(2, nextInSeries(listOf(read("1", 1.0), read("2"), read("3", 0.4)))?.first)
    }

    @Test fun `starts the first unfinished book, and nothing when all are done`() {
        assertEquals("2", nextInSeries(listOf(read("1", 1.0), read("2")))?.second?.id)
        assertNull(nextInSeries(listOf(read("1", 1.0))))
    }
}
