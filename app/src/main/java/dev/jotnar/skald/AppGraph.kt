package dev.jotnar.skald

import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.flow.first
import android.content.Context
import dev.jotnar.skald.core.net.AbsMediaAuth
import dev.jotnar.skald.core.net.EddaAuth
import dev.jotnar.skald.core.net.ServerRoutes
import dev.jotnar.skald.data.sources.AddressMode
import dev.jotnar.skald.core.net.SubsonicMediaAuth
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.core.secure.CredentialStore
import dev.jotnar.skald.data.abs.AbsClient
import dev.jotnar.skald.data.music.LocalMusicSource
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.data.sources.AccountService
import dev.jotnar.skald.data.sources.AccountStore
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.io.File
import dev.jotnar.skald.data.downloads.Downloads
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.AlbumDetail
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import dev.jotnar.skald.data.cache.DiskCache
import dev.jotnar.skald.data.history.ListeningHistory
import dev.jotnar.skald.data.books.PendingProgress

/** Dependencias de la app, creadas una sola vez. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class AppGraph(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val rawHttp: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
    /** Dirección de casa o de fuera (Tailscale) para cada servidor, según cuál responda. */
    val routes = ServerRoutes(rawHttp, scope)
    val http: OkHttpClient = rawHttp.newBuilder().addInterceptor(routes).build()
    val credentials = CredentialStore(app)
    val settings = SettingsStore(app)
    val accounts = AccountStore(app, json, credentials)
    val updates = dev.jotnar.skald.data.update.Updates(rawHttp, settings, BuildConfig.VERSION_NAME)
    val subsonic = SubsonicClient(http, json)
    val abs = AbsClient(http, json)
    /** Copia de las bibliotecas para verlas sin conexión (se borra al cerrar sesión). */
    val cache = DiskCache(File(app.filesDir, "library-cache"), json)
    val history = ListeningHistory(File(app.filesDir, "last-music.json"), json)
    val positions = dev.jotnar.skald.data.history.PositionHistory(File(app.filesDir, "positions.json"), json, scope)
    /** Logos de grupos para la cabecera del artista (TheAudioDB). */
    val logos = dev.jotnar.skald.data.music.ArtistLogos(http, json, File(app.filesDir, "artist-logos.json")) { settings.artistLogos.first() }
    /** Resumen, años, país y logo que el usuario escribe en Music Tags (su servidor). */
    val eddaToken = dev.jotnar.skald.data.music.EddaToken(credentials)
    private suspend fun typedTagger() = dev.jotnar.skald.data.music.ArtistInfoSource.parse(settings.taggerUrl.first())
    private fun sameHostTaggers(): List<okhttp3.HttpUrl> {
        val r = routes.routes.value[AccountStore.MUSIC_ID]
        return listOfNotNull(r?.active, r?.home, r?.away).flatMap { dev.jotnar.skald.data.music.ArtistInfoSource.sameHost(it) }
    }
    // La de Ajustes primero, pero sin quedarse solo con ella: fuera de casa una dirección de la LAN no
    // responde, y el mismo equipo que Navidrome (casa y fuera) sí.
    private val taggerBases: suspend () -> List<okhttp3.HttpUrl> = { (listOfNotNull(typedTagger()) + sameHostTaggers()).distinct() }
    private val eddaAuth = EddaAuth(
        token = { runBlocking { eddaToken.get() } },
        trusted = { listOfNotNull(runBlocking { typedTagger() }) + sameHostTaggers().filter { EddaAuth.isPrivateHost(it.host) } },
    )
    private val eddaHttp: OkHttpClient = rawHttp.newBuilder().addInterceptor(eddaAuth).build()
    val artistInfo = dev.jotnar.skald.data.music.ArtistInfoSource(eddaHttp, json, File(app.filesDir, "artist-info.json"), taggerBases)
    /** Discografía completa (MusicBrainz, preguntada por Music Tags): qué álbumes faltan. */
    val discography = dev.jotnar.skald.data.music.DiscographySource(eddaHttp, json, File(app.filesDir, "discography.json"), taggerBases)
    /** Cómo se ve cada género (color, portada o imagen propia), igual que en Edda. */
    val genreCards = dev.jotnar.skald.data.music.GenreCardSource(eddaHttp, json, File(app.filesDir, "genre-cards.json"), taggerBases)
    /** "About this album" de Edda: un dato curioso y la introducción de Wikipedia. */
    val albumFacts = dev.jotnar.skald.data.music.AlbumFactsSource(eddaHttp, json, File(app.filesDir, "album-facts.json"), taggerBases)
    /** Letras traducidas por Music Tags (una por canción, guardadas para verlas sin conexión). */
    val translations = dev.jotnar.skald.data.music.TranslationSource(eddaHttp, json, File(app.filesDir, "translations"), taggerBases)
    val music = MusicRepository(accounts, subsonic, json, LocalMusicSource(app) { settings.localOptions.first() }, scope, cache, settings.localOptions).also {
        // Letras de LRCLIB: sin interceptores (no es uno de nuestros servidores).
        it.lrcLib = dev.jotnar.skald.data.music.LrcLib(rawHttp, json)
    }

    val accountService = AccountService(accounts, subsonic, abs, routes, onSignedOut = { which ->
        cache.clear()
        if (which == "music") history.clear() else books.pending.clear()
        // Las descargas de esa cuenta también se borran (son suyas y sus URLs dejan de valer).
        withContext(Dispatchers.Main) {
            val music = setOf("album", "playlist")
            downloads.groups.value.filter { if (which == "music") it.kind in music else it.kind !in music }.forEach { downloads.remove(it.group) }
            offlineRules.update { if (which == "music") it.copy(playlists = emptyMap()) else it.copy(podcasts = emptyMap()) }
        }
    })

    val books = BookRepository(accounts, abs, http, json, { settings.deviceId() }, scope, cache, PendingProgress(File(app.filesDir, "pending-progress.json"), json))

    /** Cliente para portadas y audio: firma las peticiones a los servidores conectados (y solo a ellos). */
    val mediaHttp: OkHttpClient = run {
        val absAuth = AbsMediaAuth { books.auth.value?.let { (home, auth) -> routes.hostsOf(home) to auth } }
        // La firma va antes que el cambio de dirección: así compara con la dirección de casa.
        rawHttp.newBuilder()
            .addInterceptor(SubsonicMediaAuth { music.server.value })
            .addInterceptor(absAuth)
            .addInterceptor(eddaAuth)
            .addInterceptor(routes)
            .authenticator(absAuth)
            .build()
    }

    /** true = Music Tags responde, false = pide un token (o el guardado no vale), null = no se llega. */
    suspend fun eddaAccepts(): Boolean? = withContext(Dispatchers.IO) {
        val http = eddaHttp.newBuilder().connectTimeout(3, TimeUnit.SECONDS).callTimeout(8, TimeUnit.SECONDS).build()
        for (base in taggerBases()) {
            val url = base.newBuilder().addPathSegments("api/skald/genres").build()
            val code = suspendRunCatching { http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { it.code } }.getOrNull()
            if (code == 200) return@withContext true
            if (code == 401) return@withContext false
        }
        null
    }

    init {
        scope.launch { accounts.musicServer.collect { a -> routes.set(AccountStore.MUSIC_ID, a?.url, a?.awayUrl, a?.addressMode ?: AddressMode.Auto) } }
        scope.launch { accounts.audiobookshelf.collect { a -> routes.set(AccountStore.ABS_ID, a?.url, a?.awayUrl, a?.addressMode ?: AddressMode.Auto) } }
        routes.watchNetwork(app)
    }

    /** Playlists y podcasts que se mantienen sin conexión, y quien los pone al día. */
    /** Ecualizador y perfiles por salida (fase 5). */
    val eq = dev.jotnar.skald.data.eq.EqStore(File(app.filesDir, "eq.json"), json, scope)
    /** Perfiles de auriculares de AutoEq: sin interceptores (no es uno de nuestros servidores). */
    val autoEq = dev.jotnar.skald.data.eq.AutoEq(rawHttp, app.cacheDir)

    /** Cola de libros y podcasts (Up next), aparte de la de música. */
    val spoken = dev.jotnar.skald.data.history.SpokenQueue(File(app.filesDir, "spoken-queue.json"), json, scope)
    /** Replay: escuchas de música contadas en este teléfono. */
    val replay = dev.jotnar.skald.data.replay.ReplayStore(File(app.filesDir, "replay.jsonl"), json, scope)
    val recentSearches = dev.jotnar.skald.data.search.RecentSearches(File(app.filesDir, "recent-searches.json"), json, scope)
    val smart = dev.jotnar.skald.data.smart.SmartListStore(File(app.filesDir, "smart-lists.json"), json, scope)

    val offlineRules = dev.jotnar.skald.data.downloads.OfflineRules(File(app.filesDir, "offline-rules.json"), json, scope)
    val offlineSync by lazy { dev.jotnar.skald.data.downloads.OfflineSync(offlineRules, { downloads }, music, books) }
    val libraryDownload by lazy { dev.jotnar.skald.data.downloads.LibraryDownload({ downloads }, music, books, CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
    val offline = dev.jotnar.skald.data.downloads.OfflineController(app, offlineRules, { downloads }, { settings.downloadWifiOnly.first() }, scope)

    init {
        // La tarea periódica existe solo si hay algo que mantener; respeta "Download on Wi-Fi only".
        scope.launch {
            kotlinx.coroutines.flow.combine(offlineRules.state, settings.downloadWifiOnly) { s, wifi -> (s.playlists.isNotEmpty() || s.podcasts.isNotEmpty()) to wifi }
                .distinctUntilChanged().collect { (any, wifi) -> dev.jotnar.skald.data.downloads.OfflineWorker.schedule(app, any, wifi) }
        }
    }

    /** Descargas para escuchar sin conexión. Se crea en el hilo principal (los avisos de Media3 llegan ahí). */
    val downloads: Downloads by lazy {
        Downloads(app, OkHttpDataSource.Factory(mediaHttp), json, CoroutineScope(SupervisorJob() + Dispatchers.Main)).also { d ->
            scope.launch { settings.downloadWifiOnly.collect { d.setWifiOnly(it) } }
            scope.launch { settings.data.collect { p -> d.dataPrefs = p; d.setCacheLimit(p.cacheMb) } }
            books.offlineSession = d::offlineSession
            music.downloadedAlbum = { id ->
                d.group(Downloads.albumGroup(id))?.takeIf { it.complete }?.let { g ->
                    AlbumDetail(Album(id, g.title, g.subtitle, g.tracks.firstOrNull()?.artistId, null, g.cover, g.tracks.size, (g.tracks.sumOf { it.durationMs } / 1000).toInt()), g.tracks)
                }
            }
        }
    }
}
