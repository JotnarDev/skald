package dev.jotnar.skald.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.jotnar.skald.data.books.PlaybackSession

// Extras de los MediaItem de Audiobookshelf: con ellos el servicio sabe a qué sesión sincronizar y
// la UI puede convertir la posición dentro de un archivo en la posición del libro entero.
const val EXTRA_ABS_SESSION = "skald.abs.session"
const val EXTRA_ABS_ITEM = "skald.abs.item"
const val EXTRA_ABS_EPISODE = "skald.abs.episode"
const val EXTRA_TRACK_OFFSET = "skald.abs.offset"
const val EXTRA_TOTAL_DURATION = "skald.abs.total"

/** Una sesión → un MediaItem por archivo de audio, en orden. */
fun PlaybackSession.toMediaItems(): List<MediaItem> = tracks.map { t ->
    MediaItem.Builder()
        .setMediaId("abs:$itemId:${episodeId ?: "-"}:${t.index}")
        .setUri(t.url)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(t.url.toUri()).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(author)
                .setAlbumTitle(if (isPodcast) author else title)
                .setArtworkUri(cover.toUri())
                .setMediaType(if (isPodcast) MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE else MediaMetadata.MEDIA_TYPE_AUDIO_BOOK_CHAPTER)
                .setIsPlayable(true).setIsBrowsable(false)
                .setExtras(Bundle().apply {
                    putString(EXTRA_ABS_SESSION, id)
                    putString(EXTRA_ABS_ITEM, itemId)
                    putString(EXTRA_ABS_EPISODE, episodeId)
                    putDouble(EXTRA_TRACK_OFFSET, t.startOffsetSec)
                    putDouble(EXTRA_TOTAL_DURATION, durationSec)
                })
                .build()
        )
        .build()
}

/** Archivo y posición (ms) dentro de él para un segundo del libro completo. */
fun PlaybackSession.locate(sec: Double): Pair<Int, Long> {
    val i = tracks.indexOfLast { it.startOffsetSec <= sec }.coerceAtLeast(0)
    return i to ((sec - tracks.getOrNull(i)?.startOffsetSec.orZero()) * 1000).toLong().coerceAtLeast(0)
}

private fun Double?.orZero() = this ?: 0.0
