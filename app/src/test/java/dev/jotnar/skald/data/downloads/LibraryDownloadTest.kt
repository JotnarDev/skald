package dev.jotnar.skald.data.downloads

import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.SongMeta
import dev.jotnar.skald.data.music.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryDownloadTest {
    private fun song(id: String, album: String?, disc: Int?, no: Int?, size: Long? = null) = SongMeta(
        Track(id, "t$id", "artist", null, "name", album, 1000, no, disc, null, "http://x/$id"), size = size,
    )

    @Test fun `groups songs by album in disc and track order`() {
        val files = albumFiles(
            listOf(song("3", "a", 2, 1), song("2", "a", 1, 2), song("1", "a", 1, 1), song("4", null, null, null)),
            listOf(Album("a", "Album A", "Band", null, null, "cover", 3, 0)),
        )
        assertEquals(listOf("1", "2", "3", "4"), files.map { it.id })
        assertEquals(listOf("album:a", "album:a", "album:a", "album:4"), files.map { it.meta.group })
        assertEquals(listOf(0, 1, 2, 0), files.map { it.meta.position })
        assertEquals("Album A" to "Band", files.first().meta.title to files.first().meta.subtitle)
    }

    @Test fun `cancelling a half downloaded book removes it whole`() {
        val all = setOf("book:a:1", "book:a:2", "book:b:1", "srv:s1", "srv:s2")
        assertEquals(setOf("book:a:1", "book:a:2", "srv:s2"), Downloads.withWholeBooks(setOf("book:a:2", "srv:s2"), all))
    }

    @Test fun `estimates the size when the server gives none`() {
        assertEquals(500L, songBytes(song("1", "a", 1, 1, size = 500)))
        assertEquals(32_000L, songBytes(song("1", "a", 1, 1)))
    }
}
