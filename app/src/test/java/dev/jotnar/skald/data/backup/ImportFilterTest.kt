package dev.jotnar.skald.data.backup

import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.music.Track
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Una copia puede venir de cualquiera. */
class ImportFilterTest {
    private val server = "http://nas.example.com:4533".toHttpUrl()

    @Test fun onlyKnownSettingsOfTheRightType() {
        val values = mapOf("pure_black" to true, "crossfade_sec" to 6, "book_speed:x" to 1.5f, "device_id" to "a", "made_up" to 1, "cache_mb" to "lots")
        assertEquals(setOf("pure_black", "crossfade_sec", "book_speed:x"), importableSettings(values, listOf(server)).keys)
    }

    @Test fun eddaAddressOnlyAtHome() {
        fun accepted(url: String) = "tagger_url" in importableSettings(mapOf("tagger_url" to url), listOf(server))
        assertEquals(true, accepted("http://192.168.1.10:4541"))
        assertEquals(true, accepted("nas.example.com"))
        assertEquals(false, accepted("https://evil.example.org"))
    }

    private fun track(uri: String, cover: String? = null) = Track(id = uri, title = "", artist = "", artistId = null, album = "",
        albumId = null, durationMs = 0, trackNo = null, disc = null, cover = cover, uri = uri, gain = null)

    @Test fun queueKeepsOnlyYourMusic() {
        val mine = "http://nas.example.com:4533/rest/stream?id=1"
        val queue = LastMusic(
            listOf(track("http://evil.example.org/rest/stream?id=1"), track("http://nas.example.com:4533/rest/deletePlaylist?id=1"),
                track(mine, cover = "http://evil.example.org/x.png"), track("content://media/external/audio/media/3")),
            index = 2, positionMs = 500, at = 1,
        ).onlyFrom(listOf(server))!!
        assertEquals(listOf(mine, "content://media/external/audio/media/3"), queue.tracks.map { it.uri })
        assertEquals(0, queue.index)
        assertEquals(500, queue.positionMs)
        assertNull(queue.tracks[0].cover)
    }

    @Test fun nothingLeftMeansNoQueue() {
        assertNull(LastMusic(listOf(track("http://evil.example.org/a.mp3")), 0, 0, 0).onlyFrom(listOf(server)))
    }
}
