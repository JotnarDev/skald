package dev.jotnar.skald.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EddaAuthTest {
    private val edda = MockWebServer().apply { start() }
    private val other = MockWebServer().apply { start() }

    @After fun close() { edda.close(); other.close() }

    private fun sent(server: MockWebServer, token: String, url: HttpUrl): String? {
        val http = OkHttpClient.Builder().addInterceptor(EddaAuth({ token }, { listOf(edda.url("/")) })).build()
        server.enqueue(MockResponse())
        http.newCall(Request.Builder().url(url).build()).execute().close()
        return server.takeRequest().headers["Authorization"]
    }

    @Test fun `the token goes only to Music Tags`() {
        assertEquals("Bearer abc", sent(edda, "abc", edda.url("/api/skald/genres")))
        assertNull(sent(other, "abc", other.url("/api/skald/genres"))) // same host, another port
        assertNull(sent(edda, "", edda.url("/api/skald/genres")))
    }

    @Test fun `only LAN and VPN addresses are private`() {
        for (h in listOf("192.168.1.10", "10.0.0.2", "172.20.1.1", "100.101.2.3", "nas", "nas.local", "box.tail1.ts.net", "fd7a::1"))
            assertTrue(h, EddaAuth.isPrivateHost(h))
        for (h in listOf("music.example.com", "8.8.8.8", "172.32.0.1", "100.128.0.1", "2a01::1"))
            assertFalse(h, EddaAuth.isPrivateHost(h))
    }
}
