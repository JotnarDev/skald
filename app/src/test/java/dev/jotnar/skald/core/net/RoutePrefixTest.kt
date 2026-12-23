package dev.jotnar.skald.core.net

import dev.jotnar.skald.data.music.ArtistInfoSource
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePrefixTest {
    private fun under(url: String, base: String) = ServerRoutes.isUnder(url.toHttpUrl(), base.toHttpUrl())

    @Test fun wholeSegmentsOnly() {
        assertTrue(under("http://nas/navidrome/rest/ping", "http://nas/navidrome"))
        assertTrue(under("http://nas/rest/ping", "http://nas"))
        assertFalse(under("http://nas/navidrome2/rest/ping", "http://nas/navidrome"))
        assertFalse(under("http://nas:81/rest/ping", "http://nas"))
        assertFalse(under("https://nas/rest/ping", "http://nas"))
    }

    @Test fun musicTagsNeverInClearOverTheInternet() {
        fun of(url: String) = ArtistInfoSource.sameHost(url.toHttpUrl()).map { it.toString() }
        assertEquals(listOf("https://music.example.com:4541/"), of("https://music.example.com"))
        assertEquals(listOf("https://nas.local:4541/", "http://nas.local:4541/"), of("https://nas.local"))
        assertEquals(listOf("http://192.168.1.10:4541/"), of("http://192.168.1.10:4533"))
    }
}
