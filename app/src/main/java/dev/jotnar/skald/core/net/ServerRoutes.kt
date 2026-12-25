package dev.jotnar.skald.core.net

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import dev.jotnar.skald.core.suspendRunCatching
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import dev.jotnar.skald.data.sources.AddressMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import okhttp3.ConnectionPool
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Cuál de las dos direcciones de un servidor. */
enum class Which { Home, Away }

/** Resultado de llamar a una dirección: si respondió y cuánto tardó. */
data class Probe(val ok: Boolean, val ms: Long)

/**
 * Cómo se llega ahora a un servidor. [home] es la dirección principal (la que guardan las URLs de
 * portadas, colas y descargas); [using] dice si las peticiones van ahí o a [away].
 */
data class Route(
    val home: HttpUrl,
    val away: HttpUrl?,
    val mode: AddressMode,
    val using: Which = Which.Home,
    val homeProbe: Probe? = null,
    val awayProbe: Probe? = null,
    val checking: Boolean = false,
) {
    val active: HttpUrl get() = if (using == Which.Away && away != null) away else home
}

/**
 * Un usuario, dos direcciones: la de casa (red local) y la de fuera (p. ej. Tailscale). Prueba las
 * dos al arrancar, al cambiar de red y cuando una petición no llega, y reescribe cada petición
 * dirigida a la dirección de casa hacia la que esté en uso. Todo lo demás de la app (cachés,
 * descargas, colas, portadas) sigue usando la de casa, así que nada se duplica al cambiar.
 *
 * Debe ir como el último interceptor de aplicación: la autenticación ve la URL de casa.
 */
class ServerRoutes(raw: OkHttpClient, private val scope: CoroutineScope) : Interceptor {
    private val probeHttp = raw.newBuilder()
        .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PROBE_TIMEOUT_MS + 500, TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        // Conexión nueva en cada prueba: una reutilizada puede estar cerrada por el servidor (Audiobookshelf
        // cierra las inactivas a los 5 s) y daría "no responde" sin serlo; además mide la red de ahora.
        .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        .build()

    private val _routes = MutableStateFlow<Map<String, Route>>(emptyMap())
    /** Por id de cuenta. */
    val routes: StateFlow<Map<String, Route>> = _routes.asStateFlow()

    private val locks = mutableMapOf<String, Mutex>()
    private val lastCheck = mutableMapOf<String, Long>()
    private var pending: Job? = null

    /** Registra (o quita, con [home] null) las direcciones de una cuenta y las comprueba. */
    fun set(id: String, home: String?, away: String?, mode: AddressMode) {
        val h = home?.toHttpUrlOrNull()
        if (h == null) { _routes.update { it - id }; return }
        val a = away?.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()?.takeIf { it != h }
        val old = _routes.value[id]
        val same = old != null && old.home == h && old.away == a
        val next = if (same) old.copy(mode = mode) else Route(h, a, mode)
        _routes.update { it + (id to next.copy(using = choose(mode, next.homeProbe?.ok, next.awayProbe?.ok, a != null, next.using))) }
        if (!same) scope.launch { check(id) }
    }

    /**
     * Prueba las dos direcciones de una cuenta a la vez y se queda con la que toca. Con [since], no
     * repite si otra comprobación terminó después (varias peticiones fallidas a la vez → una sola).
     */
    suspend fun check(id: String, since: Long = 0) {
        val lock = synchronized(locks) { locks.getOrPut(id) { Mutex() } }
        lock.withLock {
            if (since > 0 && synchronized(lastCheck) { (lastCheck[id] ?: 0) > since }) return
            val r = _routes.value[id] ?: return
            _routes.update { m -> m[id]?.let { m + (id to it.copy(checking = true)) } ?: m }
            val (hp, ap) = coroutineScope {
                val h = async { probe(r.home) }
                val a = r.away?.let { async { probe(it) } }
                val home = h.await()
                // Si la de casa responde ya está decidido: no se espera a la de fuera, que en casa
                // puede tardar en fallar.
                if (home.ok) _routes.update { m ->
                    val cur = m[id]?.takeIf { it.home == r.home && it.away == r.away } ?: return@update m
                    m + (id to cur.copy(homeProbe = home, using = choose(cur.mode, true, cur.awayProbe?.ok, cur.away != null, cur.using)))
                }
                home to a?.await()
            }
            synchronized(lastCheck) { lastCheck[id] = System.currentTimeMillis() }
            _routes.update { m ->
                val cur = m[id] ?: return@update m
                if (cur.home != r.home || cur.away != r.away) return@update m // cambió mientras tanto
                m + (id to cur.copy(homeProbe = hp, awayProbe = ap, checking = false, using = choose(cur.mode, hp.ok, ap?.ok, cur.away != null, cur.using)))
            }
        }
    }

    fun checkAll() { scope.launch { _routes.value.keys.forEach { launch { check(it) } } } }

    /** Llama a la raíz de [base]: cualquier respuesta HTTP vale (no inicia sesión ni cambia nada). */
    suspend fun probe(base: HttpUrl): Probe = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        val ok = suspendRunCatching { probeHttp.newCall(Request.Builder().url(base).header("User-Agent", "Skald").build()).execute().close() }.isSuccess
        Probe(ok, (System.nanoTime() - start) / 1_000_000)
    }

    /** Hosts (host:puerto) de las dos direcciones de una cuenta, para las comprobaciones de autenticación. */
    fun hostsOf(home: HttpUrl): Set<String> {
        val r = _routes.value.values.firstOrNull { it.home == home }
        return setOfNotNull(home.hostPort(), r?.away?.hostPort())
    }

    /** Vuelve a comprobar cuando cambia la red (Wi-Fi ↔ datos, VPN encendida o apagada). */
    fun watchNetwork(context: Context) {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = soon()
            override fun onLost(network: Network) = soon()
        })
    }

    private fun soon() {
        pending?.cancel()
        pending = scope.launch { delay(NETWORK_SETTLE_MS); _routes.value.keys.forEach { launch { check(it) } } }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val (id, found) = routeFor(request.url) ?: return chain.proceed(request)
        val route = settled(id, found)
        val started = System.currentTimeMillis()
        try {
            return chain.proceed(rewrite(request, route))
        } catch (e: IOException) {
            // No llegó: si la otra dirección responde, se cambia y se repite una vez.
            if (route.mode != AddressMode.Auto || route.away == null || chain.call().isCanceled()) throw e
            runBlocking { check(id, since = started) }
            val now = _routes.value[id] ?: throw e
            if (now.using == route.using) throw e
            return chain.proceed(rewrite(request, now))
        }
    }

    /**
     * Recién abierta la app aún no se sabe cuál responde. Sin esperar, fuera de casa las primeras
     * peticiones iban a la de casa y se quedaban colgadas hasta agotar la conexión (10 s).
     */
    private fun settled(id: String, route: Route): Route {
        if (route.mode != AddressMode.Auto || route.away == null || route.homeProbe != null) return route
        runBlocking { withTimeoutOrNull(PROBE_TIMEOUT_MS + 1_000) { _routes.first { it[id]?.homeProbe != null } } }
        return _routes.value[id] ?: route
    }

    private fun routeFor(url: HttpUrl): Pair<String, Route>? {
        return _routes.value.entries.firstOrNull { isUnder(url, it.value.home) }?.toPair()
    }

    private fun rewrite(request: Request, route: Route): Request {
        if (route.using == Which.Home || route.away == null) return request
        val url = (route.away.toString() + request.url.toString().removePrefix(route.home.toString())).toHttpUrlOrNull() ?: return request
        return request.newBuilder().url(url).build()
    }

    companion object {
        const val PROBE_TIMEOUT_MS = 2_500L
        private const val NETWORK_SETTLE_MS = 600L

        /**
         * Automático: la de casa si respondió; si no, la de fuera si respondió; si ninguna, se queda
         * como estaba. Con un modo fijo, siempre esa (si existe la de fuera).
         */
        fun choose(mode: AddressMode, homeOk: Boolean?, awayOk: Boolean?, hasAway: Boolean, current: Which): Which = when {
            !hasAway -> Which.Home
            mode == AddressMode.Home -> Which.Home
            mode == AddressMode.Away -> Which.Away
            homeOk == true -> Which.Home
            awayOk == true -> Which.Away
            homeOk == null && awayOk == null -> current
            else -> current
        }

        fun HttpUrl.hostPort() = "$host:$port"

        /** [url] cuelga de [base]: mismo servidor y por segmentos enteros (/navidrome no incluye /navidrome2). */
        fun isUnder(url: HttpUrl, base: HttpUrl): Boolean {
            val prefix = base.pathSegments.dropLastWhile { it.isEmpty() }
            return url.scheme == base.scheme && url.host == base.host && url.port == base.port &&
                url.pathSegments.size >= prefix.size && url.pathSegments.subList(0, prefix.size) == prefix
        }
    }
}
