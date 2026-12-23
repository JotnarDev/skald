package dev.jotnar.skald.data.abs

import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/** Dónde viven los tokens de una cuenta (CredentialStore en la app, memoria en los tests). */
interface AbsTokenStore {
    suspend fun load(): AbsTokens?
    suspend fun save(tokens: AbsTokens)
}

/**
 * Añade "Authorization: Bearer" a cada petición y, si el servidor responde 401 porque el access token
 * caducó, lo renueva una sola vez con el refresh token (aunque fallen varias peticiones a la vez) y repite.
 */
class AbsAuth(
    private val refresher: suspend (refreshToken: String) -> AbsTokens?,
    private val store: AbsTokenStore,
    /** true: el servidor ya no acepta la sesión y hay que volver a entrar; false: vuelve a responder. */
    private val onSignedOut: (Boolean) -> Unit = {},
) : Interceptor, Authenticator {
    private val mutex = Mutex()
    /** Tras un refresco fallido (p. ej. 429) no se reintenta durante un minuto: cada portada lo pediría otra vez. */
    @Volatile private var coolUntil = 0L
    @Volatile private var lastError: Exception? = null

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { store.load()?.access }
        val request = chain.request()
        if (token == null || request.header("Authorization") != null) return chain.proceed(request)
        return chain.proceed(request.withBearer(token)).also { if (it.code != 401) onSignedOut(false) }
    }

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) return null // ya se reintentó una vez
        val failed = response.request.header("Authorization")?.removePrefix("Bearer ")
        val fresh = runBlocking {
            mutex.withLock {
                val current = store.load() ?: return@withLock null
                // Otra petición ya renovó el token mientras esperábamos.
                if (current.access != failed) return@withLock current.access
                // Token de servidores antiguos (sin refresh): si lo rechaza, solo queda volver a entrar.
                val refresh = current.refresh ?: return@withLock null.also { onSignedOut(true) }
                if (System.currentTimeMillis() < coolUntil) lastError?.let { throw it } ?: return@withLock null
                try {
                    refresher(refresh)?.also { store.save(it) }?.access.also {
                        if (it == null) {
                            onSignedOut(true)
                            coolUntil = System.currentTimeMillis() + COOLDOWN_MS
                            suspendRunCatching { android.util.Log.w("Skald", "Audiobookshelf: the server rejected the refresh token; sign in again") }
                        }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    lastError = e
                    suspendRunCatching { android.util.Log.w("Skald", "Audiobookshelf: token refresh failed (${e.javaClass.simpleName})") }
                    coolUntil = System.currentTimeMillis() + COOLDOWN_MS
                    throw e
                }
            }
        } ?: return null
        return response.request.withBearer(fresh)
    }

    private fun Request.withBearer(token: String) = newBuilder().header("Authorization", "Bearer $token").build()

    private companion object { const val COOLDOWN_MS = 60_000L }
}
