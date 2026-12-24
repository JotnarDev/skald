package dev.jotnar.skald.ui.player

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import dev.jotnar.skald.playback.Sleep
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.jotnar.skald.data.books.PlaybackSession
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.playback.EXTRA_ABS_EPISODE
import dev.jotnar.skald.playback.EXTRA_ABS_ITEM
import dev.jotnar.skald.playback.EXTRA_TOTAL_DURATION
import dev.jotnar.skald.playback.EXTRA_TRACK_OFFSET
import dev.jotnar.skald.playback.locate
import dev.jotnar.skald.playback.toMediaItems
import dev.jotnar.skald.playback.EXTRA_ALBUM_ID
import dev.jotnar.skald.playback.EXTRA_ARTIST_ID
import dev.jotnar.skald.playback.PlaybackService
import dev.jotnar.skald.playback.toMediaItem
import dev.jotnar.skald.playback.toTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/** Lo que la UI necesita saber de lo que suena, como estado de Compose. */
data class NowPlaying(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val cover: String?,
    val albumId: String?,
    val artistId: String?,
    /** Audiobookshelf: libro/podcast y episodio; null en música. */
    val absItemId: String? = null,
    val absEpisodeId: String? = null,
    val totalSec: Double = 0.0,
    /** Si suena un mix: de qué salió. */
    val mixSeed: String? = null,
) {
    val isSpoken get() = absItemId != null
    val isPodcast get() = absEpisodeId != null
}

/**
 * Puente entre la UI y [PlaybackService] a través de un MediaController. La actividad lo conecta en
 * onStart y lo suelta en onStop; la música sigue sonando en el servicio.
 */
class PlayerConnection(private val context: Context) {
    private var controller: MediaController? = null
    private var pending: (MediaController.() -> Unit)? = null

    var current by mutableStateOf<NowPlaying?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var isBuffering by mutableStateOf(false); private set
    var durationMs by mutableStateOf(0L); private set
    var shuffle by mutableStateOf(false); private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF); private set
    var hasNext by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var speed by mutableStateOf(1f); private set

    /** Temporizador para dormir, tal como lo publica el servicio. */
    var sleep by mutableStateOf<SleepState?>(null); private set

    /** Último "más tiempo" del temporizador (agitando o con +5 min), para el aviso con "Undo". */
    var sleepExtended by mutableStateOf<SleepExtended?>(null); private set

    private fun readSleep(extras: Bundle) {
        sleep = SleepState.from(extras)
        sleepExtended = extras.getLong(Sleep.EXTENDED_AT).takeIf { it > 0 }
            ?.let { SleepExtended(it, extras.getInt(Sleep.EXTENDED_MIN), extras.getBoolean(Sleep.EXTENDED_SHAKE)) }
    }

    /** Cola en orden de reproducción (respeta el modo aleatorio). */
    var queue by mutableStateOf<List<QueueItem>>(emptyList()); private set

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) syncQueue(player)
        }
        override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error = e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ') }
    }

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onExtrasChanged(controller: MediaController, extras: Bundle) { readSleep(extras) }
            })
            .buildAsync()
        future.addListener({
            val c = suspendRunCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            sync(c)
            syncQueue(c)
            readSleep(c.sessionExtras)
            pendingSearch?.let { q -> pendingSearch = null; playFromSearch(q) }
            pending?.invoke(c); pending = null
        }, ContextCompat.getMainExecutor(context))
    }

    private var pendingSearch: String? = null

    /** "Ok Google, pon … en Skald": el servicio resuelve la búsqueda (mismo camino que Android Auto). */
    fun playFromSearch(query: String) {
        val c = controller
        if (c == null) { pendingSearch = query; return }
        c.setMediaItem(MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build())
        c.prepare()
        c.play()
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    private fun sync(p: Player) {
        current = p.currentMediaItem?.toNowPlaying()
        isPlaying = p.isPlaying
        isBuffering = p.playbackState == Player.STATE_BUFFERING
        durationMs = p.duration.coerceAtLeast(0)
        shuffle = p.shuffleModeEnabled
        repeatMode = p.repeatMode
        hasNext = p.hasNextMediaItem()
        speed = p.playbackParameters.speed
        if (p.playerError == null) error = null
    }

    private fun syncQueue(p: Player) {
        val t = p.currentTimeline
        if (t.isEmpty) { queue = emptyList(); return }
        val out = mutableListOf<QueueItem>()
        var i = t.getFirstWindowIndex(p.shuffleModeEnabled)
        val seen = HashSet<Int>()
        while (i != C.INDEX_UNSET && seen.add(i)) {
            val m = p.getMediaItemAt(i)
            out += QueueItem(i, m.mediaId, m.mediaMetadata.title?.toString().orEmpty(), m.mediaMetadata.artist?.toString().orEmpty(),
                m.mediaMetadata.artworkUri?.toString(), m.mediaMetadata.durationMs ?: 0L, i == p.currentMediaItemIndex)
            i = t.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
        }
        queue = out
    }

    // --- Cola ---
    fun jumpTo(index: Int) = run { seekTo(index, 0L); if (!isPlaying) play() }
    fun removeAt(index: Int) = run { removeMediaItem(index) }
    fun move(from: Int, to: Int) = run { moveMediaItem(from, to) }

    /** Tras la canción actual. Si suena un libro (o nada), empieza esta música. */
    fun playNext(tracks: List<Track>) {
        if (current == null || current?.isSpoken == true) { play(tracks); return }
        run { addMediaItems(currentMediaItemIndex + 1, tracks.map { it.toMediaItem() }) }
    }

    /** Al final de la cola. Si suena un libro (o nada), empieza esta música. */
    fun addToQueue(tracks: List<Track>) {
        if (current == null || current?.isSpoken == true) { play(tracks); return }
        run { addMediaItems(tracks.map { it.toMediaItem() }) }
    }

    // --- Temporizador ---
    private fun sleepCommand(args: Bundle) = run { sendCustomCommand(Sleep.setCommand, args) }
    fun sleepIn(minutes: Int) = sleepCommand(Bundle().apply { putString(Sleep.MODE, str(R.string.minutes)); putInt(Sleep.MINUTES, minutes) })
    fun sleepAtEndOfTrack() = sleepCommand(Bundle().apply { putString(Sleep.MODE, "track") })
    fun sleepAtChapterEnd(endSec: Double) = sleepCommand(Bundle().apply { putString(Sleep.MODE, "chapter"); putDouble(Sleep.CHAPTER_END, endSec) })
    fun cancelSleep() = run { sendCustomCommand(Sleep.cancelCommand, Bundle.EMPTY) }
    fun extendSleep(minutes: Int) = run { sendCustomCommand(Sleep.extendCommand, Bundle().apply { putInt(Sleep.MINUTES, minutes) }) }
    fun undoSleepExtend() = run { sendCustomCommand(Sleep.undoCommand, Bundle.EMPTY) }

    private fun run(block: MediaController.() -> Unit) {
        controller?.block() ?: run { pending = block; connect() }
    }

    /** Reemplaza la cola por [tracks] y empieza en [start] (o aleatorio). */
    fun play(tracks: List<Track>, start: Int = 0, shuffled: Boolean = false, startMs: Long = 0L, mix: String? = null) {
        if (tracks.isEmpty()) return
        // "Shuffle" baraja la cola aquí (así "siguiente" siempre tiene a dónde ir) y deja el modo aleatorio apagado.
        val queue = if (shuffled) tracks.shuffled() else tracks
        run {
            shuffleModeEnabled = false
            setPlaybackSpeed(1f)
            setMediaItems(queue.map { it.toMediaItem(mix) }, if (shuffled) 0 else start, if (shuffled) 0L else startMs)
            prepare()
            play()
        }
    }

    /** Vuelve a la última cola de música tal como estaba: canción, segundo, aleatorio, repetición y mix. */
    fun resumeMusic(last: dev.jotnar.skald.data.history.LastMusic) {
        if (last.tracks.isEmpty()) return
        run {
            setPlaybackSpeed(1f)
            setMediaItems(last.tracks.map { it.toMediaItem(last.mix) }, last.index.coerceIn(0, last.tracks.lastIndex), last.positionMs)
            shuffleModeEnabled = last.shuffle
            repeatMode = last.repeat
            prepare()
            play()
        }
    }

    /** Libro o episodio de Audiobookshelf, desde la posición guardada en el servidor. */
    fun playSession(session: PlaybackSession, speed: Float) {
        val (index, posMs) = session.locate(session.startSec)
        run {
            shuffleModeEnabled = false
            repeatMode = Player.REPEAT_MODE_OFF
            setMediaItems(session.toMediaItems(), index, posMs)
            setPlaybackSpeed(speed)
            prepare()
            play()
        }
    }

    fun changeSpeed(value: Float) = run { setPlaybackSpeed(value) }

    /** Posición en el libro completo (segundos); en música, la de la canción. */
    fun globalSec(): Double {
        val c = controller ?: return 0.0
        val offset = c.currentMediaItem?.mediaMetadata?.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
        return offset + c.currentPosition / 1000.0
    }

    /** Salta a un segundo del libro completo, cambiando de archivo si hace falta. */
    fun seekGlobal(sec: Double) = run {
        var target = 0
        for (i in 0 until mediaItemCount) {
            val off = getMediaItemAt(i).mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
            if (off <= sec) target = i else break
        }
        val off = getMediaItemAt(target).mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0
        seekTo(target, ((sec - off) * 1000).toLong().coerceAtLeast(0))
    }

    fun skip(seconds: Int) {
        val total = current?.totalSec ?: 0.0
        seekGlobal((globalSec() + seconds).coerceIn(0.0, if (total > 0) total - 1 else Double.MAX_VALUE))
    }

    fun toggle() = run { if (isPlaying) pause() else { if (playbackState == Player.STATE_IDLE) prepare(); play() } }
    fun next() = run { seekToNext() }
    fun previous() = run { seekToPrevious() }
    fun seekTo(ms: Long) = run { seekTo(ms) }
    fun toggleShuffle() = run { shuffleModeEnabled = !shuffleModeEnabled }
    fun cycleRepeat() = run {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun position(): Long = controller?.currentPosition ?: 0L

    /** La canción que suena como pista (null si es audio hablado o no hay nada). */
    fun currentTrack(): Track? = controller?.currentMediaItem?.toTrack()

    private fun MediaItem.toNowPlaying(): NowPlaying {
        val m: MediaMetadata = mediaMetadata
        return NowPlaying(
            id = mediaId,
            title = m.title?.toString().orEmpty(),
            artist = m.artist?.toString().orEmpty(),
            album = m.albumTitle?.toString().orEmpty(),
            cover = m.artworkUri?.toString(),
            albumId = m.extras?.getString(EXTRA_ALBUM_ID),
            artistId = m.extras?.getString(EXTRA_ARTIST_ID),
            absItemId = m.extras?.getString(EXTRA_ABS_ITEM),
            absEpisodeId = m.extras?.getString(EXTRA_ABS_EPISODE),
            totalSec = m.extras?.getDouble(EXTRA_TOTAL_DURATION) ?: 0.0,
            mixSeed = m.extras?.getString(dev.jotnar.skald.playback.EXTRA_MIX),
        )
    }
}

/** Elemento de la cola; [index] es su posición real en el reproductor. */
data class QueueItem(val index: Int, val id: String, val title: String, val artist: String, val cover: String?, val durationMs: Long, val current: Boolean)

/** Cuándo se sumó tiempo al temporizador, cuánto y si fue agitando. */
data class SleepExtended(val at: Long, val minutes: Int, val shake: Boolean)

sealed interface SleepState {
    data class Minutes(val endsAt: Long) : SleepState
    data object EndOfTrack : SleepState
    data class EndOfChapter(val endSec: Double) : SleepState
    companion object {
        fun from(b: Bundle): SleepState? = when (b.getString(Sleep.MODE)) {
            str(R.string.minutes) -> Minutes(b.getLong(Sleep.ENDS_AT))
            "track" -> EndOfTrack
            "chapter" -> EndOfChapter(b.getDouble(Sleep.CHAPTER_END))
            else -> null
        }
    }
}

val LocalPlayer = staticCompositionLocalOf<PlayerConnection> { error("PlayerConnection not provided") }

/** Posición en el libro completo (segundos), actualizada cada [intervalMs]. */
@Composable
fun PlayerConnection.rememberGlobalSec(intervalMs: Long = 250): State<Double> = produceState(globalSec(), this) {
    while (isActive) { value = globalSec(); delay(intervalMs) }
}

/** Posición actual, actualizada cada [intervalMs] mientras la pantalla esté visible. */
@Composable
fun PlayerConnection.rememberPosition(intervalMs: Long = 250): State<Long> = produceState(position(), this) {
    while (isActive) { value = position(); delay(intervalMs) }
}
