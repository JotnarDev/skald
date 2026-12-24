package dev.jotnar.skald.data.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.l10n.L10n
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Traducción de una letra que hace Music Tags (GET /api/skald/translation). Los tiempos de [lines] son
 * los mismos del .lrc que da Navidrome, así que cada línea se empareja con la original por su inicio.
 */
@Serializable
data class Translation(
    val lang: String = "",
    /** La letra original ya está en este idioma: no se enseña nada más. */
    val same: Boolean = false,
    val synced: Boolean = false,
    val lines: List<Line> = emptyList(),
    val text: String = "",
) {
    @Serializable
    data class Line(val start: Long, val text: String)

    /** Hay algo que enseñar. */
    val usable: Boolean get() = !same && (lines.any { it.text.isNotBlank() } || text.isNotBlank())

    /** "Spanish" para "es" (el nombre del idioma en inglés, como el resto de la app). */
    val language: String
        get() = lang.takeIf { it.isNotBlank() }?.let { Locale.forLanguageTag(it).getDisplayLanguage(L10n.locale) }?.takeIf { it.isNotBlank() } ?: str(R.string.translation)

    /**
     * Cómo poner esta traducción junto a [l]: [Pairing.under] da, por cada línea original, el texto que
     * va debajo (null: nada); si no se pudo emparejar línea a línea, [Pairing.block] es el texto entero
     * para enseñarlo aparte.
     */
    fun pair(l: Lyrics): Pairing? {
        if (!usable) return null
        if (l.synced && lines.isNotEmpty()) {
            val byStart = HashMap<Long, String>()
            lines.forEach { if (it.text.isNotBlank()) byStart.putIfAbsent(it.start, it.text.trim()) }
            val starts = byStart.keys.sorted()
            val under = l.lines.map { o ->
                val s = o.startMs ?: return@map null
                if (o.text.isBlank()) return@map null
                byStart[s] ?: nearest(starts, s)?.let(byStart::get)
            }
            return if (under.any { it != null }) Pairing(under, null) else null
        }
        // Sin tiempos: línea a línea si hay tantas líneas con texto como en la original; si no, en bloque.
        val plain = text.ifBlank { lines.joinToString("\n") { it.text } }
        val mine = plain.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val theirs = l.lines.count { it.text.isNotBlank() }
        if (mine.isNotEmpty() && mine.size == theirs) {
            var i = 0
            return Pairing(l.lines.map { if (it.text.isBlank()) null else mine[i++] }, null)
        }
        return plain.trim().takeIf { it.isNotEmpty() }?.let { Pairing(null, it) }
    }

    data class Pairing(val under: List<String?>?, val block: String?)
}

/** El inicio más cercano a [s] si está a ≤ 30 ms (por redondeos entre .lrc y la API). */
private fun nearest(sorted: List<Long>, s: Long): Long? {
    val i = sorted.binarySearch(s).let { if (it < 0) -it - 1 else it }
    val best = listOfNotNull(sorted.getOrNull(i - 1), sorted.getOrNull(i)).minByOrNull { kotlin.math.abs(it - s) } ?: return null
    return best.takeIf { kotlin.math.abs(it - s) <= 30 }
}

/**
 * Lee las traducciones de Music Tags (solo lectura; Skald nunca escribe ahí), con la misma dirección
 * que la información de artista. Cada canción se guarda en su propio archivo para verla sin conexión.
 */
class TranslationSource(
    raw: OkHttpClient,
    private val json: Json,
    private val dir: File,
    private val candidates: suspend () -> List<HttpUrl>,
) {
    private val http = raw.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()
    @Volatile private var working: HttpUrl? = null

    /** Lo guardado (al instante y sin conexión). */
    suspend fun cached(artist: String, album: String, title: String): Translation? = withContext(Dispatchers.IO) {
        suspendRunCatching { json.decodeFromString(Translation.serializer(), file(artist, album, title).readText()) }.getOrNull()
    }

    /**
     * Pregunta a Music Tags. Devuelve la traducción, una vacía si no hay (404, y se borra lo guardado)
     * o null si no se pudo llegar (se queda lo guardado).
     */
    suspend fun fetch(artist: String, album: String, title: String): Translation? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        for (base in (listOfNotNull(working) + candidates()).distinct()) {
            val url = base.newBuilder().addPathSegments("api/skald/translation")
                .addQueryParameter("artist", artist).addQueryParameter("album", album).addQueryParameter("title", title).build()
            val t = suspendRunCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    when {
                        r.code == 404 -> Translation()
                        !r.isSuccessful -> null
                        else -> parse(r.body.string())
                    }
                }
            }.getOrNull() ?: continue
            working = base
            val f = file(artist, album, title)
            suspendRunCatching {
                if (t.usable || t.same) { dir.mkdirs(); f.writeAtomic(json.encodeToString(Translation.serializer(), t)) } else f.delete()
            }
            return@withContext t
        }
        null
    }

    internal fun parse(text: String): Translation = json.decodeFromString(Translation.serializer(), text)

    private fun file(artist: String, album: String, title: String): File {
        val key = listOf(artist, album, title).joinToString("\u0000") { it.trim().lowercase() }
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.json")
    }
}
