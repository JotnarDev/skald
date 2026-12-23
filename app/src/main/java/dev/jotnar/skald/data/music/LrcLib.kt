package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

/**
 * Letras de LRCLIB (lrclib.net), una base de datos pública y gratuita, solo si el usuario lo activa en
 * Ajustes. Se envían el título, el artista, el álbum y la duración; nada de la cuenta ni del servidor.
 */
class LrcLib(private val http: OkHttpClient, private val json: Json, private val base: String = "https://lrclib.net/") {
    @Serializable
    data class Entry(
        val trackName: String? = null,
        val artistName: String? = null,
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    )

    /** La letra exacta (título, artista, álbum, duración) o, si no, la búsqueda con duración parecida (±3 s). */
    suspend fun find(title: String, artist: String, album: String, durationSec: Int): Lyrics? = withContext(Dispatchers.IO) {
        val exact = suspendRunCatching {
            request("api/get", "track_name" to title, "artist_name" to artist, "album_name" to album, "duration" to "$durationSec")
                ?.let { json.decodeFromString(Entry.serializer(), it) }
        }.getOrNull()
        val entry = exact?.takeIf { it.hasLyrics() } ?: suspendRunCatching {
            request("api/search", "track_name" to title, "artist_name" to artist)
                ?.let { json.decodeFromString(ListSerializer(Entry.serializer()), it) }
                ?.let { pick(it, durationSec) }
        }.getOrNull()
        entry?.toLyrics()
    }

    private fun request(path: String, vararg q: Pair<String, String>): String? {
        val url = (base + path).toHttpUrl().newBuilder().apply { q.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        // LRCLIB pide un User-Agent con el nombre de la app y su web.
        val req = Request.Builder().url(url).header("User-Agent", "Skald ${BuildConfig.VERSION_NAME} (https://github.com/JotnarDev/skald)").build()
        http.newCall(req).execute().use { r -> return if (r.isSuccessful) r.body.string() else null }
    }

    companion object {
        const val SOURCE = "LRCLIB"

        private fun Entry.hasLyrics() = !instrumental && (!syncedLyrics.isNullOrBlank() || !plainLyrics.isNullOrBlank())

        /** De la búsqueda, la de duración más cercana (como mucho 3 s de diferencia); mejor si está sincronizada. */
        fun pick(list: List<Entry>, durationSec: Int): Entry? = list
            .filter { it.hasLyrics() && (it.duration == null || abs(it.duration - durationSec) <= 3) }
            .sortedWith(compareBy({ it.syncedLyrics.isNullOrBlank() }, { abs((it.duration ?: durationSec.toDouble()) - durationSec) }))
            .firstOrNull()

        fun Entry.toLyrics(): Lyrics? =
            (syncedLyrics?.takeIf { it.isNotBlank() }?.let(Lrc::parse) ?: plainLyrics?.let(Lrc::parse))?.copy(source = SOURCE)
    }
}
