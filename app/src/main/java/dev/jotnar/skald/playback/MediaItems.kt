package dev.jotnar.skald.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.jotnar.skald.data.music.Track

const val EXTRA_ALBUM_ID = "skald.albumId"
const val EXTRA_ARTIST_ID = "skald.artistId"

/** Pista → MediaItem. La URI viaja en requestMetadata porque MediaSession la quita del item por seguridad. */
fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri.toUri()).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(cover?.toUri())
            .setTrackNumber(trackNo)
            .setDiscNumber(disc)
            .setDurationMs(durationMs.takeIf { it > 0 })
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setExtras(Bundle().apply { putString(EXTRA_ALBUM_ID, albumId); putString(EXTRA_ARTIST_ID, artistId) })
            .build()
    )
    .build()

/** MediaItem de música → pista (para guardar la cola y retomarla). null si es audio hablado. */
fun MediaItem.toTrack(): Track? {
    val uri = (requestMetadata.mediaUri ?: localConfiguration?.uri)?.toString() ?: return null
    if (mediaId.startsWith("abs:")) return null
    val m = mediaMetadata
    return Track(
        id = mediaId, title = m.title?.toString() ?: "", artist = m.artist?.toString() ?: "",
        artistId = m.extras?.getString(EXTRA_ARTIST_ID), album = m.albumTitle?.toString() ?: "",
        albumId = m.extras?.getString(EXTRA_ALBUM_ID), durationMs = m.durationMs ?: 0L,
        trackNo = m.trackNumber, disc = m.discNumber, cover = m.artworkUri?.toString(), uri = uri,
    )
}
