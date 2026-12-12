package dev.jotnar.skald.data.music

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Música guardada en el teléfono, leída de MediaStore (permiso READ_MEDIA_AUDIO). */
class LocalMusicSource(private val context: Context) {
    private val resolver get() = context.contentResolver

    private fun albumArt(albumId: Long) = "content://media/external/audio/albumart/$albumId"

    suspend fun tracks(selection: String? = null, args: Array<String>? = null, sort: String = MediaStore.Audio.Media.TITLE + " COLLATE NOCASE"): List<Track> =
        withContext(Dispatchers.IO) {
            val cols = arrayOf(
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ARTIST_ID, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.MIME_TYPE,
            )
            val sel = listOfNotNull(MediaStore.Audio.Media.IS_MUSIC + " != 0", selection).joinToString(" AND ") { "($it)" }
            resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, sel, args, sort)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val albumId = c.getLong(5)
                        val trackRaw = c.getInt(7) // codificado: disco*1000 + pista
                        add(Track(
                            id = LOCAL + id, title = c.str(1) ?: "Unknown", artist = c.artist(2),
                            artistId = LOCAL + c.getLong(3), album = c.str(4) ?: "Unknown album", albumId = LOCAL + albumId,
                            durationMs = c.getLong(6), trackNo = (trackRaw % 1000).takeIf { it > 0 }, disc = (trackRaw / 1000).takeIf { it > 0 },
                            cover = albumArt(albumId),
                            uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                            format = c.str(8)?.substringAfter('/'),
                        ))
                    }
                }
            }.orEmpty()
        }

    suspend fun albums(artistId: Long? = null): List<Album> = withContext(Dispatchers.IO) {
        val cols = arrayOf(
            MediaStore.Audio.Albums._ID, MediaStore.Audio.Albums.ALBUM, MediaStore.Audio.Albums.ARTIST,
            MediaStore.Audio.Albums.ARTIST_ID, MediaStore.Audio.Albums.FIRST_YEAR, MediaStore.Audio.Albums.NUMBER_OF_SONGS,
        )
        val sel = artistId?.let { MediaStore.Audio.Albums.ARTIST_ID + " = ?" }
        resolver.query(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, cols, sel, artistId?.let { arrayOf("$it") },
            MediaStore.Audio.Albums.ALBUM + " COLLATE NOCASE")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    add(Album(LOCAL + id, c.str(1) ?: "Unknown album", c.artist(2), LOCAL + c.getLong(3),
                        c.getInt(4).takeIf { it > 0 }, albumArt(id), c.getInt(5), 0))
                }
            }
        }.orEmpty()
    }

    suspend fun artists(): List<Artist> = withContext(Dispatchers.IO) {
        val cover = albums().groupBy { it.artistId }.mapValues { it.value.first().cover }
        val cols = arrayOf(MediaStore.Audio.Artists._ID, MediaStore.Audio.Artists.ARTIST, MediaStore.Audio.Artists.NUMBER_OF_ALBUMS)
        resolver.query(MediaStore.Audio.Artists.EXTERNAL_CONTENT_URI, cols, null, null, MediaStore.Audio.Artists.ARTIST + " COLLATE NOCASE")?.use { c ->
            buildList { while (c.moveToNext()) { val id = LOCAL + c.getLong(0); add(Artist(id, c.artist(1), c.getInt(2), cover[id])) } }
        }.orEmpty()
    }

    suspend fun album(id: Long): AlbumDetail? {
        val album = albums().firstOrNull { it.id == LOCAL + id } ?: return null
        val tracks = tracks(MediaStore.Audio.Media.ALBUM_ID + " = ?", arrayOf("$id"), MediaStore.Audio.Media.TRACK)
        return AlbumDetail(album.copy(durationSec = (tracks.sumOf { it.durationMs } / 1000).toInt()), tracks)
    }

    suspend fun artist(id: Long): ArtistDetail? {
        val artist = artists().firstOrNull { it.id == LOCAL + id } ?: return null
        val albums = albums(id).sortedByDescending { it.year ?: 0 }
        val top = tracks(MediaStore.Audio.Media.ARTIST_ID + " = ?", arrayOf("$id")).take(10)
        return ArtistDetail(artist, albums.firstOrNull()?.cover, albums, top, emptyList())
    }

    private fun Cursor.str(i: Int) = getString(i)?.takeIf { it.isNotBlank() }
    private fun Cursor.artist(i: Int) = str(i)?.takeIf { it != "<unknown>" } ?: "Unknown artist"
}
