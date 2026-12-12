package dev.jotnar.skald.ui.player

import android.content.ComponentName
import android.content.Context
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

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
        override fun onPlayerError(e: androidx.media3.common.PlaybackException) { error = e.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ') }
    }

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val c = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = c
            c.addListener(listener)
            sync(c)
            pending?.invoke(c); pending = null
        }, ContextCompat.getMainExecutor(context))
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

    private fun run(block: MediaController.() -> Unit) {
        controller?.block() ?: run { pending = block; connect() }
    }

    /** Reemplaza la cola por [tracks] y empieza en [start] (o aleatorio). */
    fun play(tracks: List<Track>, start: Int = 0, shuffled: Boolean = false, startMs: Long = 0L) {
        if (tracks.isEmpty()) return
        // "Shuffle" baraja la cola aquí (así "siguiente" siempre tiene a dónde ir) y deja el modo aleatorio apagado.
        val queue = if (shuffled) tracks.shuffled() else tracks
        run {
            shuffleModeEnabled = false
            setPlaybackSpeed(1f)
            setMediaItems(queue.map { it.toMediaItem() }, if (shuffled) 0 else start, if (shuffled) 0L else startMs)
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
        )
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
