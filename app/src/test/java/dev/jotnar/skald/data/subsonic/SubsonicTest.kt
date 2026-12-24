package dev.jotnar.skald.data.subsonic

import dev.jotnar.skald.core.net.ConnectError
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SubsonicTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val server = MockWebServer()
    private val client = SubsonicClient(OkHttpClient(), Json { ignoreUnknownKeys = true })

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun respond(body: String) = server.enqueue(MockResponse.Builder().body("""{"subsonic-response":$body}""").build())

    private val navidrome = """{"status":"ok","version":"1.16.1","type":"navidrome","serverVersion":"0.65.0","openSubsonic":true,
        "openSubsonicExtensions":[{"name":"formPost","versions":[1]},{"name":"songLyrics","versions":[1]},{"name":"apiKeyAuthentication","versions":[1]}]}"""
    private val ok = """{"status":"ok","version":"1.16.1"}"""

    @Test fun tokenMatchesSubsonicDocs() {
        // Ejemplo de la documentación de Subsonic: contraseña "sesame", salt "c19b2d".
        assertEquals("26719a1196d2a940705a59634eb18eab", SubsonicAuth.md5Hex("sesame" + "c19b2d"))
        val p = SubsonicAuth.params(SubsonicAuth.Password("joe", "sesame"), salt = "c19b2d").toMap()
        assertEquals("26719a1196d2a940705a59634eb18eab", p["t"])
        assertNull(p["p"])
        assertEquals("enc:736573616d65", SubsonicAuth.params(SubsonicAuth.Password("joe", "sesame", legacy = true)).toMap()["p"])
    }

    @Test fun connectWithFormPostKeepsCredentialsOutOfTheUrl() = runTest {
        respond(navidrome); respond(ok)
        val c = SubsonicConnector(client).connect(server.url("/"), "joe", "sesame", useApiKey = false)
        assertEquals("navidrome", c.info.type)
        assertTrue(c.info.supportsFormPost && c.info.supportsApiKey && c.info.supportsSyncedLyrics)
        assertFalse(c.legacyAuth)
        val probe = server.takeRequest()
        assertEquals("/rest/getOpenSubsonicExtensions", probe.url.encodedPath)
        val ping = server.takeRequest()
        assertEquals("POST", ping.method)
        assertEquals("/rest/ping", ping.url.encodedPath)
        assertNull(ping.url.queryParameter("t"))
        val body = ping.body!!.utf8()
        assertTrue(body.contains("u=joe") && body.contains("t=") && body.contains("s=") && !body.contains("sesame"))
    }

    @Test fun keepsSubdirectory() = runTest {
        respond(navidrome); respond(ok)
        SubsonicConnector(client).connect(server.url("/navidrome"), "joe", "x", useApiKey = false)
        assertEquals("/navidrome/rest/getOpenSubsonicExtensions", server.takeRequest().url.encodedPath)
    }

    @Test fun wrongPassword() = runTest {
        respond(navidrome); respond("""{"status":"failed","error":{"code":40,"message":"Wrong username or password"}}""")
        try {
            SubsonicConnector(client).connect(server.url("/"), "joe", "bad", useApiKey = false); error("should fail")
        } catch (_: ConnectError.WrongCredentials) {}
    }

    @Test fun fallsBackToLegacyAuthWhenTokensUnsupported() = runTest {
        // Servidor antiguo sin OpenSubsonic: la sonda falla pero dice qué es; luego GET con token → 41 → enc:.
        respond("""{"status":"failed","version":"1.15.0","error":{"code":0,"message":"unknown"}}""")
        respond("""{"status":"failed","error":{"code":41,"message":"Token auth not supported"}}""")
        respond(ok)
        val c = SubsonicConnector(client).connect(server.url("/"), "joe", "sesame", useApiKey = false)
        assertTrue(c.legacyAuth)
        assertEquals(emptySet<String>(), c.info.extensions)
        server.takeRequest()
        assertEquals("GET", server.takeRequest().method)
        assertEquals("enc:736573616d65", server.takeRequest().url.queryParameter("p"))
    }

    @Test fun apiKeyNeedsTheExtension() = runTest {
        respond("""{"status":"ok","type":"gonic","serverVersion":"0.16","openSubsonic":true,"openSubsonicExtensions":[]}""")
        try {
            SubsonicConnector(client).connect(server.url("/"), "", "key", useApiKey = true); error("should fail")
        } catch (_: ConnectError.ApiKeyUnsupported) {}
    }

    @Test fun notASubsonicServer() = runTest {
        server.enqueue(MockResponse.Builder().body("<html>router login</html>").build())
        try {
            client.probe(server.url("/")); error("should fail")
        } catch (_: ConnectError.NotThisServer) {}
    }
}
