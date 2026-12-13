package dev.jotnar.skald.data.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineTest {
    private fun info(kind: String, title: String, pos: Int, auto: Boolean = false) = GroupInfo(kind, title, "sub", null, "id-$title", pos, auto)

    @Test fun aSongCanBelongToAnAlbumAndAPlaylist() {
        val album = DownloadMeta("album:a", "album", "Album", "sub", null, 3, openId = "id-Album")
        val both = album.with("playlist:p", info("playlist", "Road trip", 0))
        assertEquals(listOf("album:a", "playlist:p"), both.memberships.map { it.first })
        // Añadirla otra vez al mismo grupo no cambia nada.
        assertEquals(both, both.with("album:a", info("album", "Album", 3)))
    }

    @Test fun leavingTheMainGroupPromotesTheNext() {
        val both = DownloadMeta("album:a", "album", "Album", "sub", null, 3).with("playlist:p", info("playlist", "Road trip", 7))
        val rest = both.without("album:a")!!
        assertEquals("playlist:p", rest.group)
        assertEquals("playlist", rest.kind)
        assertEquals(7, rest.position)
        assertEquals(emptyMap<String, GroupInfo>(), rest.extra)
        assertNull(rest.without("playlist:p"))
        assertEquals(listOf("album:a"), both.without("playlist:p")!!.memberships.map { it.first })
    }

    @Test fun podcastRuleKeepsTheNewestAndDropsFinished() {
        val eps = listOf(Triple("old", 1L, false), Triple("new", 3L, true), Triple("mid", 2L, false), Triple("older", 0L, false))
        assertEquals(listOf("mid", "old"), OfflineSync.wantedEpisodes(eps, PodcastRule(3, deleteFinished = true)))
        assertEquals(listOf("new", "mid", "old"), OfflineSync.wantedEpisodes(eps, PodcastRule(3, deleteFinished = false)))
        assertEquals(listOf("new"), OfflineSync.wantedEpisodes(eps, PodcastRule(1, deleteFinished = false)))
    }
}
