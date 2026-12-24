package dev.jotnar.skald.data.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.Normalizer

/**
 * Logos de grupos (PNG transparentes) de TheAudioDB, con su clave pública de pruebas. Solo se envía
 * el nombre del artista o su id de MusicBrainz. Se guarda el resultado en disco: lo encontrado para
 * siempre y lo que no tiene logo durante 30 días (luego se vuelve a mirar).
 */
class ArtistLogos(private val http: OkHttpClient, private val json: Json, private val file: File, private val online: suspend () -> Boolean = { true }) {
    private val lock = Mutex()
    private var cache: MutableMap<String, String>? = null
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    suspend fun logo(name: String, mbid: String?): String? = withContext(Dispatchers.IO) {
        if (name.isBlank() || name.equals(str(R.string.unknown_artist), ignoreCase = true)) return@withContext null
        val key = mbid ?: "n:" + norm(name)
        lock.withLock { load()[key] }?.let { v ->
            if (!v.startsWith(NONE)) return@withContext v
            val day = v.removePrefix(NONE).toLongOrNull() ?: 0
            if (today() - day < 30) return@withContext null
        }
        // Apagado en Ajustes: los ya guardados se siguen viendo, pero no se pregunta por ninguno más.
        if (!online()) return@withContext null
        // Sin conexión o error del servicio: no se guarda nada, se reintenta la próxima vez.
        val found = suspendRunCatching { fetch(name, mbid) }.getOrElse { return@withContext null }
        lock.withLock {
            load()[key] = found ?: (NONE + today())
            suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, cache!!)) }
        }
        found
    }

    /** Cuántos artistas tienen logo guardado y cuántos se miraron sin encontrarlo. */
    suspend fun counts(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        lock.withLock { load().values.let { v -> v.count { !it.startsWith(NONE) } to v.count { it.startsWith(NONE) } } }
    }

    /** Olvida los "sin logo" para volver a buscarlos en TheAudioDB al abrir cada artista. */
    suspend fun forgetMissing(): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            val map = load()
            val gone = map.keys.filter { map[it]!!.startsWith(NONE) }
            gone.forEach { map.remove(it) }
            suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, map)) }
            gone.size
        }
    }

    private fun fetch(name: String, mbid: String?): String? {
        if (mbid != null) query("artist-mb.php", "i", mbid)?.firstOrNull()?.let { a -> return a.logo() }
        return query("search.php", "s", name)?.firstOrNull { norm(it.str("strArtist").orEmpty()) == norm(name) }?.logo()
    }

    private fun query(path: String, param: String, value: String): List<JsonObject>? {
        val url = "$BASE$path".toHttpUrl().newBuilder().addQueryParameter(param, value).build()
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("TheAudioDB ${r.code}")
            val body = json.parseToJsonElement(r.body.string()) as? JsonObject ?: return null
            return (body["artists"] as? JsonArray)?.mapNotNull { it as? JsonObject }
        }
    }

    private fun JsonObject.str(k: String) = (this[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
    private fun JsonObject.logo() = str("strArtistLogo")?.takeIf { it.startsWith("https://") }

    private fun load(): MutableMap<String, String> = cache ?: suspendRunCatching {
        json.decodeFromString(serializer, file.readText()).toMutableMap()
    }.getOrDefault(mutableMapOf()).also { cache = it }

    private fun today() = System.currentTimeMillis() / 86_400_000L

    private companion object {
        const val BASE = "https://www.theaudiodb.com/api/v1/json/123/"
        const val NONE = "none:"
        fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
            .lowercase().replace("&", "and").replace(Regex("^the\\s+"), "").replace(Regex("[^a-z0-9]"), "")
    }
}
