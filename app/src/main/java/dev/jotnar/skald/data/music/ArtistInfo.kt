package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.net.ServerUrl
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Lo que el usuario escribe en Music Tags (su editor de etiquetas en el servidor) para un artista:
 * resumen, años, país y si tiene logo. Vacío = no se muestra.
 */
@Serializable
data class ArtistInfo(
    val summary: String = "",
    val started: String = "",
    val ended: String = "",
    val active: Boolean = false,
    val country: String = "",
    val type: String = "",
    /** Géneros separados por comas ("Melodic death metal, Viking metal"). */
    val genre: String = "",
    /** URL completa del logo en Music Tags (null: no hay; se prueba TheAudioDB). */
    val logoUrl: String? = null,
) {
    val hasFacts get() = summary.isNotBlank() || started.isNotBlank() || ended.isNotBlank() || active || country.isNotBlank() || genre.isNotBlank()

    /** Los géneros uno a uno, sin repetidos. */
    val genres: List<String> get() = genre.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

    /** "Québec · since 2019 · active" para la píldora de la cabecera. */
    val line: String
        get() = listOfNotNull(
            country.takeIf { it.isNotBlank() },
            when {
                started.isNotBlank() && ended.isNotBlank() -> "$started – $ended"
                started.isNotBlank() -> "since $started"
                ended.isNotBlank() -> "until $ended"
                else -> null
            },
            if (active) "active" else null,
        ).joinToString(" · ")
}

/**
 * Lee la información de artista de Music Tags. Solo lectura: Skald nunca escribe ahí. La dirección es
 * la de Ajustes o, si está vacía, el mismo servidor que Navidrome en el puerto 4541 (prueba la
 * dirección en uso, la de casa y la de fuera, y recuerda la que respondió). Se guarda lo leído para
 * verlo sin conexión.
 */
class ArtistInfoSource(
    raw: OkHttpClient,
    private val json: Json,
    private val file: File,
    /** Direcciones posibles de Music Tags, en orden (la de Ajustes primero). */
    private val candidates: suspend () -> List<HttpUrl>,
) {
    private val http = raw.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private var cache: MutableMap<String, ArtistInfo>? = null
    private val serializer = MapSerializer(String.serializer(), ArtistInfo.serializer())
    @Volatile private var working: HttpUrl? = null

    /** Lo guardado de la última vez (para pintar al instante, también sin conexión). */
    suspend fun cached(name: String, mbid: String?): ArtistInfo? = withContext(Dispatchers.IO) {
        lock.withLock { load()[key(name, mbid)] }
    }

    /** Pregunta a Music Tags. null = no se pudo llegar (se queda lo guardado). */
    suspend fun fetch(name: String, mbid: String?): ArtistInfo? = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext null
        val bases = (listOfNotNull(working) + candidates()).distinct()
        for (base in bases) {
            val url = base.newBuilder().addPathSegments("api/skald/artist")
                .addQueryParameter("name", name).apply { if (mbid != null) addQueryParameter("mbid", mbid) }.build()
            val info = suspendRunCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    when {
                        r.code == 404 -> ArtistInfo()
                        !r.isSuccessful -> null
                        else -> {
                            val dto = json.decodeFromString(Dto.serializer(), r.body.string())
                            dto.toInfo(base)
                        }
                    }
                }
            }.getOrNull() ?: continue
            working = base
            lock.withLock {
                load()[key(name, mbid)] = info
                suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, cache!!)) }
            }
            return@withContext info
        }
        null
    }

    @Serializable
    private data class Dto(
        val summary: String = "", val started: String = "", val ended: String = "", val active: Boolean = false,
        val country: String = "", val type: String = "", val genre: String = "", val logoUrl: String? = null,
    ) {
        fun toInfo(base: HttpUrl) = ArtistInfo(
            summary.trim(), started, ended, active, country.trim(), type.trim(), genre.trim(),
            logoUrl?.let { base.resolve(it)?.toString() },
        )
    }

    private fun load(): MutableMap<String, ArtistInfo> = cache ?: suspendRunCatching {
        json.decodeFromString(serializer, file.readText()).toMutableMap()
    }.getOrDefault(mutableMapOf()).also { cache = it }

    private fun key(name: String, mbid: String?) = mbid ?: ("n:" + name.lowercase())

    companion object {
        const val PORT = 4541

        /** Dirección escrita en Ajustes → URL (añade http:// y el puerto 4541 si faltan). */
        fun parse(text: String): HttpUrl? {
            val t = text.trim().trimEnd('/')
            if (t.isEmpty()) return null
            val withScheme = if ("://" in t) t else "http://$t"
            val u = withScheme.toHttpUrlOrNull() ?: return null
            val hasPort = Regex("^[a-z]+://[^/]+:\\d+").containsMatchIn(withScheme)
            return if (hasPort) u else u.newBuilder().port(PORT).build()
        }

        /**
         * Mismo equipo que Navidrome, puerto 4541. Si Navidrome va por HTTPS se prueba antes así, y por http solo
         * se sigue en la red de casa o la VPN: nunca en claro por internet.
         */
        fun sameHost(u: HttpUrl): List<HttpUrl> {
            fun at(scheme: String) = HttpUrl.Builder().scheme(scheme).host(u.host).port(PORT).build()
            return if (!u.isHttps) listOf(at("http"))
            else listOfNotNull(at("https"), at("http").takeIf { ServerUrl.isPrivateHost(u.host) })
        }
    }
}
