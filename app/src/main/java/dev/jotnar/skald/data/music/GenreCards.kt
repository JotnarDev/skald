package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32

/**
 * Cómo se ve un género, igual que en Edda: su color, su nombre y una portada de la biblioteca inclinada en
 * la esquina. Si el usuario subió una imagen propia en Edda, esa imagen reemplaza la tarjeta.
 */
@Serializable
data class GenreCard(
    val name: String,
    val key: String,
    /** "#RRGGBB". */
    val colour: String,
    /** URL completa de la portada (null: ninguno de sus álbumes tiene portada). */
    val coverUrl: String? = null,
    /** URL completa de la imagen propia (null: se dibuja la tarjeta). */
    val imageUrl: String? = null,
)

object GenreLook {
    /** La misma paleta que Edda (edda/genres.py): tonos saturados que dejan leer el texto blanco. */
    val palette = listOf(
        "#C8322B", "#B8451A", "#9A6200", "#5D7A1F", "#2E7D32", "#0F6E55", "#00777A", "#1F6FB2",
        "#4355B9", "#7B4DC8", "#A63F8A", "#8C1D40", "#6D4C41", "#5B5F75",
    )

    /** La misma clave que Edda para las grafías de un género: "Hip-Hop", "hip hop" y "HipHop" → "hiphop". */
    fun key(name: String): String {
        val ascii = Normalizer.normalize(name, Normalizer.Form.NFKD).filter { it.code < 128 }.lowercase(Locale.ROOT)
        return ascii.replace(Regex("[^a-z0-9]+"), "").ifEmpty { name.lowercase(Locale.ROOT).trim() }
    }

    /** El color automático de Edda (mismo CRC32 que zlib), para géneros que Edda no conoce o sin conexión. */
    fun autoColour(key: String): String {
        val crc = CRC32().apply { update(key.toByteArray(Charsets.UTF_8)) }.value
        return palette[(crc % palette.size).toInt()]
    }

    /** "#C8322B" → 0xFFC8322B. */
    fun argb(hex: String): Long =
        hex.removePrefix("#").takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000L or it } ?: 0xFF5B5F75L

    /** La tarjeta de Edda para ese nombre, o una con el color automático y sin portada. */
    fun cardFor(name: String, cards: Map<String, GenreCard>): GenreCard {
        val k = key(name)
        return cards[k]?.copy(name = name) ?: GenreCard(name, k, autoColour(k))
    }
}

/**
 * Lee las tarjetas de género de Edda (/api/skald/genres). Solo lectura. Las mismas direcciones que la
 * información de artista; lo leído se guarda para verlo sin conexión.
 */
class GenreCardSource(
    raw: OkHttpClient,
    private val json: Json,
    private val file: File,
    private val candidates: suspend () -> List<HttpUrl>,
) {
    private val http = raw.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private val serializer = ListSerializer(GenreCard.serializer())
    @Volatile private var working: HttpUrl? = null

    /** Lo guardado de la última vez, por clave. */
    suspend fun cached(): Map<String, GenreCard> = withContext(Dispatchers.IO) {
        lock.withLock { suspendRunCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList()).associateBy { it.key } }
    }

    /** Pregunta a Edda. null = no se pudo llegar (se queda lo guardado). */
    suspend fun fetch(): Map<String, GenreCard>? = withContext(Dispatchers.IO) {
        for (base in (listOfNotNull(working) + candidates()).distinct()) {
            val url = base.newBuilder().addPathSegments("api/skald/genres").build()
            val cards = suspendRunCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) null else parse(json, r.body.string(), base)
                }
            }.getOrNull() ?: continue
            working = base
            lock.withLock { suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, cards)) } }
            return@withContext cards.associateBy { it.key }
        }
        null
    }

    @Serializable
    private data class Dto(val genres: List<Item> = emptyList())

    @Serializable
    private data class Item(
        val name: String, val key: String, val colour: String = "", val coverUrl: String? = null, val imageUrl: String? = null,
    )

    companion object {
        /** La respuesta de Edda, con las URLs relativas resueltas contra su dirección. */
        fun parse(json: Json, body: String, base: HttpUrl): List<GenreCard> =
            json.decodeFromString(Dto.serializer(), body).genres.map {
                GenreCard(
                    it.name, it.key, it.colour.ifBlank { GenreLook.autoColour(it.key) },
                    it.coverUrl?.let { u -> base.resolve(u)?.toString() }, it.imageUrl?.let { u -> base.resolve(u)?.toString() },
                )
            }
    }
}
