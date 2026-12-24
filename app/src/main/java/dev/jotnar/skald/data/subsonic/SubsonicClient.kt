package dev.jotnar.skald.data.subsonic

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.net.ConnectError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/** Qué servidor hay detrás de una dirección (sin credenciales). */
data class SubsonicServerInfo(
    val type: String,          // "navidrome", "gonic", "subsonic"…
    val version: String,
    val openSubsonic: Boolean,
    val extensions: Set<String>,
) {
    val supportsApiKey get() = "apiKeyAuthentication" in extensions
    val supportsFormPost get() = "formPost" in extensions
    val supportsSyncedLyrics get() = "songLyrics" in extensions
}

/** Cliente mínimo de la API Subsonic/OpenSubsonic (crecerá en M3 con el catálogo). */
class SubsonicClient(private val http: OkHttpClient, private val json: Json) {

    /** getOpenSubsonicExtensions no requiere credenciales en OpenSubsonic; en servidores antiguos falla pero
     *  la respuesta de error ya trae el tipo y la versión. */
    suspend fun probe(base: HttpUrl): SubsonicServerInfo = withContext(Dispatchers.IO) {
        val url = endpoint(base, "getOpenSubsonicExtensions").newBuilder().apply {
            COMMON.forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
        val r = execute(Request.Builder().url(url).build())
        val ok = r.str("status") == "ok"
        SubsonicServerInfo(
            type = r.str("type") ?: "subsonic",
            version = r.str("serverVersion") ?: r.str("version").orEmpty(),
            openSubsonic = r["openSubsonic"]?.jsonPrimitive?.booleanOrNull ?: false,
            extensions = if (!ok) emptySet() else r["openSubsonicExtensions"]?.jsonArray
                ?.mapNotNull { it.jsonObject.str("name") }?.toSet().orEmpty(),
        )
    }

    /** Llama a un método autenticado y devuelve "subsonic-response". Lanza [ConnectError] si falla. */
    suspend fun call(
        base: HttpUrl,
        auth: SubsonicAuth,
        method: String,
        params: List<Pair<String, String>> = emptyList(),
        formPost: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val all = SubsonicAuth.params(auth) + COMMON + params
        val request = if (formPost) {
            // Extensión formPost: las credenciales van en el cuerpo, nunca en la URL ni en los logs del servidor.
            val body = FormBody.Builder().apply { all.forEach { (k, v) -> add(k, v) } }.build()
            Request.Builder().url(endpoint(base, method)).post(body).build()
        } else {
            val url = endpoint(base, method).newBuilder().apply { all.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
            Request.Builder().url(url).build()
        }
        val r = execute(request)
        if (r.str("status") != "ok") throw mapError(r)
        r
    }

    suspend fun ping(base: HttpUrl, auth: SubsonicAuth, formPost: Boolean) {
        call(base, auth, "ping", formPost = formPost)
    }

    private fun endpoint(base: HttpUrl, method: String): HttpUrl =
        base.newBuilder().addPathSegment("rest").addPathSegment(method).build()

    private fun execute(request: Request): JsonObject {
        val body = try {
            http.newCall(request).execute().use { it.body.string() }
        } catch (e: IOException) {
            throw ConnectError.Unreachable(e)
        }
        return suspendRunCatching { json.parseToJsonElement(body).jsonObject["subsonic-response"]!!.jsonObject }
            .getOrElse { throw ConnectError.NotThisServer(str(R.string.a_subsonic_music_server)) }
    }

    private fun mapError(r: JsonObject): ConnectError {
        val e = r["error"]?.jsonObject
        val msg = e?.str("message") ?: str(R.string.unknown_error_2)
        return when (e?.get("code")?.jsonPrimitive?.intOrNull) {
            40 -> ConnectError.WrongCredentials()
            41 -> ConnectError.TokenAuthUnsupported()
            42 -> ConnectError.ApiKeyUnsupported()
            44 -> ConnectError.InvalidApiKey()
            else -> ConnectError.Server(msg)
        }
    }

    private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.content

    companion object {
        const val API_VERSION = "1.16.1"
        const val CLIENT = "Skald"
        private val COMMON = listOf("v" to API_VERSION, "c" to CLIENT, "f" to "json")
    }
}

/** Resultado de conectar: qué servidor es y si hay que usar la autenticación antigua. */
data class SubsonicConnection(val info: SubsonicServerInfo, val legacyAuth: Boolean)

/** Prueba una dirección y unas credenciales como lo haría la app al guardar la cuenta. */
class SubsonicConnector(private val client: SubsonicClient) {
    suspend fun connect(base: HttpUrl, username: String, secret: String, useApiKey: Boolean): SubsonicConnection {
        val info = client.probe(base)
        if (useApiKey) {
            if (!info.supportsApiKey) throw ConnectError.ApiKeyUnsupported()
            client.ping(base, SubsonicAuth.ApiKey(secret), info.supportsFormPost)
            return SubsonicConnection(info, legacyAuth = false)
        }
        return try {
            client.ping(base, SubsonicAuth.Password(username, secret), info.supportsFormPost)
            SubsonicConnection(info, legacyAuth = false)
        } catch (e: ConnectError.TokenAuthUnsupported) {
            client.ping(base, SubsonicAuth.Password(username, secret, legacy = true), info.supportsFormPost)
            SubsonicConnection(info, legacyAuth = true)
        }
    }
}
