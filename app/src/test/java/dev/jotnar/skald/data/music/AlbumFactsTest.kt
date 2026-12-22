package dev.jotnar.skald.data.music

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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AlbumFactsTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private lateinit var source: AlbumFactsSource

    @Before fun start() {
        server.start()
        source = AlbumFactsSource(OkHttpClient(), json, tmp.newFile("facts.json"), { listOf(server.url("/")) })
    }
    @After fun stop() = server.close()

    @Test fun waitsWhileEddaLooksItUpThenKeepsIt() = runTest {
        server.enqueue(MockResponse.Builder().code(202).body("""{"pending":true}""").build())
        server.enqueue(MockResponse.Builder().body("""{"fact":" Recorded in a lighthouse. ","about":"Album One is...","url":"https://en.wikipedia.org/wiki/A"}""").build())
        val f = source.fetch("srv:a1", "Artist A", "Album One")!!
        assertEquals("Recorded in a lighthouse.", f.fact)
        assertEquals("Album One is...", f.about)
        val asked = server.takeRequest().url
        assertEquals("/api/skald/album", asked.encodedPath)
        assertEquals("Album One", asked.queryParameter("album"))
        assertEquals(f, source.cached("srv:a1"))
    }

    @Test fun anOlderEddaMeansNothingToShow() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())
        assertTrue(source.fetch("srv:a2", "Artist A", "Album Two")!!.isEmpty)
    }

    @Test fun givesUpAfterTheLastWait() = runTest {
        repeat(2) { server.enqueue(MockResponse.Builder().code(202).build()) }
        assertNull(source.fetch("srv:a3", "Artist A", "Album Three", waits = listOf(1_000)))
        assertNull(source.cached("srv:a3"))
    }
}
