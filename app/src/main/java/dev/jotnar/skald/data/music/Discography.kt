package dev.jotnar.skald.data.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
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
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * La discografía de un artista según MusicBrainz, cruzada con la biblioteca por Music Tags en el
 * servidor (/api/skald/discography). Skald nunca habla con MusicBrainz: solo lee lo que Music Tags ya
 * preparó.
 */
@Serializable
data class Discography(
    val musicbrainzUrl: String = "",
    val complete: Boolean = false,
    /** Por tipo (studio, ep, single, live, compilation, other): tengo / hay. */
    val summary: Map<String, Count> = emptyMap(),
    val groups: List<ReleaseGroup> = emptyList(),
) {
    @Serializable
    data class Count(val have: Int = 0, val total: Int = 0)

    val studio: Count get() = summary["studio"] ?: Count()

    /** Estudio y EP que no están en la biblioteca (sin los que aún no han salido), por fecha. */
    val missing: List<ReleaseGroup>
        get() = groups.filter { it.have == null && !it.upcoming && (it.kind == "studio" || it.kind == "ep") }.sortedBy { it.sortKey }

    /** Lo anunciado que aún no ha salido (y no está en la biblioteca). */
    val upcoming: List<ReleaseGroup> get() = groups.filter { it.upcoming && it.have == null }.sortedBy { it.sortKey }

    /** "Studio 12/13", "EPs 0/4"… solo los tipos que existen. */
    val progress: List<Pair<String, Count>>
        get() = KINDS.mapNotNull { (k, label) -> summary[k]?.takeIf { it.total > 0 }?.let { label to it } }

    companion object {
        val KINDS get() = listOf("studio" to str(R.string.studio), "ep" to str(R.string.eps), "single" to str(R.string.singles), "live" to str(R.string.live), "compilation" to str(R.string.compilations), "other" to str(R.string.other))
    }
}

@Serializable
data class ReleaseGroup(
    val id: String,
    val title: String = "",
    val year: String = "",
    val date: String = "",
    val kind: String = "other",
    val type: String = "",
    val secondary: List<String> = emptyList(),
    val upcoming: Boolean = false,
    val coverUrl: String? = null,
    val have: Have? = null,
) {
    @Serializable
    data class Have(val title: String = "", val folder: String = "")

    val sortKey get() = date.ifBlank { year }.ifBlank { "9999" }

    /** "Album", "EP", "Live album"… para "1998 · Album". */
    val kindLabel: String
        get() = when (kind) {
            "studio" -> str(R.string.album)
            "ep" -> "EP"
            "single" -> str(R.string.single)
            "live" -> str(R.string.live_album)
            "compilation" -> str(R.string.compilation)
            else -> (secondary.firstOrNull() ?: type).ifBlank { str(R.string.release) }
        }

    val musicbrainzUrl get() = "https://musicbrainz.org/release-group/$id"

    /** Portada grande para la hoja (la de 250 px sirve para la lista). */
    val bigCoverUrl get() = coverUrl?.replace("front-250", "front-500")
}

/**
 * Lee /api/skald/discography de Music Tags, con la misma dirección que la información del artista
 * (Ajustes o el servidor de Navidrome en el 4541, casa o fuera). Se guarda en disco para verlo sin
 * conexión. Si no se puede (sin red, 503 de MusicBrainz ocupado…), queda lo guardado y no se avisa.
 */
class DiscographySource(
    raw: OkHttpClient,
    private val json: Json,
    private val file: File,
    private val candidates: suspend () -> List<HttpUrl>,
) {
    // La primera vez por artista Music Tags pregunta a MusicBrainz (0,5–2 s): margen de sobra.
    private val http = raw.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private var cache: MutableMap<String, Discography>? = null
    private val serializer = MapSerializer(String.serializer(), Discography.serializer())
    @Volatile private var working: HttpUrl? = null

    suspend fun cached(name: String, mbid: String?): Discography? = withContext(Dispatchers.IO) {
        lock.withLock { load()[key(name, mbid)] }
    }

    /** null = no se pudo leer ahora; Discography() vacía = Music Tags no conoce al artista (404). */
    suspend fun fetch(name: String, mbid: String?): Discography? = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext null
        val bases = (listOfNotNull(working) + candidates()).distinct()
        for (base in bases) {
            val url = base.newBuilder().addPathSegments("api/skald/discography")
                .addQueryParameter("name", name).apply { if (mbid != null) addQueryParameter("mbid", mbid) }.build()
            var reached = false
            val d = suspendRunCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    reached = true
                    when {
                        r.code == 404 -> Discography()
                        !r.isSuccessful -> null // 503: MusicBrainz ocupado, otra vez será
                        else -> parse(r.body.string())
                    }
                }
            }.getOrNull()
            if (d == null) { if (reached) { working = base; return@withContext null } else continue }
            working = base
            lock.withLock {
                load()[key(name, mbid)] = d
                suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, cache!!)) }
            }
            return@withContext d
        }
        null
    }

    internal fun parse(text: String): Discography = json.decodeFromString(Discography.serializer(), text)

    private fun load(): MutableMap<String, Discography> = cache ?: suspendRunCatching {
        json.decodeFromString(serializer, file.readText()).toMutableMap()
    }.getOrDefault(mutableMapOf()).also { cache = it }

    private fun key(name: String, mbid: String?) = mbid ?: ("n:" + name.lowercase())
}
