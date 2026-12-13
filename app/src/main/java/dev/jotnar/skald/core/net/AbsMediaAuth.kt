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
class AbsMediaAuth(private val current: () -> Pair<Set<String>, AbsAuth>?) : Interceptor, Authenticator {
    private fun authFor(request: Request): AbsAuth? {
        // Las dos direcciones del servidor (casa y fuera): la renovación del token llega ya con la de uso.
        val (hosts, auth) = current() ?: return null
        return auth.takeIf { request.url.host + ":" + request.url.port in hosts }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val auth = authFor(chain.request()) ?: return chain.proceed(chain.request())
        return auth.intercept(chain)
    }

    override fun authenticate(route: Route?, response: Response): Request? =
        authFor(response.request)?.authenticate(route, response)
}
