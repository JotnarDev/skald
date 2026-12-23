@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.data.downloads

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.core.io.writeAtomic
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.jotnar.skald.SkaldApplication
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.music.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

/** Regla de un podcast: cuántos episodios recientes tener descargados y si borrar los ya escuchados. */
@Serializable
data class PodcastRule(val keep: Int, val deleteFinished: Boolean = true)

/**
 * Lo que se mantiene sin conexión (lienzos "Playlist · keep offline" y "Podcast · auto-download",
 * aprobados): playlists con su última sincronización y reglas de podcasts. Solo en este teléfono.
 */
@Serializable
data class OfflineState(
    val playlists: Map<String, Long> = emptyMap(),
    val podcasts: Map<String, PodcastRule> = emptyMap(),
    val lastCheck: Long = 0,
)

class OfflineRules(private val file: File, private val json: Json, private val scope: CoroutineScope) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(OfflineState())
    val state: StateFlow<OfflineState> = _state

    init {
        scope.launch(Dispatchers.IO) {
            suspendRunCatching { json.decodeFromString(OfflineState.serializer(), file.readText()) }.getOrNull()?.let { saved ->
                _state.update { now -> OfflineState(saved.playlists + now.playlists, saved.podcasts + now.podcasts, maxOf(saved.lastCheck, now.lastCheck)) }
            }
        }
    }

    fun update(f: (OfflineState) -> OfflineState) {
        _state.update(f)
        scope.launch(Dispatchers.IO) {
            mutex.withLock { suspendRunCatching { file.parentFile?.mkdirs(); file.writeAtomic(json.encodeToString(OfflineState.serializer(), _state.value)) } }
        }
    }
}

/** Pone al día playlists guardadas y podcasts con descarga automática (solo lee de los servidores). */
class OfflineSync(
    private val rules: OfflineRules,
    private val downloads: () -> Downloads,
    private val music: MusicRepository,
    private val books: BookRepository,
) {
    private val mutex = Mutex()

    suspend fun syncAll() = mutex.withLock {
        val s = rules.state.value
        s.playlists.keys.forEach { suspendRunCatching { syncPlaylistLocked(it) } }
        s.podcasts.forEach { (id, rule) -> suspendRunCatching { syncPodcastLocked(id, rule) } }
        rules.update { it.copy(lastCheck = System.currentTimeMillis()) }
    }

    suspend fun syncPlaylist(id: String) = mutex.withLock { syncPlaylistLocked(id) }
    suspend fun syncPodcast(id: String) = mutex.withLock { rules.state.value.podcasts[id]?.let { syncPodcastLocked(id, it) } }

    private suspend fun syncPlaylistLocked(id: String) {
        val p = music.playlist(id) ?: return
        withContext(Dispatchers.Main) { downloads().syncPlaylist(p) }
        rules.update { it.copy(playlists = if (id in it.playlists) it.playlists + (id to System.currentTimeMillis()) else it.playlists) }
    }

    /**
     * Los [PodcastRule.keep] episodios más recientes (sin los ya escuchados si se borran al terminar);
     * los descargados automáticamente que sobran se quitan. Lo que bajó el usuario a mano no se toca.
     */
    private suspend fun syncPodcastLocked(id: String, rule: PodcastRule) {
        val d = books.podcast(id) ?: return
        val wanted = wantedEpisodes(d.episodes.map { Triple(it.id, it.publishedAt ?: 0L, it.progress?.finished == true) }, rule)
        withContext(Dispatchers.Main) {
            val dl = downloads()
            val have = dl.groups.value.filter { it.kind == "episode" && it.openId == id }
            have.filter { it.auto && it.group.substringAfter("/") !in wanted }.forEach { dl.remove(it.group) }
            val missing = wanted.filter { ep -> have.none { it.group == Downloads.episodeGroup(id, ep) } }
            for (ep in missing) {
                val s = withContext(Dispatchers.IO) { books.sessionForDownload(id, ep) } ?: continue
                if (s.tracks.isNotEmpty()) dl.downloadSession(s, d.podcast.title, auto = true)
            }
        }
    }

    companion object {
        /** Ids de los episodios a tener: los más nuevos primero; con [PodcastRule.deleteFinished], sin los escuchados. */
        fun wantedEpisodes(episodes: List<Triple<String, Long, Boolean>>, rule: PodcastRule): List<String> =
            episodes.sortedByDescending { it.second }.take(rule.keep).filter { !(rule.deleteFinished && it.third) }.map { it.first }
    }
}

/** Tarea en segundo plano: unas veces al día (y al cambiar algo) pone al día lo guardado sin conexión. */
class OfflineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as SkaldApplication).graph
        graph.offlineSync.syncAll()
        // Espera a que acaben las descargas (sin servicio en primer plano, el proceso debe seguir vivo).
        val until = System.currentTimeMillis() + 9 * 60_000L
        while (System.currentTimeMillis() < until) {
            val busy = withContext(Dispatchers.Main) { graph.downloads.manager.currentDownloads.isNotEmpty() }
            if (!busy) break
            kotlinx.coroutines.delay(5_000)
        }
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "skald-offline-sync"
        private const val NOW = "skald-offline-sync-now"

        private fun constraints(wifiOnly: Boolean) = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build()

        /** Cada 6 h si hay algo guardado sin conexión; si no, se cancela. */
        fun schedule(context: Context, any: Boolean, wifiOnly: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!any) { wm.cancelUniqueWork(PERIODIC); return }
            wm.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<OfflineWorker>(6, TimeUnit.HOURS).setConstraints(constraints(wifiOnly)).build(),
            )
        }

        /** Una pasada ya (al activar "Keep offline" o una regla). */
        fun runNow(context: Context, wifiOnly: Boolean) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NOW, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<OfflineWorker>().setConstraints(constraints(wifiOnly)).build(),
            )
        }
    }
}

/** Lo que usan las pantallas: activar/desactivar y lanzar una pasada (respetando "Download on Wi-Fi only"). */
class OfflineController(
    private val context: Context,
    val rules: OfflineRules,
    private val downloads: () -> Downloads,
    private val wifiOnly: suspend () -> Boolean,
    private val scope: CoroutineScope,
) {
    fun keepPlaylist(id: String, on: Boolean) {
        rules.update { it.copy(playlists = if (on) it.playlists + (id to (it.playlists[id] ?: 0L)) else it.playlists - id) }
        if (on) runNow() else downloads().remove(Downloads.playlistGroup(id))
    }

    /** [rule] null o keep 0: apaga la descarga automática y quita lo que bajó sola. */
    fun setPodcastRule(id: String, rule: PodcastRule?) {
        val on = rule != null && rule.keep > 0
        rules.update { it.copy(podcasts = if (on) it.podcasts + (id to rule) else it.podcasts - id) }
        if (on) runNow()
        else downloads().let { d -> d.groups.value.filter { it.kind == "episode" && it.openId == id && it.auto }.forEach { d.remove(it.group) } }
    }

    fun runNow() { scope.launch { OfflineWorker.runNow(context, wifiOnly()) } }
}
