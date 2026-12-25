package dev.jotnar.skald.data.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionsTest {
    private val library = listOf(Triple("A", "Folk", 20L), Triple("B", "Folk", 0L), Triple("C", "Metal", 0L), Triple("D", "Folk", 15L))
        .flatMap { (artist, genre, plays) ->
            (0 until 10).map { i ->
                val track = Track("$artist$i", "$artist$i", artist, artist, "$artist album", "$artist-album", 1_000, i, 1, null, "")
                SongMeta(track, plays = plays, genre = genre)
            }
        }

    @Test fun `recommends what has barely been played, towards the listener's taste`() {
        val s = suggest(library, now = 0, seed = 7)
        val discover = s.mixes.first { it.kind == MixKind.Discover }
        assertTrue(discover.songs.all { it.plays == 0L })
        assertEquals("B", discover.songs.first().track.artist)
        assertTrue(s.mixes.any { it.id == "daily:Folk" && it.number == 1 })
        assertEquals("B", s.albums.first().artist)
        assertTrue(s.albums.none { it.artist == "A" || it.artist == "D" })
        val because = suggest(library, now = 0, seed = 0).because!!
        assertEquals("A", because.artist)
        assertTrue(because.albums.all { it.artist == "B" })
    }

    @Test fun `the same day gives the same suggestions`() {
        assertEquals(suggest(library, 0, 7), suggest(library, 0, 7))
    }

    @Test fun `an empty library suggests nothing`() {
        assertEquals(Suggestions(), suggest(emptyList(), 0, 1))
    }
}
