package dev.jotnar.skald.data.music

import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GenreCardsTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }

    @Test fun keyMatchesEdda() {
        assertEquals("hiphop", GenreLook.key("Hip-Hop"))
        assertEquals("hiphop", GenreLook.key("hip hop"))
        assertEquals("musicaandina", GenreLook.key("Música Andina"))
        assertEquals("melodicdeathmetal", GenreLook.key("Melodic Death Metal"))
    }

    @Test fun autoColourIsTheSameAsEdda() {
        // In Edda (Python): zlib.crc32(b"rock") % 14 == 12 and zlib.crc32(b"jazz") % 14 == 10
        assertEquals(GenreLook.palette[12], GenreLook.autoColour("rock"))
        assertEquals(GenreLook.palette[10], GenreLook.autoColour("jazz"))
        assertEquals(0xFFC8322BL, GenreLook.argb("#C8322B"))
        assertEquals(0xFF5B5F75L, GenreLook.argb("nope"))
    }

    @Test fun parsesEddaAndResolvesUrls() {
        val body = """{"genres":[{"name":"Metal","key":"metal","spellings":["Metal"],"albums":109,"colour":"#5C1D1A",
            "coverUrl":"/api/cover?file=Iron%20Maiden/x.mp3&size=300&v=1","coverAlbum":{"album":"x"},"imageUrl":null},
            {"name":"Jazz","key":"jazz","colour":"","coverUrl":null,"imageUrl":"/api/genres/image?key=jazz&v=2"}]}"""
        val cards = GenreCardSource.parse(json, body, "http://100.64.0.1:4541/".toHttpUrl())
        assertEquals("http://100.64.0.1:4541/api/cover?file=Iron%20Maiden/x.mp3&size=300&v=1", cards[0].coverUrl)
        assertNull(cards[0].imageUrl)
        assertEquals(GenreLook.autoColour("jazz"), cards[1].colour)
        assertEquals("http://100.64.0.1:4541/api/genres/image?key=jazz&v=2", cards[1].imageUrl)
    }

    @Test fun cardForUsesEddaOrFallsBack() {
        val cards = mapOf("hiphop" to GenreCard("Hip-Hop", "hiphop", "#123456", "http://x/c"))
        assertEquals("#123456", GenreLook.cardFor("hip hop", cards).colour)
        assertEquals("hip hop", GenreLook.cardFor("hip hop", cards).name)
        val other = GenreLook.cardFor("Polka", cards)
        assertEquals(GenreLook.autoColour("polka"), other.colour)
        assertNull(other.coverUrl)
    }
}
