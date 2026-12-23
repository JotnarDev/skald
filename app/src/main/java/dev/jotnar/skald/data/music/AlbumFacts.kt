package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

/** "About this album": un dato curioso y la introducción de Wikipedia, de Edda. Vacío = no se muestra. */
@Serializable
data class AlbumFacts(val fact: String = "", val about: String = "", val url: String = "") {
    val isEmpty get() = fact.isBlank() && about.isBlank()
}

/**
 * Lee /api/skald/album de Edda (solo lectura). La primera vez Edda lo busca en segundo plano y responde
 * 202: se vuelve a preguntar unas veces. Lo leído se guarda para verlo sin conexión.
 */
class AlbumFactsSource(
    raw: OkHttpClient,
    private val json: Json,
    private val file: File,
    private val candidates: suspend () -> List<HttpUrl>,
) {
    private val http = raw.newBuilder().connectTimeout(3, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private var cache: MutableMap<String, AlbumFacts>? = null
    private val serializer = MapSerializer(String.serializer(), AlbumFacts.serializer())
    @Volatile private var working: HttpUrl? = null

    suspend fun cached(albumId: String): AlbumFacts? = withContext(Dispatchers.IO) { lock.withLock { load()[albumId] } }

    /** Pregunta a Edda. null = no se pudo llegar o aún lo está buscando (se queda lo guardado). */
    suspend fun fetch(albumId: String, artist: String, album: String, waits: List<Long> = listOf(4_000, 8_000, 15_000, 30_000)): AlbumFacts? {
        if (artist.isBlank() || album.isBlank()) return null
        for (wait in listOf(0L) + waits) {
            if (wait > 0) delay(wait)
            when (val r = ask(artist, album)) {
                Answer.Unreachable -> return null
                Answer.Pending -> continue
                is Answer.Ready -> {
                    withContext(Dispatchers.IO) {
                        lock.withLock {
                            load()[albumId] = r.facts
                            suspendRunCatching { file.writeAtomic(json.encodeToString(serializer, cache!!)) }
                        }
                    }
                    return r.facts
                }
            }
        }
        return null
    }

    private sealed interface Answer {
        data object Unreachable : Answer
        data object Pending : Answer
        data class Ready(val facts: AlbumFacts) : Answer
    }

    private suspend fun ask(artist: String, album: String): Answer = withContext(Dispatchers.IO) {
        for (base in (listOfNotNull(working) + candidates()).distinct()) {
            val url = base.newBuilder().addPathSegments("api/skald/album")
                .addQueryParameter("artist", artist).addQueryParameter("album", album).build()
            val answer = suspendRunCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    when {
                        r.code == 202 -> Answer.Pending
                        r.code == 404 -> Answer.Ready(AlbumFacts()) // un Edda sin esta función, o la integración apagada
                        !r.isSuccessful -> null
                        else -> Answer.Ready(parse(json, r.body.string()))
                    }
                }
            }.getOrNull() ?: continue
            working = base
            return@withContext answer
        }
        Answer.Unreachable
    }

    private fun load(): MutableMap<String, AlbumFacts> = cache ?: suspendRunCatching {
        json.decodeFromString(serializer, file.readText()).toMutableMap()
    }.getOrDefault(mutableMapOf()).also { cache = it }

    companion object {
        fun parse(json: Json, body: String): AlbumFacts =
            json.decodeFromString(AlbumFacts.serializer(), body).let { AlbumFacts(it.fact.trim(), it.about.trim(), it.url.trim()) }
    }
}
