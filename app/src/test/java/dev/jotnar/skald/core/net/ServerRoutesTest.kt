package dev.jotnar.skald.core.net

import dev.jotnar.skald.data.sources.AddressMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ServerRoutesTest {
    private val home = MockWebServer()
    private val away = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var routes: ServerRoutes
    private lateinit var client: OkHttpClient

    private fun answer(name: String) = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest) = MockResponse.Builder().body(name).build()
    }

    @Before fun start() {
        home.dispatcher = answer("home"); away.dispatcher = answer("away")
        home.start(); away.start()
        val raw = OkHttpClient()
        routes = ServerRoutes(raw, scope)
        client = raw.newBuilder().addInterceptor(routes).build()
    }

    @After fun stop() { scope.cancel(); home.close(); away.close() }

    private fun get(path: String) = client.newCall(Request.Builder().url(home.url(path)).build()).execute().use { it.body.string() }

    private fun setUp(mode: AddressMode = AddressMode.Auto) = runBlocking {
        routes.set("srv", home.url("/").toString(), away.url("/").toString(), mode)
        routes.check("srv")
    }

    @Test fun chooseFollowsModeAndReachability() {
        assertEquals(Which.Home, ServerRoutes.choose(AddressMode.Auto, homeOk = true, awayOk = true, hasAway = true, current = Which.Away))
        assertEquals(Which.Away, ServerRoutes.choose(AddressMode.Auto, homeOk = false, awayOk = true, hasAway = true, current = Which.Home))
        assertEquals(Which.Home, ServerRoutes.choose(AddressMode.Auto, homeOk = false, awayOk = false, hasAway = true, current = Which.Home))
        assertEquals(Which.Away, ServerRoutes.choose(AddressMode.Away, homeOk = true, awayOk = false, hasAway = true, current = Which.Home))
        assertEquals(Which.Home, ServerRoutes.choose(AddressMode.Away, homeOk = true, awayOk = true, hasAway = false, current = Which.Away))
    }

    @Test fun bothUpUsesHome() {
        setUp()
        assertEquals("home", get("/rest/ping.view"))
    }

    @Test fun homeDownGoesAwayKeepingPathAndQuery() {
        home.close()
        setUp()
        assertEquals(Which.Away, routes.routes.value["srv"]!!.using)
        assertEquals("away", get("/rest/stream?id=42"))
        // El servidor de prueba puede registrar la petición un instante después de responder: se espera
        // hasta 1 s a la del stream en vez de leer lo que haya en ese momento (fallaba a veces).
        val stream = generateSequence { away.takeRequest(1, java.util.concurrent.TimeUnit.SECONDS) }
            .firstOrNull { it.target.startsWith("/rest/stream") }
        assertEquals("/rest/stream?id=42", stream?.target)
    }

    @Test fun failedRequestSwitchesAndRetriesOnce() {
        setUp()
        assertEquals(Which.Home, routes.routes.value["srv"]!!.using)
        home.close() // se sale de casa a mitad de uso
        assertEquals("away", get("/rest/getAlbum?id=1"))
        assertEquals(Which.Away, routes.routes.value["srv"]!!.using)
    }

    /** Milisegundos que tarda la primera petición nada más abrir, sin haber probado aún las direcciones. */
    private fun firstRequest(homeUrl: String, awayUrl: String, expected: String): Long {
        val start = System.nanoTime()
        routes.set("srv", homeUrl, awayUrl, AddressMode.Auto)
        val r = client.newCall(Request.Builder().url(homeUrl + "rest/ping.view").build()).execute().use { it.body.string() }
        assertEquals(expected, r)
        return (System.nanoTime() - start) / 1_000_000
    }

    @Test fun firstRequestAwayFromHomeDoesNotHangOnTheHomeAddress() {
        // Como una IP de casa vista desde fuera: nunca contesta.
        java.net.ServerSocket(0).use { silent ->
            val ms = firstRequest("http://127.0.0.1:${silent.localPort}/", away.url("/").toString(), "away")
            println("primera petición fuera de casa: $ms ms")
            assertTrue("tardó $ms ms", ms < 4_500)
        }
    }

    @Test fun firstRequestAtHomeDoesNotWaitForTheAwayAddress() {
        java.net.ServerSocket(0).use { silent ->
            val ms = firstRequest(home.url("/").toString(), "http://127.0.0.1:${silent.localPort}/", "home")
            println("primera petición en casa: $ms ms")
            assertTrue("tardó $ms ms", ms < 1_500)
        }
    }

    @Test fun pinnedAwayIgnoresHome() {
        setUp(AddressMode.Away)
        assertEquals("away", get("/x"))
    }

    @Test fun otherHostsAreUntouched() {
        setUp()
        home.close()
        val r = client.newCall(Request.Builder().url(away.url("/other")).build()).execute().use { it.body.string() }
        assertEquals("away", r)
    }
}
