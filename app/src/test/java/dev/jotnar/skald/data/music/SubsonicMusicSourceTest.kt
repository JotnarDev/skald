package dev.jotnar.skald.data.music

import dev.jotnar.skald.data.sources.MusicServerAccount
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SubsonicMusicSourceTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private lateinit var source: SubsonicMusicSource

    @Before fun start() {
        server.start()
        val account = MusicServerAccount("srv-1", server.url("/").toString(), "joe", false, false, "navidrome", "0.65.0", setOf("formPost", "songLyrics"))
        source = SubsonicMusicSource(SubsonicClient(OkHttpClient(), json), json, account, SubsonicAuth.Password("joe", "sesame"))
    }
    @After fun stop() = server.close()

    private fun respond(body: String) = server.enqueue(MockResponse.Builder().body("""{"subsonic-response":{"status":"ok",$body}}""").build())

    @Test fun albumTracksAreSortedAndPrefixed() = runTest {
        respond(""""album":{"id":"a1","name":"Glasshouse","artist":"Aurora","artistId":"r1","coverArt":"al-a1","songCount":2,"duration":400,"year":2018,
            "song":[{"id":"s2","title":"Two","track":2,"discNumber":1,"duration":200,"albumId":"a1","artistId":"r1","coverArt":"al-a1"},
                    {"id":"s1","title":"One","track":1,"discNumber":1,"duration":200,"albumId":"a1","artistId":"r1","coverArt":"al-a1","year":null}]}""")
        val d = source.album("a1")!!
        assertEquals(listOf("srv:s1", "srv:s2"), d.tracks.map { it.id })
        assertEquals("srv:r1", d.album.artistId)
        assertEquals(200_000L, d.tracks[0].durationMs)
        val stream = d.tracks[0].uri.toHttpUrl()
        assertEquals("/rest/stream", stream.encodedPath)
        assertNull("no credentials stored in the URI", stream.queryParameter("t"))
        assertEquals("al-a1", d.album.cover!!.toHttpUrl().queryParameter("id"))
    }

    @Test fun authorizeSignsOnlyThisServer() {
        val signed = source.authorize(source.streamUrl("s1").toHttpUrl())!!
        assertEquals("joe", signed.queryParameter("u"))
        assertNotNull(signed.queryParameter("t")); assertNotNull(signed.queryParameter("s"))
        assertNull(source.authorize("https://lastfm.example/img.jpg".toHttpUrl()))
        assertNull("already signed", source.authorize(signed))
    }

    @Test fun syncedLyricsArePreferred() = runTest {
        respond(""""lyricsList":{"structuredLyrics":[{"synced":false,"line":[{"value":"plain"}]},{"synced":true,"line":[{"start":0,"value":"a"},{"start":2500,"value":"b"}]}]}""")
        val l = source.lyrics("s1")!!
        assertTrue(l.synced); assertEquals(2500L, l.lines[1].startMs)
    }

    @Test fun artistFallsBackToAlbumCoverWhenNoImage() = runTest {
        respond(""""artist":{"id":"r1","name":"Kestrel","albumCount":1,"album":[{"id":"a1","name":"Low Tide","coverArt":"al-a1","year":2020}]}""")
        respond(""""artistInfo2":{"largeImageUrl":"","similarArtist":[]}""")
        respond(""""topSongs":{}""")
        val d = source.artist("r1")!!
        assertEquals("al-a1", d.image!!.toHttpUrl().queryParameter("id"))
        assertFalse(d.albums.isEmpty())
        assertTrue(d.topTracks.isEmpty())
    }

    @Test fun searchMapsAllKinds() = runTest {
        respond(""""searchResult3":{"artist":[{"id":"r1","name":"Aurora Lane","albumCount":2}],
            "album":[{"id":"a1","name":"Glasshouse","artist":"Aurora Lane","songCount":3,"duration":600}],
            "song":[{"id":"s1","title":"Lanterns","artist":"Aurora Lane","album":"Glasshouse","albumId":"a1","duration":180}]}""")
        val r = source.search("aurora")
        assertEquals(listOf("srv:r1"), r.artists.map { it.id })
        assertEquals(listOf("srv:a1"), r.albums.map { it.id })
        assertEquals("srv:a1", r.tracks.single().albumId)
        val req = server.takeRequest()
        val body = req.body?.utf8().orEmpty() + req.url.query.orEmpty()
        assertTrue(body.contains("query=aurora"))
    }

    @Test fun matchingIgnoresCaseAndAccents() {
        assertTrue("Canción del Mar".matches("cancion"))
        assertTrue("Björk".matches("BJORK"))
        assertFalse("Paper Moons".matches("tide"))
    }

    @Test fun playlistsKnowWhichAreEditable() = runTest {
        respond(""""playlists":{"playlist":[{"id":"p1","name":"Mine","owner":"JOE","songCount":3,"duration":600,"coverArt":"pl-p1"},
            {"id":"p2","name":"Theirs","owner":"admin","songCount":1,"duration":200}]}""")
        val l = source.playlists()
        assertEquals(listOf("srv:p1", "srv:p2"), l.map { it.id })
        assertTrue("owner match ignores case", l[0].editable)
        assertFalse(l[1].editable)
        assertEquals("pl-p2", l[1].cover!!.toHttpUrl().queryParameter("id")) // sin coverArt: Navidrome la sirve como "pl-<id>"
    }

    @Test fun playlistKeepsOrderAndRepeats() = runTest {
        respond(""""playlist":{"id":"p1","name":"Mine","owner":"joe","songCount":3,"duration":600,
            "entry":[{"id":"s2","title":"Two","duration":200},{"id":"s1","title":"One","duration":200},{"id":"s2","title":"Two","duration":200}]}""")
        val d = source.playlist("p1")!!
        assertEquals(listOf("srv:s2", "srv:s1", "srv:s2"), d.tracks.map { it.id })
    }

    @Test fun playlistEditsSendTheRightParameters() = runTest {
        respond(""""playlist":{"id":"p9","name":"New"}""")
        assertEquals("p9", source.createPlaylist("New", listOf("s1", "s2")))
        val create = server.takeRequest().body!!.utf8()
        assertTrue(create, "name=New" in create && "songId=s1" in create && "songId=s2" in create)

        respond(""""ok":true""")
        source.updatePlaylist("p9", name = "Renamed", add = listOf("s3"), removeIndexes = listOf(0))
        val update = server.takeRequest()
        assertEquals("/rest/updatePlaylist", update.url.encodedPath)
        val ub = update.body!!.utf8()
        assertTrue(ub, "playlistId=p9" in ub && "name=Renamed" in ub && "songIdToAdd=s3" in ub && "songIndexToRemove=0" in ub)

        respond(""""playlist":{"id":"p9","name":"Renamed"}""")
        source.replacePlaylistSongs("p9", listOf("s3", "s1"))
        val rb = server.takeRequest().body!!.utf8()
        assertTrue(rb, rb.indexOf("songId=s3") in 0 until rb.indexOf("songId=s1") && "playlistId=p9" in rb)

        respond(""""ok":true""")
        source.deletePlaylist("p9")
        val del = server.takeRequest()
        assertEquals("/rest/deletePlaylist", del.url.encodedPath)
        assertTrue("credentials in the body, not the URL", del.url.queryParameter("t") == null)
    }

    /** Listas inteligentes: search3 vacío página a página, con reproducciones, fechas y estrellas. */
    @Test fun allSongsPagesThroughTheLibrary() = runTest {
        respond(""""searchResult3":{"song":[
            {"id":"s1","title":"One","playCount":7,"played":"2026-11-01T10:00:00Z","created":"2024-01-02T03:04:05.678Z","userRating":4,"starred":"2025-01-01T00:00:00Z","year":1994,"genre":"Rock"},
            {"id":"s2","title":"Two"}]}""")
        respond(""""searchResult3":{"song":[{"id":"s3","title":"Three","year":0}]}""")
        val all = source.allSongs(page = 2)
        assertEquals(listOf("srv:s1", "srv:s2", "srv:s3"), all.map { it.track.id })
        val one = all[0]
        assertEquals(7L, one.plays); assertEquals(4, one.rating); assertTrue(one.starred); assertEquals("Rock", one.genre)
        assertEquals(java.time.Instant.parse("2026-11-01T10:00:00Z").toEpochMilli(), one.lastPlayed)
        assertNotNull(one.added)
        assertNull(all[1].lastPlayed); assertEquals(0L, all[1].plays); assertNull(all[2].year)
        val first = server.takeRequest().body!!.utf8().split('&')
        assertTrue(first.toString(), "query=" in first && "songOffset=0" in first)
        assertTrue("songOffset=2" in server.takeRequest().body!!.utf8().split('&'))
    }

    @Test fun setRatingSendsStars() = runTest {
        respond(""""x":1""")
        source.setRating("s1", 9)
        val body = server.takeRequest().body!!.utf8()
        assertTrue(body, "rating=5" in body && "id=s1" in body)
    }
}
