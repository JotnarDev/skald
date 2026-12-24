package dev.jotnar.skald.data.abs

import dev.jotnar.skald.core.net.ConnectError
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AbsTest {
    init { dev.jotnar.skald.l10n.L10n.texts = dev.jotnar.skald.l10n.TestTexts() }

    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = AbsClient(OkHttpClient(), json)

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun respond(body: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun user(access: String?, refresh: String?, legacy: String = "legacy") =
        """{"user":{"id":"u1","username":"joe","token":"$legacy"${access?.let { ""","accessToken":"$it"""" } ?: ""}${refresh?.let { ""","refreshToken":"$it"""" } ?: ""}}}"""

    @Test fun status() = runTest {
        respond("""{"app":"audiobookshelf","serverVersion":"2.38.0","isInit":true,"authMethods":["local"]}""")
        val s = client.status(server.url("/"))
        assertEquals("2.38.0", s.version); assertEquals(listOf("local"), s.authMethods)
    }

    @Test fun statusRejectsOtherServers() = runTest {
        respond("""{"hello":"world"}""")
        try { client.status(server.url("/")); error("should fail") } catch (_: ConnectError.NotThisServer) {}
    }

    @Test fun loginAsksForRefreshToken() = runTest {
        respond(user("acc1", "ref1"))
        val t = client.login(server.url("/abs"), "joe", "pw")
        assertEquals(AbsTokens("acc1", "ref1", "u1", "joe"), t)
        val r = server.takeRequest()
        assertEquals("/abs/login", r.url.encodedPath)
        assertEquals("true", r.headers["x-return-tokens"])
        assertTrue(r.body!!.utf8().contains("\"username\":\"joe\""))
    }

    @Test fun oldServersFallBackToLegacyToken() = runTest {
        respond(user(null, null, legacy = "old"))
        assertEquals(AbsTokens("old", null, "u1", "joe"), client.login(server.url("/"), "joe", "pw"))
    }

    @Test fun loginErrors() = runTest {
        respond("Unauthorized", 401)
        try { client.login(server.url("/"), "joe", "bad"); error("should fail") } catch (_: ConnectError.WrongCredentials) {}
        respond("Too many requests", 429)
        try { client.login(server.url("/"), "joe", "bad"); error("should fail") } catch (_: ConnectError.TooManyAttempts) {}
    }

    @Test fun refreshSendsHeaderAndHandlesExpiry() = runTest {
        respond(user("acc2", "ref2"))
        assertEquals("acc2", client.refresh(server.url("/"), "ref1")?.access)
        assertEquals("ref1", server.takeRequest().headers["x-refresh-token"])
        respond("", 401)
        assertNull(client.refresh(server.url("/"), "dead"))
    }

    @Test fun authenticatorRefreshesOnceAndRetries() {
        val store = object : AbsTokenStore {
            var t: AbsTokens? = AbsTokens("old", "ref1", "u1", "joe")
            override suspend fun load() = t
            override suspend fun save(tokens: AbsTokens) { t = tokens }
        }
        val base = server.url("/")
        val auth = AbsAuth({ r -> client.refresh(base, r) }, store)
        val http = OkHttpClient.Builder().addInterceptor(auth).authenticator(auth).build()
        respond("expired", 401)          // petición con el token viejo
        respond(user("new", "ref2"))     // /auth/refresh
        respond("""{"ok":true}""")       // reintento
        val res = http.newCall(Request.Builder().url(server.url("/api/me")).build()).execute()
        assertEquals(200, res.code); res.close()
        assertEquals("Bearer old", server.takeRequest().headers["Authorization"])
        assertEquals("/auth/refresh", server.takeRequest().url.encodedPath)
        assertEquals("Bearer new", server.takeRequest().headers["Authorization"])
        assertEquals(AbsTokens("new", "ref2", "u1", "joe"), store.t)
    }

    /** Si el servidor rechaza el refresh token, se avisa de volver a entrar; y se quita cuando responde otra vez. */
    @Test fun rejectedRefreshAsksToSignInAgain() {
        val store = object : AbsTokenStore {
            var t: AbsTokens? = AbsTokens("old", "ref1", "u1", "joe")
            override suspend fun load() = t
            override suspend fun save(tokens: AbsTokens) { t = tokens }
        }
        var signedOut: Boolean? = null
        val base = server.url("/")
        val auth = AbsAuth({ r -> client.refresh(base, r) }, store) { signedOut = it }
        val http = OkHttpClient.Builder().addInterceptor(auth).authenticator(auth).build()
        respond("expired", 401)   // petición
        respond("nope", 401)      // /auth/refresh rechazado
        http.newCall(Request.Builder().url(server.url("/api/me")).build()).execute().close()
        assertEquals(true, signedOut)
        store.t = AbsTokens("fresh", "ref9", "u1", "joe") // volvió a entrar
        respond("""{"ok":true}""")
        http.newCall(Request.Builder().url(server.url("/api/me")).build()).execute().close()
        assertEquals(false, signedOut)
    }
}
