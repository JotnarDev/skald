package dev.jotnar.skald.data.abs

import dev.jotnar.skald.data.sources.AbsAccount
import dev.jotnar.skald.playback.locate
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AbsLibraryTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private lateinit var lib: AbsLibrary

    @Before fun start() {
        server.start()
        lib = AbsLibrary(AbsAccount("abs-1", server.url("/abs/").toString(), "joe", "u1", "2.38.0"), OkHttpClient(), json, ADeviceInfo("device-1", clientVersion = "test", manufacturer = "Test", model = "Phone", sdkVersion = 36))
    }
    @After fun stop() = server.close()

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test fun itemsArePagedUntilTotal() = runTest {
        val page0 = (0 until 200).joinToString(",") { """{"id":"b$it","media":{"metadata":{"title":"T$it"}}}""" }
        respond("""{"results":[$page0],"total":201}""")
        respond("""{"results":[{"id":"b200","media":{"metadata":{"title":"Last","authorName":"A"},"duration":3600.5}}],"total":201}""")
        val items = lib.items("lib1")
        assertEquals(201, items.size)
        assertEquals("/abs/api/libraries/lib1/items", server.takeRequest().url.encodedPath)
        assertEquals("1", server.takeRequest().url.queryParameter("page"))
    }

    @Test fun sessionMapsTracksToAbsoluteUrls() = runTest {
        respond("""{"id":"s1","libraryItemId":"b1","mediaType":"book","displayTitle":"Book","displayAuthor":"Ann","duration":60.0,"currentTime":25.0,
            "chapters":[{"id":0,"start":0,"end":30,"title":"One"},{"id":1,"start":30,"end":60,"title":"Two"}],
            "audioTracks":[{"index":2,"startOffset":20.0,"duration":40.0,"contentUrl":"/api/items/b1/file/22"},{"index":1,"startOffset":0.0,"duration":20.0,"contentUrl":"/api/items/b1/file/11"}]}""")
        val s = lib.toSession(lib.startSession("b1", null)!!, lib.coverUrl("b1"))
        val req = server.takeRequest()
        assertEquals("/abs/api/items/b1/play", req.url.encodedPath)
        val body = req.body!!.utf8()
        assertTrue(body.contains("\"deviceId\":\"device-1\"") && body.contains("\"forceDirectPlay\":true"))
        assertEquals(listOf(1, 2), s.tracks.map { it.index })
        assertTrue(s.tracks[1].url, s.tracks[1].url.endsWith("/abs/api/items/b1/file/22"))
        // 25 s del libro = 5 s dentro del segundo archivo
        assertEquals(1 to 5_000L, s.locate(25.0))
        assertEquals(0 to 0L, s.locate(0.0))
        assertEquals(2, s.chapters.size)
    }

    @Test fun bookmarksAreFilteredSortedAndAddressedByTime() = runTest {
        respond("""{"mediaProgress":[],"bookmarks":[
            {"libraryItemId":"b1","title":"Later","time":125,"createdAt":2},
            {"libraryItemId":"other","title":"No","time":1,"createdAt":1},
            {"libraryItemId":"b1","title":"Earlier","time":10.5,"createdAt":3}]}""")
        val list = lib.bookmarks("b1")
        assertEquals(listOf("Later", "Earlier"), list.map { it.title })
        assertEquals("/abs/api/me", server.takeRequest().url.encodedPath)

        respond("{}")
        lib.renameBookmark("b1", 125.0, "New note")
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/abs/api/me/item/b1/bookmark", patch.url.encodedPath)
        assertEquals("""{"time":125,"title":"New note"}""", patch.body!!.utf8())

        respond("{}")
        lib.deleteBookmark("b1", 125.0)
        val del = server.takeRequest()
        assertEquals("DELETE", del.method)
        assertEquals("/abs/api/me/item/b1/bookmark/125", del.url.encodedPath)

        respond("{}")
        lib.deleteBookmark("b1", 10.5)
        assertEquals("/abs/api/me/item/b1/bookmark/10.5", server.takeRequest().url.encodedPath)
    }

    @Test fun contentPathKeepsOrAddsSubdirectory() {
        val base = server.url("/abs/")
        assertTrue(base.withContentPath("/api/items/b1/file/1").encodedPath == "/abs/api/items/b1/file/1")
        assertTrue(base.withContentPath("/abs/api/items/b1/file/1").encodedPath == "/abs/api/items/b1/file/1")
        assertEquals("/api/items/b1/file/1", server.url("/").withContentPath("/api/items/b1/file/1?token=x").encodedPath)
    }

    @Test fun episodeSessionUsesEpisodePath() = runTest {
        respond("""{"id":"s2","libraryItemId":"p1","episodeId":"e1","mediaType":"podcast","duration":10,"audioTracks":[]}""")
        lib.startSession("p1", "e1")
        assertEquals("/abs/api/items/p1/play/e1", server.takeRequest().url.encodedPath)
    }

    @Test fun syncSendsPositionAndListenedTime() = runTest {
        respond("")
        lib.sync("s1", 125.5, 15.0, 3600.0)
        val r = server.takeRequest()
        assertEquals("/abs/api/session/s1/sync", r.url.encodedPath)
        val b = r.body!!.utf8()
        assertTrue(b.contains("\"currentTime\":125.5") && b.contains("\"timeListened\":15.0") && b.contains("\"duration\":3600.0"))
    }

    @Test fun progressIsKeyedByItemAndEpisode() = runTest {
        respond("""{"mediaProgress":[{"libraryItemId":"b1","progress":0.5,"currentTime":30},{"libraryItemId":"p1","episodeId":"e1","isFinished":true,"progress":1}]}""")
        val p = lib.progress()
        assertEquals(0.5, p["b1"]!!.fraction, 0.0)
        assertTrue(p["p1/e1"]!!.finished)
    }

    @Test fun newestEpisodesComeFromPersonalizedShelf() = runTest {
        respond("""[{"id":"continue-listening","type":"episode","entities":[]},
            {"id":"newest-episodes","type":"episode","entities":[{"id":"p1","libraryId":"lp","mediaType":"podcast",
              "media":{"metadata":{"title":"Pod"},"numEpisodes":3},
              "recentEpisode":{"id":"e9","libraryItemId":"p1","title":"Fresh","publishedAt":5,"audioFile":{"duration":61.5}}}]}]""")
        val items = lib.newestEpisodes(listOf(ALibrary("lp", "Podcasts", "podcast"), ALibrary("lb", "Books", "book")))
        assertEquals("/abs/api/libraries/lp/personalized", server.takeRequest().url.encodedPath)
        assertEquals(1, server.requestCount)
        val e = lib.toInProgress(items.single(), emptyMap()).episode!!
        assertEquals("Fresh", e.title)
        assertEquals(61.5, e.durationSec, 0.0)
    }

    @Test fun progressPatchForEpisode() = runTest {
        respond("")
        lib.patchProgress("p1", "e1", 30.0, 60.0)
        val r = server.takeRequest()
        assertEquals("PATCH", r.method)
        assertEquals("/abs/api/me/progress/p1/e1", r.url.encodedPath)
        assertTrue(r.body!!.utf8().contains("\"progress\":0.5"))
    }

    @Test fun searchReadsBooksAndPodcasts() = runTest {
        respond("""{"book":[{"libraryItem":{"id":"b1","mediaType":"book","media":{"metadata":{"title":"Salt Road","authorName":"Ann"}}},"matchKey":"title","matchText":"Salt Road"}],
            "podcast":[{"libraryItem":{"id":"p1","mediaType":"podcast","media":{"metadata":{"title":"Salty Talk"}}}}],"authors":[],"series":[]}""")
        val items = lib.search("lb", "salt")
        assertEquals(listOf("b1", "p1"), items.map { it.id })
        val r = server.takeRequest()
        assertEquals("/abs/api/libraries/lb/search", r.url.encodedPath)
        assertEquals("salt", r.url.queryParameter("q"))
    }

    @Test fun seriesKeepsTheServersBookOrder() = runTest {
        respond("""{"results":[{"id":"s1","name":"Discworld","books":[{"id":"three","media":{}},{"id":"eight","media":{}}]}],"total":1}""")
        val s = lib.series("lb").single()
        assertEquals("Discworld", s.name)
        assertEquals(listOf("three", "eight"), s.books.map { it.id })
        assertEquals("/abs/api/libraries/lb/series", server.takeRequest().url.encodedPath)
    }

    @Test fun localSessionMatchesServerUrls() = runTest {
        // La descarga se arma desde la ficha; sus URLs deben ser las mismas que da el servidor al reproducir.
        respond("""{"id":"b1","mediaType":"book","media":{"metadata":{"title":"Book","authorName":"Ann"},"duration":60,
            "chapters":[{"id":0,"start":0,"end":60,"title":"All"}],
            "tracks":[{"index":2,"startOffset":30,"duration":30,"contentUrl":"/api/items/b1/file/22"},{"index":1,"startOffset":0,"duration":30,"contentUrl":"/api/items/b1/file/11"}]}}""")
        respond("""{"id":"s1","libraryItemId":"b1","mediaType":"book","duration":60,"currentTime":0,
            "audioTracks":[{"index":1,"startOffset":0,"duration":30,"contentUrl":"/api/items/b1/file/11"},{"index":2,"startOffset":30,"duration":30,"contentUrl":"/api/items/b1/file/22"}]}""")
        val local = lib.toLocalSession(lib.item("b1")!!, null, startSec = 12.0)!!
        val remote = lib.toSession(lib.startSession("b1", null)!!, lib.coverUrl("b1"))
        assertEquals(remote.tracks.map { it.url }, local.tracks.map { it.url })
        assertEquals("local:b1:-", local.id)
        assertEquals(12.0, local.startSec, 0.0)
        assertEquals(1, local.chapters.size)
    }

    @Test fun localEpisodeSession() = runTest {
        respond("""{"id":"p1","mediaType":"podcast","media":{"metadata":{"title":"Pod"},
            "episodes":[{"id":"e1","title":"One","duration":90,"audioTrack":{"index":1,"duration":90,"contentUrl":"/api/items/p1/file/7"}}]}}""")
        val s = lib.toLocalSession(lib.item("p1")!!, "e1")!!
        assertTrue(s.isPodcast)
        assertTrue(s.tracks.single().url.endsWith("/abs/api/items/p1/file/7"))
        assertEquals("Pod", s.author)
    }

    @Test fun missingItemIsNull() = runTest {
        respond("Not found", 404)
        assertNull(lib.item("nope"))
    }

    @Test fun podcastEpisodesNewestFirstAndHtmlStripped() = runTest {
        respond("""{"id":"p1","mediaType":"podcast","media":{"metadata":{"title":"Pod","author":"Host","description":"<p>Hello &amp; welcome</p>"},
            "episodes":[{"id":"e1","title":"Old","publishedAt":1000,"duration":60},{"id":"e2","title":"New","publishedAt":2000,"audioTrack":{"duration":90}}]}}""")
        val d = lib.toPodcastDetail(lib.item("p1")!!, emptyMap())
        assertEquals(listOf("e2", "e1"), d.episodes.map { it.id })
        assertEquals(90.0, d.episodes[0].durationSec, 0.0)
        assertEquals("Hello & welcome", d.description)
    }
}
