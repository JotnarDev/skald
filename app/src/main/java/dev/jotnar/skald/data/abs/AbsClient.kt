package dev.jotnar.skald.data.abs

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.net.ConnectError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

data class AbsServerInfo(val version: String, val authMethods: List<String>, val initialized: Boolean)

/**
 * Tokens de Audiobookshelf. Desde 2.26 el login devuelve un access token corto (JWT) y un refresh token;
 * en servidores anteriores solo hay un token sin caducidad, que se guarda como [access] con [refresh] = null.
 */
@Serializable
data class AbsTokens(val access: String, val refresh: String?, val userId: String, val username: String)

/** Cliente de autenticación de Audiobookshelf (la biblioteca y las sesiones llegan en M4). */
class AbsClient(private val http: OkHttpClient, private val json: Json) {

    suspend fun status(base: HttpUrl): AbsServerInfo = withContext(Dispatchers.IO) {
        val o = send(Request.Builder().url(base.resolveAbs("status")).build()) { r ->
            if (!r.isSuccessful) throw ConnectError.NotThisServer(str(R.string.an_audiobookshelf_server))
            r.jsonBody()
        }
        if (o["app"]?.jsonPrimitive?.content != "audiobookshelf" && o["serverVersion"] == null)
            throw ConnectError.NotThisServer(str(R.string.an_audiobookshelf_server))
        AbsServerInfo(
            version = o["serverVersion"]?.jsonPrimitive?.content.orEmpty(),
            authMethods = o["authMethods"]?.jsonArray?.map { it.jsonPrimitive.content } ?: listOf("local"),
            initialized = o["isInit"]?.jsonPrimitive?.content != "false",
        )
    }

    suspend fun login(base: HttpUrl, username: String, password: String): AbsTokens = withContext(Dispatchers.IO) {
        val body = json.encodeToString(LoginBody.serializer(), LoginBody(username, password)).toRequestBody(JSON)
        val request = Request.Builder().url(base.resolveAbs("login")).post(body)
            .header("x-return-tokens", "true") // pide también el refresh token en la respuesta
            .build()
        send(request) { r -> tokensFrom(r, onUnauthorized = { ConnectError.WrongCredentials() }) }
    }

    /** Cambia el refresh token por un par nuevo (el viejo deja de valer). Devuelve null si ya no es válido. */
    suspend fun refresh(base: HttpUrl, refreshToken: String): AbsTokens? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(base.resolveAbs("auth/refresh"))
            .post(ByteArray(0).toRequestBody(null))
            .header("x-refresh-token", refreshToken)
            .build()
        try {
            send(request) { r -> tokensFrom(r, onUnauthorized = { ConnectError.WrongCredentials() }) }
        } catch (_: ConnectError.WrongCredentials) {
            null
        }
    }

    /** Cierra la sesión en el servidor para invalidar el refresh token. Sin errores: es un "mejor esfuerzo". */
    suspend fun logout(base: HttpUrl, refreshToken: String?) = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val b = Request.Builder().url(base.resolveAbs("logout")).post(ByteArray(0).toRequestBody(null))
            if (refreshToken != null) b.header("x-refresh-token", refreshToken)
            http.newCall(b.build()).execute().close()
        }
        Unit
    }

    private fun tokensFrom(r: Response, onUnauthorized: () -> ConnectError): AbsTokens {
        when (r.code) {
            401, 403 -> throw onUnauthorized()
            429 -> throw ConnectError.TooManyAttempts()
        }
        if (!r.isSuccessful) throw ConnectError.Server("HTTP ${r.code}")
        val user = r.jsonBody()["user"]?.jsonObject ?: throw ConnectError.NotThisServer(str(R.string.an_audiobookshelf_server))
        fun s(k: String) = user[k]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() && it != "null" }
        val access = s("accessToken") ?: s("token") ?: throw ConnectError.Server("no token in the response")
        return AbsTokens(access, s("refreshToken"), s("id").orEmpty(), s("username").orEmpty())
    }

    private fun <T> send(request: Request, block: (Response) -> T): T {
        val response = try {
            http.newCall(request).execute()
        } catch (e: IOException) {
            throw ConnectError.Unreachable(e)
        }
        return response.use(block)
    }

    private fun Response.jsonBody(): JsonObject =
        suspendRunCatching { json.parseToJsonElement(body.string()).jsonObject }
            .getOrElse { throw ConnectError.NotThisServer(str(R.string.an_audiobookshelf_server)) }

    @Serializable private data class LoginBody(val username: String, val password: String)

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
    }
}

/** base + "auth/refresh" respetando un posible subdirectorio (https://host/audiobookshelf/). */
fun HttpUrl.resolveAbs(path: String): HttpUrl =
    newBuilder().apply { path.split('/').forEach { addPathSegment(it) } }.build()
