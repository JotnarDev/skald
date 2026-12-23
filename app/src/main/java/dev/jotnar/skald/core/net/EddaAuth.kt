package dev.jotnar.skald.core.net

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Añade el token de Music Tags (Edda), de solo lectura, a las peticiones a sus direcciones y a ninguna otra.
 * Sirve para lo que se lee de /api/skald/ y para sus imágenes (logos y portadas de género).
 */
class EddaAuth(private val token: () -> String, private val trusted: () -> List<HttpUrl>) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val value = token()
        if (value.isEmpty() || request.method != "GET" || trusted().none { it.covers(request.url) }) return chain.proceed(request)
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $value").build())
    }

    private fun HttpUrl.covers(url: HttpUrl) =
        scheme == url.scheme && host == url.host && port == url.port && url.encodedPath.startsWith(encodedPath.trimEnd('/') + "/")

    companion object {
        /** LAN o VPN (Tailscale): solo ahí se manda el token a una dirección que el usuario no escribió. */
        fun isPrivateHost(host: String): Boolean {
            val h = host.lowercase()
            if (':' in h) return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80")
            val ip = h.split('.').mapNotNull { it.toIntOrNull() }
            if (ip.size == 4 && h.all { it.isDigit() || it == '.' }) {
                val (a, b) = ip
                return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                    (a == 100 && b in 64..127) || (a == 169 && b == 254)
            }
            return '.' !in h || listOf(".local", ".lan", ".home.arpa", ".internal", ".ts.net").any { h.endsWith(it) }
        }
    }
}
