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
import dev.jotnar.skald.data.music.Track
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
)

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
        if (p.playerError == null) error = null
    }

    private fun run(block: MediaController.() -> Unit) {
        controller?.block() ?: run { pending = block; connect() }
    }

    /** Reemplaza la cola por [tracks] y empieza en [start] (o aleatorio). */
    fun play(tracks: List<Track>, start: Int = 0, shuffled: Boolean = false) {
        if (tracks.isEmpty()) return
        // "Shuffle" baraja la cola aquí (así "siguiente" siempre tiene a dónde ir) y deja el modo aleatorio apagado.
        val queue = if (shuffled) tracks.shuffled() else tracks
        run {
            shuffleModeEnabled = false
            setMediaItems(queue.map { it.toMediaItem() }, if (shuffled) 0 else start, 0L)
            prepare()
            play()
        }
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
        )
    }
}

val LocalPlayer = staticCompositionLocalOf<PlayerConnection> { error("PlayerConnection not provided") }

/** Posición actual, actualizada cada [intervalMs] mientras la pantalla esté visible. */
@Composable
fun PlayerConnection.rememberPosition(intervalMs: Long = 250): State<Long> = produceState(position(), this) {
    while (isActive) { value = position(); delay(intervalMs) }
}
