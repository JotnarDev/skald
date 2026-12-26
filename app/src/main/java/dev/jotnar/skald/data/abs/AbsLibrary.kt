package dev.jotnar.skald.data.abs

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.serialization.json.put
import kotlinx.serialization.json.buildJsonObject
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.books.BookDetail
import dev.jotnar.skald.data.books.Bookmark
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.books.Episode
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.books.PlaybackSession
import dev.jotnar.skald.data.books.Podcast
import dev.jotnar.skald.data.books.PodcastDetail
import dev.jotnar.skald.data.books.Progress
import dev.jotnar.skald.data.books.SessionTrack
import dev.jotnar.skald.data.sources.AbsAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * API de biblioteca y reproducción de Audiobookshelf para una cuenta. [http] ya lleva [AbsAuth]
 * (Bearer + renovación automática del token).
 */
class AbsLibrary(val account: AbsAccount, private val http: OkHttpClient, private val json: Json, private val device: ADeviceInfo) {
    val base: HttpUrl = account.url.toHttpUrl()

    /** Para los cuerpos JSON: los valores por defecto (forceDirectPlay, clientName…) también deben enviarse. */
    private val out = Json(json) { encodeDefaults = true }

    private fun url(path: String, vararg q: Pair<String, String>): HttpUrl =
        base.newBuilder().apply { path.split('/').filter { it.isNotEmpty() }.forEach { addPathSegment(it) }; q.forEach { (k, v) -> addQueryParameter(k, v) } }.build()

    private suspend fun <T> get(s: KSerializer<T>, path: String, vararg q: Pair<String, String>): T? = send(s, Request.Builder().url(url(path, *q)).build())

    private suspend fun <T> post(s: KSerializer<T>?, path: String, body: String): T? =
        send(s, Request.Builder().url(url(path)).post(body.toRequestBody(JSON)).build())

    private suspend fun <T> send(s: KSerializer<T>?, request: Request): T? = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { r ->
            if (r.code == 404) return@use null
            if (!r.isSuccessful) throw IOException("Audiobookshelf: HTTP ${r.code}")
            s?.let { json.decodeFromString(it, r.body.string()) }
        }
    }

    /**
     * Sesiones de escucha del usuario (GET /api/me/listening-sessions), las más recientes primero.
     * Solo lectura: es el tiempo que Audiobookshelf ya guarda; Replay lo suma a lo contado en el teléfono.
     */
    suspend fun listeningSessions(pages: Int = 3): List<AListeningSession> {
        val out = mutableListOf<AListeningSession>()
        for (page in 0 until pages) {
            val r = get(AListeningSessions.serializer(), "api/me/listening-sessions", "itemsPerPage" to "100", "page" to "$page") ?: break
            out += r.sessions
            if (r.sessions.size < 100 || page + 1 >= r.numPages) break
        }
        return out
    }

    fun coverUrl(itemId: String, width: Int = 600) = url("api/items/$itemId/cover", "width" to "$width").toString()

    /** Marcador en el libro (POST /api/me/item/:id/bookmark), solo al tocar "Bookmark". */
    suspend fun addBookmark(itemId: String, timeSec: Int, title: String) {
        val body = buildJsonObject { put("time", timeSec); put("title", title) }.toString()
        post<Unit>(null, "api/me/item/$itemId/bookmark", body)
    }

    /** Marcadores de un libro, del más avanzado al primero. */
    suspend fun bookmarks(itemId: String): List<Bookmark> = get(AMe.serializer(), "api/me")?.bookmarks.orEmpty()
        .filter { it.libraryItemId == itemId }.map { Bookmark(it.time, it.title, it.createdAt) }.sortedByDescending { it.timeSec }

    /** Cambia el texto de un marcador (PATCH /api/me/item/:id/bookmark), solo al guardarlo. */
    suspend fun renameBookmark(itemId: String, timeSec: Double, title: String) {
        val body = buildJsonObject { put("time", timeSec.asTime()); put("title", title) }.toString()
        send<Unit>(null, Request.Builder().url(url("api/me/item/$itemId/bookmark")).patch(body.toRequestBody(JSON)).build())
    }

    /** Borra un marcador (DELETE /api/me/item/:id/bookmark/:time), solo al pulsar "Delete". */
    suspend fun deleteBookmark(itemId: String, timeSec: Double) {
        send<Unit>(null, Request.Builder().url(url("api/me/item/$itemId/bookmark/${timeSec.asTime()}")).delete().build())
    }

    /** Audiobookshelf identifica el marcador por su segundo: entero si lo es ("125", no "125.0"). */
    private fun Double.asTime(): Number = if (this % 1.0 == 0.0) toLong() else this

    suspend fun libraries(): List<ALibrary> = get(ALibraries.serializer(), "api/libraries")?.libraries.orEmpty().sortedBy { it.displayOrder }

    suspend fun progress(): Map<String, Progress> = get(AMe.serializer(), "api/me")?.mediaProgress.orEmpty()
        .associate { key(it.libraryItemId, it.episodeId) to Progress(it.currentTime, it.progress, it.isFinished, it.lastUpdate) }

    /** Todos los elementos de una biblioteca, por título, en páginas de 200. */
    suspend fun items(libraryId: String): List<AItem> {
        val out = mutableListOf<AItem>()
        var page = 0
        while (true) {
            val p = get(AItemsPage.serializer(), "api/libraries/$libraryId/items",
                "sort" to "media.metadata.title", "minified" to "1", "limit" to "200", "page" to "$page") ?: break
            out += p.results
            if (p.results.size < 200 || out.size >= p.total) break
            page++
        }
        return out
    }

    /** Las series de una biblioteca. Un libro puede estar en varias. */
    suspend fun series(libraryId: String): List<ASeries> {
        val out = mutableListOf<ASeries>()
        var page = 0
        while (true) {
            val p = get(ASeriesPage.serializer(), "api/libraries/$libraryId/series", "sort" to "name", "limit" to "200", "page" to "$page") ?: break
            out += p.results
            if (p.results.size < 200 || out.size >= p.total) break
            page++
        }
        return out
    }

    suspend fun item(id: String): AItem? = get(AItem.serializer(), "api/items/$id", "expanded" to "1")

    /** Estantes de la portada de una biblioteca (los mismos que enseña la web de Audiobookshelf). */
    suspend fun personalized(libraryId: String, limit: Int = 12): List<AShelf> =
        get(ListSerializer(AShelf.serializer()), "api/libraries/$libraryId/personalized", "limit" to "$limit").orEmpty()

    /** Episodios más nuevos de todas las bibliotecas de podcasts (estante "newest-episodes"). */
    suspend fun newestEpisodes(libraries: List<ALibrary>): List<AItem> = libraries.filter { it.mediaType == "podcast" }.flatMap { lib ->
        personalized(lib.id).firstOrNull { it.id == "newest-episodes" }?.entities.orEmpty()
            .mapNotNull { suspendRunCatching { json.decodeFromJsonElement(AItem.serializer(), it) }.getOrNull() }
    }

    /** Guarda una posición sin sesión abierta (progreso escuchado sin conexión). */
    /** Marca como terminado o no (solo cuando el usuario lo pide). */
    suspend fun setFinished(itemId: String, episodeId: String?, finished: Boolean) {
        val path = if (episodeId != null) "api/me/progress/$itemId/$episodeId" else "api/me/progress/$itemId"
        send<Unit>(null, Request.Builder().url(url(path)).patch("{\"isFinished\":$finished}".toRequestBody(JSON)).build())
    }

    suspend fun patchProgress(itemId: String, episodeId: String?, currentSec: Double, durationSec: Double) {
        val body = out.encodeToString(AProgressPatch.serializer(),
            AProgressPatch(currentSec, durationSec, if (durationSec > 0) (currentSec / durationSec).coerceIn(0.0, 1.0) else 0.0))
        val path = if (episodeId != null) "api/me/progress/$itemId/$episodeId" else "api/me/progress/$itemId"
        send<Unit>(null, Request.Builder().url(url(path)).patch(body.toRequestBody(JSON)).build())
    }

    /** Búsqueda de una biblioteca: libros (título, autor, serie, narrador) o podcasts. */
    suspend fun search(libraryId: String, q: String): List<AItem> {
        val r = get(JsonObject.serializer(), "api/libraries/$libraryId/search", "q" to q, "limit" to "20") ?: return emptyList()
        return listOf("book", "podcast").flatMap { k -> (r[k] as? JsonArray).orEmpty() }
            .mapNotNull { e -> (e as? JsonObject)?.get("libraryItem")?.let { suspendRunCatching { json.decodeFromJsonElement(AItem.serializer(), it) }.getOrNull() } }
    }

    suspend fun inProgress(): List<AItem> = get(AInProgress.serializer(), "api/me/items-in-progress")?.libraryItems.orEmpty()

    suspend fun startSession(itemId: String, episodeId: String?): ASession? {
        val req = APlayRequest(
            device,
            supportedMimeTypes = listOf("audio/flac", "audio/mpeg", "audio/mp4", "audio/ogg", "audio/aac", "audio/webm", "audio/x-m4b", "audio/opus"),
        )
        val path = if (episodeId != null) "api/items/$itemId/play/$episodeId" else "api/items/$itemId/play"
        return post(ASession.serializer(), path, out.encodeToString(APlayRequest.serializer(), req))
    }

    suspend fun sync(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        post<Unit>(null, "api/session/$sessionId/sync", out.encodeToString(ASyncRequest.serializer(), ASyncRequest(currentSec, listenedSec, durationSec)))
    }

    suspend fun close(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        post<Unit>(null, "api/session/$sessionId/close", out.encodeToString(ASyncRequest.serializer(), ASyncRequest(currentSec, listenedSec, durationSec)))
    }

    // --- Conversión al modelo de la app ---

    fun toBook(i: AItem, progress: Map<String, Progress>) = Book(
        id = i.id, libraryId = i.libraryId,
        title = i.media.metadata.title ?: str(R.string.untitled),
        author = i.media.metadata.authorName ?: i.media.metadata.author ?: str(R.string.unknown_author),
        narrator = i.media.metadata.narratorName?.takeIf { it.isNotBlank() },
        series = i.media.metadata.seriesName?.takeIf { it.isNotBlank() },
        year = i.media.metadata.publishedYear,
        cover = coverUrl(i.id), durationSec = i.media.duration,
        progress = progress[key(i.id, null)],
        addedAt = i.addedAt,
        size = i.media.size,
    )

    fun toBookDetail(i: AItem, progress: Map<String, Progress>) =
        BookDetail(toBook(i, progress), i.media.metadata.descriptionPlain ?: i.media.metadata.description?.stripHtml(), i.media.chapters.map { it.toChapter() })

    fun toPodcast(i: AItem) = Podcast(
        i.id, i.libraryId, i.media.metadata.title ?: str(R.string.untitled), i.media.metadata.author ?: "", coverUrl(i.id),
        i.media.numEpisodes.takeIf { it > 0 } ?: i.media.episodes.size,
    )

    fun toEpisode(e: AEpisode, podcastId: String, progress: Map<String, Progress>) = Episode(
        e.id, podcastId, e.title, e.description?.stripHtml(), e.publishedAt,
        e.duration ?: e.audioTrack?.duration ?: e.audioFile?.duration ?: 0.0, progress[key(podcastId, e.id)],
    )

    fun toPodcastDetail(i: AItem, progress: Map<String, Progress>) = PodcastDetail(
        toPodcast(i), i.media.metadata.description?.stripHtml(),
        i.media.episodes.map { toEpisode(it, i.id, progress) }.sortedByDescending { it.publishedAt ?: 0 },
    )

    fun toInProgress(i: AItem, progress: Map<String, Progress>) = if (i.mediaType == "podcast") {
        InProgress(null, toPodcast(i), i.recentEpisode?.let { toEpisode(it, i.id, progress) })
    } else InProgress(toBook(i, progress), null, null)

    fun toSession(s: ASession, cover: String) = PlaybackSession(
        id = s.id, itemId = s.libraryItemId, episodeId = s.episodeId,
        title = s.displayTitle ?: "", author = s.displayAuthor ?: "", cover = cover,
        durationSec = s.duration, startSec = s.currentTime,
        chapters = s.chapters.map { it.toChapter() },
        tracks = s.audioTracks.sortedBy { it.index }.map { SessionTrack(it.index, it.startOffset, it.duration, base.withContentPath(it.contentUrl).toString(), it.title) },
        isPodcast = s.mediaType == "podcast",
    )

    /**
     * Sesión construida desde la ficha (sin abrirla en el servidor): para descargar y para escuchar
     * sin conexión. Las URLs de audio son las mismas que da el servidor al abrir una sesión.
     */
    fun toLocalSession(i: AItem, episodeId: String?, startSec: Double = 0.0): PlaybackSession? {
        val m = i.media
        if (episodeId != null) {
            val e = m.episodes.firstOrNull { it.id == episodeId } ?: return null
            val t = e.audioTrack ?: return null
            val dur = e.duration ?: t.duration
            return PlaybackSession(
                "local:${i.id}:$episodeId", i.id, episodeId, e.title, m.metadata.title ?: "", coverUrl(i.id), dur, startSec,
                emptyList(), listOf(SessionTrack(1, 0.0, t.duration.takeIf { it > 0 } ?: dur, base.withContentPath(t.contentUrl).toString(), t.title)), true,
            )
        }
        if (m.tracks.isEmpty()) return null
        return PlaybackSession(
            "local:${i.id}:-", i.id, null, m.metadata.title ?: "", m.metadata.authorName ?: m.metadata.author ?: "", coverUrl(i.id),
            m.duration.takeIf { it > 0 } ?: m.tracks.sumOf { it.duration }, startSec, m.chapters.map { it.toChapter() },
            m.tracks.sortedBy { it.index }.map { SessionTrack(it.index, it.startOffset, it.duration, base.withContentPath(it.contentUrl).toString(), it.title) },
            false,
        )
    }

    private fun AChapter.toChapter() = Chapter(id, start, end, title)

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        fun key(itemId: String, episodeId: String?) = if (episodeId == null) itemId else "$itemId/$episodeId"
        private fun String.stripHtml() = replace(Regex("<br\\s*/?>|</p>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'")
            .replace(Regex("\n{3,}"), "\n\n").trim()
    }
}

/**
 * Ruta de audio del servidor → URL completa. Si Audiobookshelf está en un subdirectorio
 * (https://host/abs/), la ruta puede venir con o sin él: se añade solo si falta.
 */
internal fun HttpUrl.withContentPath(path: String): HttpUrl {
    if (path.startsWith("http")) return path.toHttpUrl()
    val clean = path.substringBefore('?')
    val basePath = encodedPath.trimEnd('/')
    val full = if (basePath.isNotEmpty() && (clean == basePath || clean.startsWith("$basePath/"))) clean else basePath + "/" + clean.trimStart('/')
    return newBuilder().encodedPath("/").apply { full.split('/').filter { it.isNotEmpty() }.forEach { addEncodedPathSegment(it) } }.build()
}
