package dev.jotnar.skald.data.downloads

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import dev.jotnar.skald.data.books.PlaybackSession
import dev.jotnar.skald.data.music.AlbumDetail
import dev.jotnar.skald.data.music.PlaylistDetail
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.data.settings.DataPrefs
import dev.jotnar.skald.playback.SkaldDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** Cómo se ve un grupo (álbum, playlist, libro, episodio) en Descargas. [auto]: lo bajó una regla, no el usuario. */
@Serializable
data class GroupInfo(
    val kind: String,
    val title: String,
    val subtitle: String,
    val cover: String?,
    val openId: String?,
    val position: Int,
    val auto: Boolean = false,
)

/** Lo que se guarda con cada archivo descargado (DownloadRequest.data). */
@Serializable
data class DownloadMeta(
    /** "album:<id>", "playlist:<id>", "book:<id>" o "episode:<id>/<episodio>". */
    val group: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val cover: String?,
    val position: Int,
    val track: Track? = null,
    /** Libros y episodios: la sesión completa (pistas, capítulos), solo en la posición 0. */
    val session: PlaybackSession? = null,
    /** Para abrir la ficha: id del álbum, libro o podcast. */
    val openId: String? = null,
    val auto: Boolean = false,
    /** Otros grupos a los que pertenece el mismo archivo (una canción en un álbum y en una playlist). */
    val extra: Map<String, GroupInfo> = emptyMap(),
) {
    val memberships: List<Pair<String, GroupInfo>>
        get() = listOf(group to GroupInfo(kind, title, subtitle, cover, openId, position, auto)) + extra.toList()

    fun with(g: String, info: GroupInfo): DownloadMeta = if (g == group) this else copy(extra = extra + (g to info))

    /** Sin [g]; null si no le queda ningún grupo (entonces se borra el archivo). */
    fun without(g: String): DownloadMeta? {
        if (g != group) return copy(extra = extra - g)
        val (next, info) = extra.entries.firstOrNull()?.toPair() ?: return null
        return copy(group = next, kind = info.kind, title = info.title, subtitle = info.subtitle, cover = info.cover,
            openId = info.openId, position = info.position, auto = info.auto, extra = extra - next)
    }
}

/** Un álbum, playlist, libro o episodio descargado (o descargándose). */
data class DownloadGroup(
    val group: String,
    val kind: String,
    val title: String,
    val subtitle: String,
    val cover: String?,
    val openId: String?,
    val total: Int,
    val done: Int,
    val failed: Int,
    val bytes: Long,
    /** 0..1 */
    val progress: Float,
    val tracks: List<Track>,
    val session: PlaybackSession?,
    val auto: Boolean = false,
) {
    val complete get() = done == total
}

/** Un archivo por encolar, con los datos que se guardan con él. */
data class PlannedFile(val id: String, val uri: String, val meta: DownloadMeta)

/** Espacio: descargas, caché de streaming (y su tope) y libre en el teléfono, en bytes. */
data class Storage(val downloads: Long, val cache: Long, val cacheLimit: Long, val free: Long)

/**
 * Descargas con Media3: los archivos van a una caché propia en el almacenamiento interno de la app
 * (no se borra sola). El reproductor lee de ella antes de ir a la red, con la misma URL sin
 * credenciales que usa al reproducir en streaming, así que lo descargado suena sin conexión.
 * Además hay una caché de streaming con tope (lo que suena y lo guardado por adelantado): se borra lo
 * más antiguo, nunca las descargas.
 */
@UnstableApi
class Downloads(private val context: Context, upstream: DataSource.Factory, private val json: Json, private val scope: CoroutineScope) {
    private val db = StandaloneDatabaseProvider(context)
    val cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), db)
    val manager = DownloadManager(context, db, cache, upstream, Executors.newFixedThreadPool(2)).apply { maxParallelDownloads = 2 }
    val notifications = DownloadNotificationHelper(context, SkaldDownloadService.CHANNEL)

    /** Ajustes de datos al día (los pone el grafo). */
    @Volatile var dataPrefs: DataPrefs = DataPrefs()
    val quality = NetworkQuality(context) { dataPrefs }
    private val evictor = LruEvictor(DataPrefs().cacheMb * MB)
    val streamCache = SimpleCache(File(context.cacheDir, "stream"), evictor, db)

    /** Caché de streaming (lee y guarda) sobre [upstream]. */
    fun streamFactory(upstream: DataSource.Factory): CacheDataSource.Factory =
        CacheDataSource.Factory().setCache(streamCache).setUpstreamDataSourceFactory(upstream).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /**
     * Para el reproductor: primero lo descargado; si no, la caché de streaming (con la calidad de la red
     * en la clave) y la red; los archivos del teléfono, directos.
     */
    fun playbackFactory(upstream: DataSource.Factory): DataSource.Factory {
        val streamed = ResolvingDataSource.Factory(streamFactory(upstream), StreamQuality(quality))
        return CacheDataSource.Factory().setCache(cache)
            .setUpstreamDataSourceFactory(SplitDataSourceFactory(streamed, upstream))
            .setCacheWriteDataSinkFactory(null)
    }

    /** La petición que haría el reproductor para [uri] (con la calidad de ahora), para guardar por adelantado. */
    fun resolveForCache(uri: Uri): DataSpec = StreamQuality(quality).resolveDataSpec(DataSpec(uri))

    fun isDownloaded(uri: String) = cache.getCachedSpans(uri).isNotEmpty()

    fun setCacheLimit(mb: Int) {
        evictor.maxBytes = mb * MB
        scope.launch(Dispatchers.IO) { evictor.trim(streamCache) }
    }

    /** "Clear cache": vacía la caché de streaming (las descargas no se tocan). */
    suspend fun clearCache() = withContext(Dispatchers.IO) {
        streamCache.keys.toList().forEach { suspendRunCatching { streamCache.removeResource(it) } }
    }

    suspend fun storage(): Storage = withContext(Dispatchers.IO) {
        Storage(cache.cacheSpace, streamCache.cacheSpace, evictor.maxBytes, suspendRunCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(0L))
    }

    private val _groups = MutableStateFlow<List<DownloadGroup>>(emptyList())
    val groups: StateFlow<List<DownloadGroup>> = _groups
    private var poll: Job? = null
    private val _completed = MutableStateFlow<Set<String>>(emptySet())
    /** Ids de los archivos ya descargados (canciones: su id), para la marca de cada fila. */
    val completed: StateFlow<Set<String>> = _completed
    private val _pending = MutableStateFlow(0)
    /** Archivos en cola o bajando (sin contar los fallidos). */
    val pending: StateFlow<Int> = _pending

    // El índice en memoria, solo en el hilo principal: releerlo entero en cada cambio no aguanta una
    // biblioteca completa (miles de archivos).
    private val entries = LinkedHashMap<String, Pair<Download, DownloadMeta>>()
    private val dirty = Channel<Unit>(Channel.CONFLATED)
    /** Altas de [addAll] que aún no han vuelto del gestor, para que cancelar también las alcance. */
    private val queuing = mutableSetOf<String>()
    /** Ya descargados que [addAll] volvió a encolar solo para apuntar otro grupo: cancelar no los borra. */
    private val relabelled = mutableSetOf<String>()
    /** Borrados mientras aún se leía el índice, para que la lectura no los resucite. */
    private var goneWhileLoading: MutableSet<String>? = mutableSetOf()

    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) = note(d)
            override fun onDownloadRemoved(m: DownloadManager, d: Download) {
                entries.remove(d.request.id)
                goneWhileLoading?.add(d.request.id)
                dirty.trySend(Unit)
            }
        })
        scope.launch {
            val saved = all()
            // Lo que haya llegado mientras tanto es más nuevo que lo leído.
            saved.forEach { if (it.first.request.id !in goneWhileLoading.orEmpty()) entries.putIfAbsent(it.first.request.id, it) }
            goneWhileLoading = null
            dirty.trySend(Unit)
            // Una cola a medias (la app se cerró) no sigue sola: hay que volver a arrancar el servicio.
            if (saved.any { it.first.state == Download.STATE_QUEUED || it.first.state == Download.STATE_DOWNLOADING }) startService()
        }
        scope.launch {
            for (u in dirty) {
                publish()
                delay(300)
            }
        }
    }

    fun setWifiOnly(wifiOnly: Boolean) {
        manager.requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
    }

    private suspend fun all(): List<Pair<Download, DownloadMeta>> = withContext(Dispatchers.IO) {
        buildList {
            manager.downloadIndex.getDownloads().use { c ->
                while (c.moveToNext()) {
                    val d = c.download
                    suspendRunCatching { json.decodeFromString(DownloadMeta.serializer(), String(d.request.data)) }.getOrNull()?.let { add(d to it) }
                }
            }
        }
    }

    private fun note(d: Download) {
        // Los datos no cambian con el progreso: solo se decodifican si son nuevos.
        val meta = entries[d.request.id]?.takeIf { it.first.request.data.contentEquals(d.request.data) }?.second ?: decode(d) ?: return
        entries[d.request.id] = d to meta
        queuing.remove(d.request.id)
        if (d.state == Download.STATE_COMPLETED) relabelled.remove(d.request.id)
        dirty.trySend(Unit)
    }

    private fun decode(d: Download): DownloadMeta? =
        suspendRunCatching { json.decodeFromString(DownloadMeta.serializer(), String(d.request.data)) }.getOrNull()

    private suspend fun publish() {
        val snapshot = entries.values.toList()
        withContext(Dispatchers.Default) {
            _completed.value = snapshot.filter { it.first.state == Download.STATE_COMPLETED }.map { it.first.request.id }.toSet()
            _pending.value = snapshot.count { it.first.state != Download.STATE_COMPLETED && it.first.state != Download.STATE_FAILED && it.first.state != Download.STATE_REMOVING }
            // Lo que se está borrando ya no está: con miles, tarda un rato en desaparecer del índice.
            _groups.value = groupsOf(snapshot.filter { it.first.state != Download.STATE_REMOVING })
        }
        // El progreso no avisa solo: mientras algo baja, se mira cada segundo.
        if (snapshot.any { it.first.state == Download.STATE_DOWNLOADING } && poll?.isActive != true) poll = scope.launch {
            while (true) {
                delay(1000)
                val active = manager.currentDownloads.filter { it.state == Download.STATE_DOWNLOADING }
                if (active.isEmpty()) break
                active.forEach(::note)
            }
        }
    }

    private fun groupsOf(all: List<Pair<Download, DownloadMeta>>): List<DownloadGroup> =
        all.flatMap { (d, meta) -> meta.memberships.map { (g, info) -> Triple(g, info, d to meta) } }
            .groupBy { it.first }.map { (g, items) ->
                val sorted = items.sortedBy { it.second.position }
                val info = sorted.first().second
                val downloads = sorted.map { it.third.first }
                DownloadGroup(
                    g, info.kind, info.title, info.subtitle, info.cover, info.openId,
                    total = items.size,
                    done = downloads.count { it.state == Download.STATE_COMPLETED },
                    failed = downloads.count { it.state == Download.STATE_FAILED },
                    bytes = downloads.sumOf { it.bytesDownloaded },
                    progress = downloads.map { if (it.state == Download.STATE_COMPLETED) 100f else it.percentDownloaded.coerceAtLeast(0f) }.average().toFloat() / 100f,
                    tracks = sorted.mapNotNull { it.third.second.track },
                    session = sorted.firstNotNullOfOrNull { it.third.second.session },
                    auto = info.auto,
                )
            }.sortedBy { it.title.lowercase() }

    private fun startService() {
        suspendRunCatching { DownloadService.start(context, SkaldDownloadService::class.java) }
    }

    private fun request(id: String, uri: String, meta: DownloadMeta) =
        DownloadRequest.Builder(id, Uri.parse(uri)).setData(json.encodeToString(DownloadMeta.serializer(), meta).toByteArray()).build()

    /**
     * Muchos de golpe (toda la biblioteca); lo ya descargado o en cola solo apunta el grupo nuevo, y lo
     * fallido se reintenta. Van directos al gestor y el servicio se arranca al final: con él en marcha,
     * cada alta rehace la notificación. Devuelve cuántos encoló.
     */
    suspend fun addAll(files: List<PlannedFile>): Int {
        val existing = all().associateBy { it.first.request.id }
        var added = 0
        try {
            for (f in files) {
                val old = existing[f.id]
                // Si ya está en su grupo no se toca: volver a encolar lo descargado lo pondría al final de la cola.
                val gone = old?.first?.state == Download.STATE_FAILED || old?.first?.state == Download.STATE_REMOVING
                if (old != null && !gone && old.second.memberships.any { it.first == f.meta.group }) continue
                val meta = old?.second?.with(f.meta.group, f.meta.memberships.first().second) ?: f.meta
                if (old?.first?.state == Download.STATE_COMPLETED) relabelled += f.id else queuing += f.id
                manager.addDownload(request(f.id, f.uri, meta))
                if (++added % 100 == 0) delay(30) // en tandas, para no congelar la pantalla
            }
        } finally {
            if (added > 0) startService() // también si se cancela a medias
        }
        return added
    }

    /** Quita de la cola todo lo que no ha terminado; lo descargado se queda. */
    suspend fun cancelPending() {
        val unfinished = entries.values.filter { it.first.state != Download.STATE_COMPLETED }.map { it.first.request.id }
        val ids = withWholeBooks((queuing + unfinished - relabelled).toSet(), entries.keys)
        queuing.clear()
        ids.forEachIndexed { i, id ->
            manager.removeDownload(id)
            if (i % 100 == 99) delay(30)
        }
    }

    /**
     * Encola en el servicio de descargas; desde segundo plano (la tarea periódica) Android puede no dejar
     * arrancarlo, y entonces se encola directamente en el gestor (sigue mientras viva el proceso).
     */
    private fun send(id: String, uri: String, meta: DownloadMeta) {
        val request = request(id, uri, meta)
        suspendRunCatching { DownloadService.sendAddDownload(context, SkaldDownloadService::class.java, request, false) }
            .onFailure { manager.addDownload(request) }
    }

    private fun drop(id: String) {
        suspendRunCatching { DownloadService.sendRemoveDownload(context, SkaldDownloadService::class.java, id, false) }
            .onFailure { manager.removeDownload(id) }
    }

    /** Añade un archivo a un grupo; si ya estaba descargado para otro grupo, solo apunta el nuevo (sin bajarlo dos veces). */
    private suspend fun addMember(id: String, uri: String, group: String, info: GroupInfo, track: Track? = null, session: PlaybackSession? = null) {
        val existing = withContext(Dispatchers.IO) { manager.downloadIndex.getDownload(id) }
            ?.let { d -> suspendRunCatching { json.decodeFromString(DownloadMeta.serializer(), String(d.request.data)) }.getOrNull() }
        val meta = existing?.with(group, info)
            ?: DownloadMeta(group, info.kind, info.title, info.subtitle, info.cover, info.position, track, session, info.openId, info.auto)
        if (meta != existing) send(id, uri, meta)
    }

    fun downloadAlbum(d: AlbumDetail) {
        val g = albumGroup(d.album.id)
        scope.launch {
            d.tracks.filter { it.uri.startsWith("http") }.forEachIndexed { i, t ->
                addMember(t.id, t.uri, g, GroupInfo("album", d.album.title, d.album.artist, d.album.cover, d.album.id, i), track = t)
            }
        }
    }

    /**
     * Playlist "Keep offline": deja el grupo igual que la playlist del servidor (baja las nuevas, quita
     * las que ya no están). Devuelve cuántas canciones tiene.
     */
    suspend fun syncPlaylist(p: PlaylistDetail): Int {
        val g = playlistGroup(p.playlist.id)
        val tracks = p.tracks.filter { it.uri.startsWith("http") }
        val wanted = tracks.map { it.id }.toSet()
        val subtitle = str(R.string.playlist_songs, tracks.size)
        tracks.forEachIndexed { i, t ->
            addMember(t.id, t.uri, g, GroupInfo("playlist", p.playlist.name, subtitle, p.playlist.cover, p.playlist.id, i), track = t)
        }
        all().filter { (d, m) -> m.memberships.any { it.first == g } && d.request.id !in wanted }.forEach { (d, m) -> leave(d, m, g) }
        return tracks.size
    }

    /** Libro o episodio: un archivo por pista de la sesión. [auto]: lo baja una regla de podcast. */
    fun downloadSession(s: PlaybackSession, subtitle: String, auto: Boolean = false) =
        sessionFiles(s, subtitle, auto).forEach { send(it.id, it.uri, it.meta) }

    fun sessionFiles(s: PlaybackSession, subtitle: String, auto: Boolean = false): List<PlannedFile> {
        val g = if (s.episodeId != null) episodeGroup(s.itemId, s.episodeId) else bookGroup(s.itemId)
        val kind = if (s.episodeId != null) "episode" else "book"
        return s.tracks.mapIndexed { i, t ->
            PlannedFile("$g:${t.index}", t.url, DownloadMeta(g, kind, s.title, subtitle, s.cover, i, session = if (i == 0) s.copy(startSec = 0.0) else null, openId = s.itemId, auto = auto))
        }
    }

    /** Saca un archivo de [group]: si no le quedan grupos se borra; si no, se reescribe sin él. */
    private fun leave(d: Download, meta: DownloadMeta, group: String) {
        val rest = meta.without(group)
        if (rest == null) drop(d.request.id)
        else send(d.request.id, d.request.uri.toString(), rest)
    }

    fun remove(group: String) {
        scope.launch { all().filter { (_, m) -> m.memberships.any { it.first == group } }.forEach { (d, m) -> leave(d, m, group) } }
    }

    fun removeAll() = DownloadService.sendRemoveAllDownloads(context, SkaldDownloadService::class.java, false)

    fun group(id: String) = _groups.value.firstOrNull { it.group == id }

    /** Sesión guardada de un libro o episodio descargado por completo (para escuchar sin conexión). */
    fun offlineSession(itemId: String, episodeId: String?): PlaybackSession? =
        group(if (episodeId != null) episodeGroup(itemId, episodeId) else bookGroup(itemId))?.takeIf { it.complete }?.session

    companion object {
        private const val MB = 1024L * 1024L
        /**
         * Lo que hay que quitar al cancelar [cancelled]. Un libro o episodio a medias se quita entero: con
         * solo los archivos ya bajados parecería completo (los ids son "<grupo>:<pista>").
         */
        internal fun withWholeBooks(cancelled: Set<String>, all: Set<String>): Set<String> {
            val books = cancelled.filter { it.startsWith("book:") || it.startsWith("episode:") }.map { it.substringBeforeLast(':') }.toSet()
            return cancelled + all.filter { it.substringBeforeLast(':') in books }
        }

        fun albumGroup(albumId: String) = "album:$albumId"
        fun playlistGroup(playlistId: String) = "playlist:$playlistId"
        fun bookGroup(itemId: String) = "book:$itemId"
        fun episodeGroup(itemId: String, episodeId: String) = "episode:$itemId/$episodeId"
    }
}
