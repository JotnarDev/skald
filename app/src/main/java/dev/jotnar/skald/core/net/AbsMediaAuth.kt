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
 *
 * Solo para leer portadas y audio: una URL que llegue de fuera (cola, copia importada) no lleva el token a
 * ninguna otra parte de la API. La API la usa [dev.jotnar.skald.data.abs.AbsClient], que pone el suyo.
 */
class AbsMediaAuth(private val current: () -> Pair<Set<String>, AbsAuth>?) : Interceptor, Authenticator {
    private fun authFor(request: Request): AbsAuth? {
        // Las dos direcciones del servidor (casa y fuera): la renovación del token llega ya con la de uso.
        if (!isMediaRequest(request)) return null
        val (hosts, auth) = current() ?: return null
        return auth.takeIf { request.url.host + ":" + request.url.port in hosts }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val auth = authFor(chain.request()) ?: return chain.proceed(chain.request())
        return auth.intercept(chain)
    }

    override fun authenticate(route: Route?, response: Response): Request? =
        authFor(response.request)?.authenticate(route, response)

    companion object {
        /**
         * GET o HEAD de una portada o de un archivo de audio, también con el servidor en una subcarpeta:
         * /api/items/<id>/cover, /api/items/<id>/file/…, /public/session/…, /hls/… y /s/item/… (antiguos).
         */
        fun isMediaRequest(request: Request): Boolean {
            if (request.method != "GET" && request.method != "HEAD") return false
            val s = request.url.pathSegments
            return s.indices.any { i ->
                when (s[i]) {
                    "api" -> s.getOrNull(i + 1) == "items" &&
                        ((s.getOrNull(i + 3) == "cover" && s.size == i + 4) || (s.getOrNull(i + 3) == "file" && s.size > i + 4))
                    "public" -> s.getOrNull(i + 1) == "session" && s.size > i + 2
                    "hls" -> s.size > i + 1
                    "s" -> s.getOrNull(i + 1) == "item" && s.size > i + 2
                    else -> false
                }
            }
        }
    }
}
