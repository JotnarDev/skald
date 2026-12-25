package dev.jotnar.skald.data.books

import dev.jotnar.skald.data.cache.savedOnly
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.os.Build
import dev.jotnar.skald.BuildConfig
import dev.jotnar.skald.data.abs.ADeviceInfo
import dev.jotnar.skald.data.abs.AbsAuth
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.abs.AbsLibrary
import dev.jotnar.skald.data.abs.AItem
import dev.jotnar.skald.data.abs.ASeries
import dev.jotnar.skald.data.cache.DiskCache
import dev.jotnar.skald.data.music.matches
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import dev.jotnar.skald.data.sources.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

private const val SOURCE = "books"

/** Audiolibros y podcasts de Audiobookshelf, más las sesiones de reproducción abiertas. */
class BookRepository(
    private val accounts: AccountStore,
    private val absClient: AbsClient,
    baseHttp: OkHttpClient,
    private val json: Json,
    private val deviceId: suspend () -> String,
    scope: CoroutineScope,
    private val cache: DiskCache,
    val pending: PendingProgress,
) {
    /** Audiobookshelf rechazó la sesión (el refresh token ya no vale): la UI pide volver a entrar. */
    val signedOut = MutableStateFlow(false)

    /** Autenticación de la cuenta conectada; también la usa el cliente de portadas y audio. */
    val auth: StateFlow<Pair<okhttp3.HttpUrl, AbsAuth>?> = accounts.audiobookshelfCore.map { a ->
        a ?: return@map null
        val base = a.url.toHttpUrl()
        val auth = AbsAuth({ refresh -> absClient.refresh(base, refresh) }, accounts.tokenStore(a.id)) { out -> if (signedOut.value != out) signedOut.value = out }
        base to auth
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val library: StateFlow<AbsLibrary?> = accounts.audiobookshelfCore.map { a ->
        a ?: return@map null
        val auth = auth.first { it != null }!!.second
        val device = ADeviceInfo(deviceId(), clientVersion = BuildConfig.VERSION_NAME, manufacturer = Build.MANUFACTURER, model = Build.MODEL, sdkVersion = Build.VERSION.SDK_INT)
        AbsLibrary(a, baseHttp.newBuilder().addInterceptor(auth).authenticator(auth).build(), json, device)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Sesión que suena ahora (capítulos para la UI). La rellena [startSession]. */
    val activeSession = MutableStateFlow<PlaybackSession?>(null)

    private suspend fun lib(): AbsLibrary? {
        library.value?.let { return it }
        if (accounts.audiobookshelf.first() == null) return null
        return withTimeoutOrNull(3_000) { library.first { it != null } }
    }

    private var progressCache: Map<String, Progress> = emptyMap()

    suspend fun connected() = lib() != null

    private fun ck(l: AbsLibrary, what: String) = "abs:${l.account.id}:${l.account.url}:$what"
    private val progressSer = MapSerializer(String.serializer(), Progress.serializer())

    /**
     * Progreso del servidor con lo pendiente encima: lo escuchado sin conexión se ve en la app aunque
     * aún no haya llegado. Si hay conexión, antes se envía lo pendiente.
     */
    private suspend fun freshProgress(l: AbsLibrary): Map<String, Progress> {
        val server = suspendRunCatching { cache.fetch(SOURCE, ck(l, "progress"), progressSer) { l.progress() } }.getOrDefault(progressCache)
        // Solo para pintar lo guardado: lo pendiente se ve encima, pero ni se envía ni se descarta.
        val saved = savedOnly()
        val waiting = pending.all()
        val merged = server.toMutableMap()
        for (p in waiting) {
            val key = AbsLibrary.key(p.itemId, p.episodeId)
            val known = server[key]
            if (known == null || known.updatedAt < p.at) {
                val ok = !saved && SOURCE !in cache.offline.value && suspendRunCatching { l.patchProgress(p.itemId, p.episodeId, p.currentSec, p.durationSec) }.isSuccess
                if (ok) pending.remove(p)
                merged[key] = Progress(p.currentSec, if (p.durationSec > 0) p.currentSec / p.durationSec else 0.0, false, p.at)
            } else if (!saved) pending.remove(p) // otro dispositivo guardó algo más nuevo
        }
        progressCache = merged
        return merged
    }

    /** Envía lo pendiente (antes de abrir una sesión, para que el servidor devuelva la posición buena). */
    suspend fun flushPending() { if (pending.all().isNotEmpty()) lib()?.let { freshProgress(it) } }

    suspend fun books(): List<Book> = coroutineScope {
        val l = lib() ?: return@coroutineScope emptyList()
        val progress = async { freshProgress(l) }
        val items = cache.fetch(SOURCE, ck(l, "books"), ListSerializer(AItem.serializer())) {
            coroutineScope { l.libraries().filter { it.mediaType == "book" }.map { async { l.items(it.id) } }.flatMap { it.await() } }
        }
        val p = progress.await()
        items.map { l.toBook(it, p) }
    }

    suspend fun series(): List<BookSeries> {
        val l = lib() ?: return emptyList()
        return cache.fetch(SOURCE, ck(l, "series"), ListSerializer(ASeries.serializer())) {
            l.libraries().filter { it.mediaType == "book" }.flatMap { l.series(it.id) }
        }.map { s -> BookSeries(s.id, s.name, s.books.map { it.id }) }
    }

    suspend fun podcasts(): List<Podcast> {
        val l = lib() ?: return emptyList()
        return cache.fetch(SOURCE, ck(l, "podcasts"), ListSerializer(AItem.serializer())) {
            l.libraries().filter { it.mediaType == "podcast" }.flatMap { l.items(it.id) }
        }.map { l.toPodcast(it) }
    }

    suspend fun continueListening(): List<InProgress> {
        val l = lib() ?: return emptyList()
        val p = freshProgress(l)
        return cache.fetch(SOURCE, ck(l, "in-progress"), ListSerializer(AItem.serializer())) { l.inProgress() }
            .map { l.toInProgress(it, p) }
            .sortedByDescending { (it.episode?.progress ?: it.book?.progress)?.updatedAt ?: 0 }
    }

    /** Episodios recién publicados (de todos los podcasts), los más nuevos primero. */
    suspend fun newEpisodes(): List<InProgress> {
        val l = lib() ?: return emptyList()
        val p = freshProgress(l)
        return cache.fetch(SOURCE, ck(l, "new-episodes"), ListSerializer(AItem.serializer())) { l.newestEpisodes(l.libraries()) }
            .map { l.toInProgress(it, p) }
            .filter { it.episode != null }
            .sortedByDescending { it.episode!!.publishedAt ?: 0 }
    }

    /** Busca libros y podcasts en el servidor; sin conexión, en la copia guardada (título y autor). */
    suspend fun search(q: String): Pair<List<Book>, List<Podcast>> = coroutineScope {
        val l = lib() ?: return@coroutineScope emptyList<Book>() to emptyList()
        val progress = async { progressCache.ifEmpty { suspendRunCatching { freshProgress(l) }.getOrDefault(emptyMap()) } }
        try {
            val items = l.libraries().map { lib -> async { l.search(lib.id, q) } }.flatMap { it.await() }
            val p = progress.await()
            items.filter { it.mediaType != "podcast" }.map { l.toBook(it, p) } to items.filter { it.mediaType == "podcast" }.map { l.toPodcast(it) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            val books = cache.get(ck(l, "books"), ListSerializer(AItem.serializer()))
            val pods = cache.get(ck(l, "podcasts"), ListSerializer(AItem.serializer()))
            if (books == null && pods == null) throw e
            val p = progress.await()
            books.orEmpty().map { l.toBook(it, p) }.filter { it.title.matches(q) || it.author.matches(q) || it.series?.matches(q) == true } to
                pods.orEmpty().map { l.toPodcast(it) }.filter { it.title.matches(q) || it.author.matches(q) }
        }
    }

    suspend fun book(id: String): BookDetail? {
        val l = lib() ?: return null
        val p = freshProgress(l)
        return try {
            cache.fetch(SOURCE, ck(l, "item:$id"), AItem.serializer().nullable) { l.item(id) }?.let { l.toBookDetail(it, p) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            // Descargado pero sin ficha guardada: se arma con la sesión de la descarga.
            val s = offlineSession(id, null) ?: throw e
            BookDetail(Book(id, "", s.title, s.author, null, null, null, s.cover, s.durationSec, p[id]), null, s.chapters)
        }
    }

    suspend fun podcast(id: String): PodcastDetail? {
        val l = lib() ?: return null
        val p = freshProgress(l)
        return cache.fetch(SOURCE, ck(l, "item:$id"), AItem.serializer().nullable) { l.item(id) }?.let { l.toPodcastDetail(it, p) }
    }

    /** Abre una sesión en el servidor: devuelve pistas, capítulos y la posición guardada. */
    /** Libros y episodios descargados (los rellena el grafo). */
    var offlineSession: (itemId: String, episodeId: String?) -> PlaybackSession? = { _, _ -> null }

    /**
     * Con conexión abre la sesión en el servidor. Sin conexión, si está descargado, usa la sesión
     * guardada desde la última posición conocida; el progreso se envía al volver la red.
     */
    /** "Mark as finished" / deshacerlo: escribe en Audiobookshelf solo al pulsarlo. */
    suspend fun setFinished(itemId: String, episodeId: String?, finished: Boolean) {
        val l = lib() ?: throw java.io.IOException(str(R.string.audiobookshelf_isnt_connected))
        l.setFinished(itemId, episodeId, finished)
    }

    /** Para Replay: sesiones de escucha de Audiobookshelf (solo lectura). Vacío sin conexión. */
    suspend fun listeningSessions(): List<dev.jotnar.skald.data.abs.AListeningSession> = lib()?.listeningSessions().orEmpty()

    suspend fun coverOf(itemId: String): String? = lib()?.coverUrl(itemId, 300)

    suspend fun addBookmark(itemId: String, timeSec: Int, title: String) {
        (lib() ?: throw java.io.IOException(str(R.string.audiobookshelf_isnt_connected))).addBookmark(itemId, timeSec, title)
    }

    suspend fun bookmarks(itemId: String): List<Bookmark> = (lib() ?: throw java.io.IOException(str(R.string.audiobookshelf_isnt_connected))).bookmarks(itemId)
    suspend fun renameBookmark(itemId: String, timeSec: Double, title: String) =
        (lib() ?: throw java.io.IOException(str(R.string.audiobookshelf_isnt_connected))).renameBookmark(itemId, timeSec, title)
    suspend fun deleteBookmark(itemId: String, timeSec: Double) =
        (lib() ?: throw java.io.IOException(str(R.string.audiobookshelf_isnt_connected))).deleteBookmark(itemId, timeSec)

    suspend fun startSession(itemId: String, episodeId: String?): PlaybackSession? {
        val l = lib() ?: return null
        suspendRunCatching { flushPending() }
        val s = try {
            l.startSession(itemId, episodeId)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            val saved = offlineSession(itemId, episodeId) ?: throw e
            return saved.copy(startSec = lastKnownPosition(l, itemId, episodeId)).also { activeSession.value = it }
        } ?: return null
        return l.toSession(s, l.coverUrl(itemId)).also { activeSession.value = it }
    }

    /** Sesión local para descargar (sin abrir una sesión de escucha en el servidor). */
    suspend fun sessionForDownload(itemId: String, episodeId: String?): PlaybackSession? {
        val l = lib() ?: return null
        val item = cache.fetch(SOURCE, ck(l, "item:$itemId"), AItem.serializer().nullable) { l.item(itemId) } ?: return null
        return l.toLocalSession(item, episodeId)
    }

    private suspend fun lastKnownPosition(l: AbsLibrary, itemId: String, episodeId: String?): Double {
        val key = AbsLibrary.key(itemId, episodeId)
        val p = pending.all().firstOrNull { it.itemId == itemId && it.episodeId == episodeId }
        val cached = progressCache[key] ?: cache.get(ck(l, "progress"), progressSer)?.get(key)
        return when {
            p != null && (cached == null || p.at >= cached.updatedAt) -> p.currentSec
            cached?.finished == true -> 0.0
            else -> cached?.currentSec ?: 0.0
        }
    }

    suspend fun sync(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        lib()?.sync(sessionId, currentSec, listenedSec, durationSec)
    }

    /** Lo que no se pudo sincronizar se guarda para enviarlo al volver la conexión. */
    suspend fun keepForLater(itemId: String, episodeId: String?, currentSec: Double, durationSec: Double) =
        pending.put(PendingPosition(itemId, episodeId, currentSec, durationSec, System.currentTimeMillis()))

    suspend fun close(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        lib()?.close(sessionId, currentSec, listenedSec, durationSec)
    }
}
