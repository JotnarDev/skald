package dev.jotnar.skald.core.net

import dev.jotnar.skald.data.abs.AbsAuth
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Portadas y audio de Audiobookshelf: añade el Bearer solo a las peticiones dirigidas al servidor
 * conectado (nunca a otros dominios) y renueva el token si caduca a mitad de un libro.
 */
class AbsMediaAuth(private val current: () -> Pair<String, AbsAuth>?) : Interceptor, Authenticator {
    private fun authFor(request: Request): AbsAuth? {
        val (hostPort, auth) = current() ?: return null
        return auth.takeIf { request.url.host + ":" + request.url.port == hostPort }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val auth = authFor(chain.request()) ?: return chain.proceed(chain.request())
        return auth.intercept(chain)
    }

    override fun authenticate(route: Route?, response: Response): Request? =
        authFor(response.request)?.authenticate(route, response)
}
