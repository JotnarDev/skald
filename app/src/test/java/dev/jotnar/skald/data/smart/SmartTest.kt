package dev.jotnar.skald.data.smart

import dev.jotnar.skald.data.music.SongMeta
import dev.jotnar.skald.data.music.Track
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val now = 1_800_000_000_000L
    private val day = 86_400_000L
    private fun song(id: String, starred: Boolean = false, rating: Int = 0, plays: Long = 0, lastDaysAgo: Int? = null, addedDaysAgo: Int? = null, year: Int? = null, genre: String? = null, artist: String = "A") =
        SongMeta(Track("srv:$id", id, artist, null, "Album", null, 1000, null, null, null, "http://x/$id"),
            starred, rating, plays, lastDaysAgo?.let { now - it * day }, addedDaysAgo?.let { now - it * day }, year, genre)

    private val library = listOf(
        song("old-fav", starred = true, plays = 10, lastDaysAgo = 200, year = 1994, genre = "Rock"),
        song("fresh-fav", starred = true, plays = 30, lastDaysAgo = 2, year = 2020, genre = "Pop"),
        song("never", plays = 0, addedDaysAgo = 5, year = 2024, genre = "rock"),
        song("top", rating = 5, plays = 8, lastDaysAgo = 10, year = 1999, artist = "The Band"),
        song("good", rating = 4, plays = 3, lastDaysAgo = 40, year = 1990),
    )
    private fun ids(l: SmartList) = Smart.evaluate(l, library, now, seed = 1).map { it.title }

    @Test fun startersPickTheRightSongs() {
        val (forgotten, never, top, added, onRepeat) = Smart.starters
        assertEquals(listOf("old-fav"), ids(forgotten))
        assertEquals(listOf("never"), ids(never))
        assertEquals(listOf("top", "good"), ids(top))
        assertEquals(listOf("never"), ids(added))
        assertEquals(listOf("fresh-fav", "top"), ids(onRepeat))
    }

    @Test fun yearsGenreArtistAndLimit() {
        assertEquals(listOf("good", "old-fav", "top"), ids(SmartList(name = "90s", rules = listOf(SmartRule.Years(1990, 1999)), sort = SmartSort.Year, limit = null)))
        assertEquals(setOf("old-fav", "never"), ids(SmartList(name = "g", rules = listOf(SmartRule.Genre(setOf("Rock"))), limit = null)).toSet())
        assertEquals(listOf("top"), ids(SmartList(name = "a", rules = listOf(SmartRule.Artist("band")))))
        assertEquals(listOf("fresh-fav", "old-fav"), ids(SmartList(name = "most", sort = SmartSort.MostPlayed, limit = 2)))
        assertEquals(5, ids(SmartList(name = "all", limit = null)).size)
    }

    @Test fun rulesSurviveJson() {
        val json = Json { ignoreUnknownKeys = true }
        val state = SmartState(Smart.starters + SmartList(name = "x", rules = listOf(SmartRule.Unrated, SmartRule.Genre(setOf("Jazz")), SmartRule.Years(to = 1980))))
        assertEquals(state, json.decodeFromString(SmartState.serializer(), json.encodeToString(SmartState.serializer(), state)))
    }

    @Test fun describesRules() {
        assertEquals("Not played for 3 months", Smart.describe(SmartRule.NotPlayedFor(90)))
        assertEquals("Never played", Smart.describe(SmartRule.PlaysAtMost(0)))
        assertEquals("From 1990–1999", Smart.describe(SmartRule.Years(1990, 1999)))
    }
}
