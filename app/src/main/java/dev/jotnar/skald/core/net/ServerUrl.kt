package dev.jotnar.skald.core.net

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Normaliza la dirección que escribe el usuario y decide si conectar por HTTP merece un aviso. */
object ServerUrl {

    /** "192.168.1.10:4533/" → http://192.168.1.10:4533/ . Devuelve null si no es una URL http(s) válida. */
    fun normalize(input: String): HttpUrl? {
        var s = input.trim()
        if (!s.contains("://")) s = "http://$s"
        s = s.trimEnd('/')
        if (s.substringAfter("://").isEmpty()) return null
        val url = s.toHttpUrlOrNull() ?: return null
        return url.takeIf { it.scheme == "http" || it.scheme == "https" }
    }

    /** HTTP sin cifrar hacia algo que no es red local ni Tailscale: la app pide confirmación. */
    fun needsCleartextWarning(url: HttpUrl): Boolean = !url.isHttps && !isPrivateHost(url.host)

    fun isPrivateHost(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        if (h == "localhost") return true
        if (PRIVATE_SUFFIXES.any { h.endsWith(it) }) return true
        if (!h.contains('.') && !h.contains(':')) return true // nombre corto de la red local, p. ej. "nas"
        ipv4(h)?.let { (a, b) ->
            return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127) // 100.64/10: CGNAT, usado por Tailscale
        }
        if (h.contains(':')) { // IPv6 (OkHttp lo da sin corchetes)
            return h == "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80") ||
                h.startsWith("fd7a:115c:a1e0") // rango de Tailscale
        }
        return false
    }

    private val PRIVATE_SUFFIXES = listOf(".local", ".lan", ".home", ".home.arpa", ".internal", ".ts.net")

    private fun ipv4(h: String): Pair<Int, Int>? {
        val p = h.split('.')
        if (p.size != 4) return null
        val n = p.map { it.toIntOrNull() ?: return null }
        if (n.any { it !in 0..255 }) return null
        return n[0] to n[1]
    }
}
