@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import dev.jotnar.skald.core.suspendRunCatching
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.history.SpokenQueue
import dev.jotnar.skald.data.history.SpokenRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** El libro o episodio de este elemento, para la cola de voz. */
fun MediaItem.spokenRef(): SpokenRef? {
    val extras = mediaMetadata.extras ?: return null
    val item = extras.getString(EXTRA_ABS_ITEM) ?: return null
    return SpokenRef(
        itemId = item,
        episodeId = extras.getString(EXTRA_ABS_EPISODE),
        title = mediaMetadata.title?.toString().orEmpty(),
        subtitle = mediaMetadata.artist?.toString().orEmpty(),
        cover = mediaMetadata.artworkUri?.toString(),
        at = System.currentTimeMillis(),
    )
}

/**
 * Cola de libros y podcasts (fase 4): apunta lo que suena como "Now" y, al terminar, empieza el
 * siguiente de Up next si "Play the next one" está activado. Abre su sesión igual que un toque en Play.
 */
class SpokenKeeper(
    private val player: Player,
    private val books: BookRepository,
    private val queue: SpokenQueue,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var job: Job? = null

    init { player.addListener(this) }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val ref = mediaItem?.spokenRef() ?: return
        if (queue.state.value.now?.key != ref.key || queue.contains(ref.key)) queue.setNow(ref)
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state != Player.STATE_ENDED || player.currentMediaItem?.spokenRef() == null) return
        if (!queue.state.value.autoNext || job?.isActive == true) return
        val next = queue.takeNext() ?: return
        job = scope.launch {
            val session = suspendRunCatching { books.startSession(next.itemId, next.episodeId) }.getOrNull()
            if (session == null || session.tracks.isEmpty()) return@launch
            val (index, posMs) = session.locate(session.startSec)
            player.setMediaItems(session.toMediaItems(), index, posMs)
            player.prepare()
            player.play()
        }
    }

    fun close() { job?.cancel(); player.removeListener(this) }
}
