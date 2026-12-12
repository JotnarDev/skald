package dev.jotnar.skald.data.downloads

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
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
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.playback.SkaldDownloadService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/** Lo que se guarda con cada archivo descargado (DownloadRequest.data). */
@Serializable
data class DownloadMeta(
    /** "album:<id>", "book:<id>" o "episode:<id>/<episodio>". */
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
)

/** Un álbum, libro o episodio descargado (o descargándose). */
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
) {
    val complete get() = done == total
}

/**
 * Descargas con Media3: los archivos van a una caché propia en el almacenamiento interno de la app
 * (no se borra sola). El reproductor lee de ella antes de ir a la red, con la misma URL sin
 * credenciales que usa al reproducir en streaming, así que lo descargado suena sin conexión.
 */
@UnstableApi
class Downloads(private val context: Context, upstream: DataSource.Factory, private val json: Json, private val scope: CoroutineScope) {
    private val db = StandaloneDatabaseProvider(context)
    val cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), db)
    val manager = DownloadManager(context, db, cache, upstream, Executors.newFixedThreadPool(2)).apply { maxParallelDownloads = 2 }
    val notifications = DownloadNotificationHelper(context, SkaldDownloadService.CHANNEL)

    /** Para el reproductor: lee lo descargado y, si no está, va a la red (sin guardar lo que suena). */
    fun playbackFactory(upstream: DataSource.Factory): DataSource.Factory =
        CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(upstream).setCacheWriteDataSinkFactory(null)

    private val _groups = MutableStateFlow<List<DownloadGroup>>(emptyList())
    val groups: StateFlow<List<DownloadGroup>> = _groups
    private var poll: Job? = null

    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(m: DownloadManager, d: Download, e: Exception?) = refresh()
            override fun onDownloadRemoved(m: DownloadManager, d: Download) = refresh()
            override fun onInitialized(m: DownloadManager) = refresh()
        })
        refresh()
    }

    fun setWifiOnly(wifiOnly: Boolean) {
        manager.requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
    }

    /** Relee el índice de descargas; mientras algo se descarga, cada segundo (para el progreso). */
    fun refresh() {
        scope.launch {
            val all = mutableListOf<Pair<Download, DownloadMeta>>()
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                manager.downloadIndex.getDownloads().use { c ->
                    while (c.moveToNext()) {
                        val d = c.download
                        runCatching { json.decodeFromString(DownloadMeta.serializer(), String(d.request.data)) }.getOrNull()?.let { all += d to it }
                    }
                }
            }
            _groups.value = all.groupBy { it.second.group }.map { (g, items) ->
                val sorted = items.sortedBy { it.second.position }
                val first = sorted.first().second
                DownloadGroup(
                    g, first.kind, first.title, first.subtitle, first.cover, first.openId,
                    total = items.size,
                    done = items.count { it.first.state == Download.STATE_COMPLETED },
                    failed = items.count { it.first.state == Download.STATE_FAILED },
                    bytes = items.sumOf { it.first.bytesDownloaded },
                    progress = items.map { if (it.first.state == Download.STATE_COMPLETED) 100f else it.first.percentDownloaded.coerceAtLeast(0f) }.average().toFloat() / 100f,
                    tracks = sorted.mapNotNull { it.second.track },
                    session = sorted.firstNotNullOfOrNull { it.second.session },
                )
            }.sortedBy { it.title.lowercase() }
            val active = all.any { it.first.state == Download.STATE_DOWNLOADING || it.first.state == Download.STATE_QUEUED }
            if (active && poll?.isActive != true) poll = scope.launch { while (true) { delay(1000); refresh(); if (manager.currentDownloads.isEmpty()) break } }
        }
    }

    private fun add(id: String, uri: String, meta: DownloadMeta) {
        val request = DownloadRequest.Builder(id, Uri.parse(uri)).setData(json.encodeToString(DownloadMeta.serializer(), meta).toByteArray()).build()
        DownloadService.sendAddDownload(context, SkaldDownloadService::class.java, request, false)
    }

    fun downloadAlbum(d: AlbumDetail) {
        val g = "album:${d.album.id}"
        d.tracks.filter { it.uri.startsWith("http") }.forEachIndexed { i, t ->
            add(t.id, t.uri, DownloadMeta(g, "album", d.album.title, d.album.artist, d.album.cover, i, track = t, openId = d.album.id))
        }
    }

    /** Libro o episodio: un archivo por pista de la sesión. */
    fun downloadSession(s: PlaybackSession, subtitle: String) {
        val g = if (s.episodeId != null) "episode:${s.itemId}/${s.episodeId}" else "book:${s.itemId}"
        val kind = if (s.episodeId != null) "episode" else "book"
        s.tracks.forEachIndexed { i, t ->
            add("$g:${t.index}", t.url, DownloadMeta(g, kind, s.title, subtitle, s.cover, i, session = if (i == 0) s.copy(startSec = 0.0) else null, openId = s.itemId))
        }
    }

    fun remove(group: String) {
        scope.launch {
            val ids = kotlinx.coroutines.withContext(Dispatchers.IO) {
                buildList {
                    manager.downloadIndex.getDownloads().use { c ->
                        while (c.moveToNext()) {
                            val d = c.download
                            val meta = runCatching { json.decodeFromString(DownloadMeta.serializer(), String(d.request.data)) }.getOrNull()
                            if (meta?.group == group) add(d.request.id)
                        }
                    }
                }
            }
            ids.forEach { DownloadService.sendRemoveDownload(context, SkaldDownloadService::class.java, it, false) }
        }
    }

    fun removeAll() = DownloadService.sendRemoveAllDownloads(context, SkaldDownloadService::class.java, false)

    fun group(id: String) = _groups.value.firstOrNull { it.group == id }

    /** Sesión guardada de un libro o episodio descargado por completo (para escuchar sin conexión). */
    fun offlineSession(itemId: String, episodeId: String?): PlaybackSession? =
        group(if (episodeId != null) "episode:$itemId/$episodeId" else "book:$itemId")?.takeIf { it.complete }?.session

    companion object {
        fun albumGroup(albumId: String) = "album:$albumId"
        fun bookGroup(itemId: String) = "book:$itemId"
        fun episodeGroup(itemId: String, episodeId: String) = "episode:$itemId/$episodeId"
    }
}
