package dev.jotnar.skald.data.music

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistInfoTest {
    @Test fun parseAddsSchemeAndPort() {
        assertEquals("http://192.168.1.10:4541/", ArtistInfoSource.parse("192.168.1.10")!!.toString())
        assertEquals("http://192.168.1.10:8080/", ArtistInfoSource.parse("192.168.1.10:8080/")!!.toString())
        assertEquals("https://tags.example.com/", ArtistInfoSource.parse("https://tags.example.com:443")!!.toString())
        assertNull(ArtistInfoSource.parse("  "))
    }

    @Test fun sameHostUsesPort4541AndTriesHttpsFirst() {
        fun of(url: String) = ArtistInfoSource.sameHost(url.toHttpUrl()).map { it.toString() }
        assertEquals(listOf("https://100.64.0.1:4541/", "http://100.64.0.1:4541/"), of("https://100.64.0.1:4533/rest/"))
    }

    @Test fun lineAndFacts() {
        assertEquals("Québec, Canada · since 2019 · active", ArtistInfo(started = "2019", active = true, country = "Québec, Canada").line)
        assertEquals("1998 – 2011", ArtistInfo(started = "1998", ended = "2011").line)
        assertFalse(ArtistInfo(logoUrl = "http://x/logo").hasFacts)
        assertTrue(ArtistInfo(summary = "Hi").hasFacts)
        assertTrue(ArtistInfo(genre = "Metal").hasFacts)
        assertEquals(listOf("Melodic death metal", "Viking metal"), ArtistInfo(genre = "Melodic death metal, Viking metal; viking metal,").genres)
    }
}
