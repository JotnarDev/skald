package dev.jotnar.skald.data.music

import dev.jotnar.skald.data.music.LrcLib.Companion.toLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MixAndLrcLibTest {
    private fun t(id: String, artist: String) = Track(id, id, artist, null, "", null, 1000, null, null, null, "http://x/$id")

    @Test fun mixAvoidsTheSameArtistTwiceInARow() {
        val list = listOf(t("1", "A"), t("2", "A"), t("3", "B"), t("4", "A"), t("5", "C"), t("6", "B"))
        repeat(20) { seed ->
            val out = mixOrder(list, 6, Random(seed))
            assertEquals(6, out.size)
            assertEquals(list.map { it.id }.toSet(), out.map { it.id }.toSet())
            // Con 3 de A entre 6 siempre se pueden separar.
            assertTrue(out.zipWithNext().none { (a, b) -> a.artist == b.artist })
        }
        assertEquals(3, mixOrder(list, 3).size)
    }

    @Test fun lrcLibPicksCloseDurationAndPrefersSynced() {
        val plain = LrcLib.Entry("Song", "Band", 200.0, plainLyrics = "line one\nline two")
        val synced = LrcLib.Entry("Song", "Band", 202.0, syncedLyrics = "[00:01.00] line one\n[00:05.00] line two")
        val far = LrcLib.Entry("Song", "Band", 260.0, syncedLyrics = "[00:01.00] far")
        val inst = LrcLib.Entry("Song", "Band", 200.0, instrumental = true)
        assertEquals(synced, LrcLib.pick(listOf(plain, far, synced, inst), 200))
        assertEquals(plain, LrcLib.pick(listOf(plain, far), 200))
        assertNull(LrcLib.pick(listOf(far, inst), 200))
        val l = synced.toLyrics()!!
        assertTrue(l.synced)
        assertEquals(LrcLib.SOURCE, l.source)
        assertEquals(1000L, l.lines.first().startMs)
    }
}
