package dev.jotnar.skald.data.books

import android.os.Build
import dev.jotnar.skald.BuildConfig
import dev.jotnar.skald.data.abs.ADeviceInfo
import dev.jotnar.skald.data.abs.AbsAuth
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.abs.AbsLibrary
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

/** Audiolibros y podcasts de Audiobookshelf, más las sesiones de reproducción abiertas. */
class BookRepository(
    private val accounts: AccountStore,
    private val absClient: AbsClient,
    baseHttp: OkHttpClient,
    private val json: Json,
    private val deviceId: suspend () -> String,
    scope: CoroutineScope,
) {
    /** Autenticación de la cuenta conectada; también la usa el cliente de portadas y audio. */
    val auth: StateFlow<Pair<String, AbsAuth>?> = accounts.audiobookshelf.map { a ->
        a ?: return@map null
        val base = a.url.toHttpUrl()
        val auth = AbsAuth({ refresh -> absClient.refresh(base, refresh) }, accounts.tokenStore(a.id))
        base.host + ":" + base.port to auth
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val library: StateFlow<AbsLibrary?> = accounts.audiobookshelf.map { a ->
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

    private suspend fun freshProgress(l: AbsLibrary) = runCatching { l.progress() }.getOrDefault(progressCache).also { progressCache = it }

    suspend fun books(): List<Book> = coroutineScope {
        val l = lib() ?: return@coroutineScope emptyList()
        val progress = async { freshProgress(l) }
        val libs = l.libraries().filter { it.mediaType == "book" }
        val items = libs.map { async { l.items(it.id) } }.flatMap { it.await() }
        val p = progress.await()
        items.map { l.toBook(it, p) }
    }

    suspend fun podcasts(): List<Podcast> {
        val l = lib() ?: return emptyList()
        return l.libraries().filter { it.mediaType == "podcast" }.flatMap { l.items(it.id) }.map { l.toPodcast(it) }
    }

    suspend fun continueListening(): List<InProgress> {
        val l = lib() ?: return emptyList()
        val p = freshProgress(l)
        return l.inProgress().map { l.toInProgress(it, p) }
    }

    suspend fun book(id: String): BookDetail? {
        val l = lib() ?: return null
        val p = freshProgress(l)
        return l.item(id)?.let { l.toBookDetail(it, p) }
    }

    suspend fun podcast(id: String): PodcastDetail? {
        val l = lib() ?: return null
        val p = freshProgress(l)
        return l.item(id)?.let { l.toPodcastDetail(it, p) }
    }

    /** Abre una sesión en el servidor: devuelve pistas, capítulos y la posición guardada. */
    suspend fun startSession(itemId: String, episodeId: String?): PlaybackSession? {
        val l = lib() ?: return null
        val s = l.startSession(itemId, episodeId) ?: return null
        return l.toSession(s, l.coverUrl(itemId)).also { activeSession.value = it }
    }

    suspend fun sync(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        lib()?.sync(sessionId, currentSec, listenedSec, durationSec)
    }

    suspend fun close(sessionId: String, currentSec: Double, listenedSec: Double, durationSec: Double) {
        lib()?.close(sessionId, currentSec, listenedSec, durationSec)
    }
}
