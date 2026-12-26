package dev.jotnar.skald.data.backup

import dev.jotnar.skald.data.music.ArtistInfoSource
import dev.jotnar.skald.data.music.isSubsonicMedia
import dev.jotnar.skald.core.net.ServerUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.HttpUrl
import dev.jotnar.skald.data.eq.EqState
import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.history.SpokenQueueState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Dirección y usuario de un servidor. Nunca la contraseña, la API key ni los tokens. */
@Serializable
data class ServerRef(val url: String, val awayUrl: String? = null, val username: String, val useApiKey: Boolean = false)

/**
 * Archivo de copia (lienzo "Backup · export / import", aprobado): ajustes, ecualizador y perfiles por
 * salida, colas y servidores (dirección y usuario). Sin secretos ni descargas.
 */
@Serializable
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
data class BackupFile(
    /** Marca del archivo (versión): siempre se escribe, aunque sea el valor por defecto. */
    @kotlinx.serialization.EncodeDefault val skald: Int = 1,
    val exportedAt: Long = 0,
    /** Ajuste → {"b": true} / {"i": 3} / {"f": 1.2} / {"s": "Auto"}: el tipo hace falta para volver a guardarlo. */
    val settings: JsonObject = JsonObject(emptyMap()),
    val music: ServerRef? = null,
    val audiobookshelf: ServerRef? = null,
    val eq: EqState? = null,
    val spoken: SpokenQueueState? = null,
    val lastMusic: LastMusic? = null,
    val smart: dev.jotnar.skald.data.smart.SmartState? = null,
) {
    companion object {
        fun encodeSettings(values: Map<String, Any>): JsonObject = buildJsonObject {
            for ((k, v) in values.toSortedMap()) when (v) {
                is Boolean -> put(k, buildJsonObject { put("b", v) })
                is Int -> put(k, buildJsonObject { put("i", v) })
                is Float -> put(k, buildJsonObject { put("f", v) })
                is String -> put(k, buildJsonObject { put("s", v) })
            }
        }

        fun decodeSettings(o: JsonObject): Map<String, Any> = o.mapNotNull { (k, e) ->
            val t = runCatching { e.jsonObject }.getOrNull() ?: return@mapNotNull null
            val (type, value) = t.entries.firstOrNull() ?: return@mapNotNull null
            val p = value as? JsonPrimitive ?: return@mapNotNull null
            val v: Any? = when (type) { "b" -> p.booleanOrNull; "i" -> p.intOrNull; "f" -> p.floatOrNull; "s" -> p.content.takeIf { p.isString }; else -> null }
            v?.let { k to it }
        }.toMap()

        /** Lee un archivo; null si no es una copia de Skald. */
        fun parse(json: Json, text: String): BackupFile? = runCatching {
            val root = json.parseToJsonElement(text).jsonObject
            if (root["skald"]?.jsonPrimitive?.intOrNull == null) return null
            json.decodeFromJsonElement(serializer(), root as JsonElement)
        }.getOrNull()
    }
}

/** Lo que una copia puede cambiar, con su tipo. Un ajuste nuevo de SettingsStore que deba copiarse se apunta aquí. */
private val IMPORTABLE: Map<String, Class<*>> = buildMap {
    listOf(
        "source_server", "source_local", "source_abs", "wallpaper_colors", "cover_colors", "download_wifi_only", "local_lyrics",
        "local_mixed", "local_skip_short", "abs_books", "abs_podcasts", "skip_silence", "voice_boost", "shake_extend",
        "lyrics_online", "pure_black", "mix_keep_going", "gapless_albums", "show_missing_albums", "show_translation", "artist_logos", "update_check",
    ).forEach { put(it, java.lang.Boolean::class.java) }
    listOf("skip_back", "skip_forward", "shake_minutes", "no_info_db", "crossfade_sec", "wifi_kbps", "mobile_kbps",
        "ahead_songs", "ahead_minutes", "cache_mb").forEach { put(it, java.lang.Integer::class.java) }
    put("speech_speed", java.lang.Float::class.java)
    listOf("levelling", "tagger_url", "car_view", "player_cover", "series_view").forEach { put(it, java.lang.String::class.java) }
}
private val IMPORTABLE_PER_BOOK: Map<String, Class<*>> = mapOf(
    "book_speed:" to java.lang.Float::class.java, "book_silence:" to java.lang.Boolean::class.java, "book_boost:" to java.lang.Boolean::class.java,
)

/**
 * Los ajustes de una copia que se aceptan: claves conocidas y del tipo que toca. La dirección de Edda, además, solo si
 * es de la red de casa o del mismo equipo que un servidor ya conectado ([trusted]).
 */
fun importableSettings(values: Map<String, Any>, trusted: List<HttpUrl>): Map<String, Any> = values.filter { (k, v) ->
    val type = IMPORTABLE[k] ?: IMPORTABLE_PER_BOOK.entries.firstOrNull { k.startsWith(it.key) }?.value
    type != null && type.isInstance(v) && (k != "tagger_url" || (v as String).isEmpty() || ArtistInfoSource.parse(v)?.let { u ->
        ServerUrl.isPrivateHost(u.host) || trusted.any { it.host == u.host }
    } == true)
}

/** La cola de una copia: solo música del teléfono o de [servers] (las direcciones del servidor de música). */
fun LastMusic.onlyFrom(servers: List<HttpUrl>): LastMusic? {
    fun ok(address: String): Boolean {
        if (address.startsWith("content://")) return true
        val u = address.toHttpUrlOrNull() ?: return false
        return isSubsonicMedia(u) && servers.any { it.host == u.host && it.port == u.port }
    }
    val kept = tracks.filter { ok(it.uri) }.map { t -> t.copy(cover = t.cover?.takeIf(::ok)) }
    if (kept.isEmpty()) return null
    val at = tracks.take(index.coerceIn(0, tracks.size)).count { ok(it.uri) }.coerceAtMost(kept.lastIndex)
    return copy(tracks = kept, index = at, positionMs = if (current?.uri == kept[at].uri) positionMs else 0)
}
