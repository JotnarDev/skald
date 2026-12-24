package dev.jotnar.skald.data.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str as text
import dev.jotnar.skald.core.suspendRunCatching
import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import dev.jotnar.skald.data.settings.LocalOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Música guardada en el teléfono, leída de MediaStore (permiso READ_MEDIA_AUDIO), solo de la carpeta
 * elegida y, si se pide, sin audios de menos de 30 s (notas de voz, tonos). Las letras salen de los
 * .lrc/.txt junto a cada canción, con el permiso de la carpeta que dio el selector.
 */
class LocalMusicSource(private val context: Context, private val options: suspend () -> LocalOptions) {
    private val resolver get() = context.contentResolver

    private fun albumArt(albumId: Long) = "content://media/external/audio/albumart/$albumId"

    suspend fun tracks(selection: String? = null, args: Array<String>? = null, sort: String = MediaStore.Audio.Media.TITLE + " COLLATE NOCASE"): List<Track> =
        withContext(Dispatchers.IO) {
            val o = options()
            val cols = arrayOf(
                MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ARTIST_ID, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.TRACK, MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.YEAR,
            )
            val sels = mutableListOf(MediaStore.Audio.Media.IS_MUSIC + " != 0")
            val allArgs = mutableListOf<String>()
            if (o.folder.isNotEmpty()) { sels += MediaStore.Audio.Media.RELATIVE_PATH + " LIKE ?"; allArgs += o.folder.replace("%", "") + "%" }
            if (o.skipShort) sels += MediaStore.Audio.Media.DURATION + " >= 30000"
            if (selection != null) { sels += selection; allArgs += args.orEmpty() }
            resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols, sels.joinToString(" AND ") { "($it)" }, allArgs.toTypedArray(), sort)?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        val id = c.getLong(0)
                        val albumId = c.getLong(5)
                        val trackRaw = c.getInt(7) // codificado: disco*1000 + pista
                        add(Track(
                            id = LOCAL + id, title = c.str(1) ?: text(R.string.unknown), artist = c.artist(2),
                            artistId = LOCAL + c.getLong(3), album = c.str(4) ?: text(R.string.unknown_album), albumId = LOCAL + albumId,
                            durationMs = c.getLong(6), trackNo = (trackRaw % 1000).takeIf { it > 0 }, disc = (trackRaw / 1000).takeIf { it > 0 },
                            cover = albumArt(albumId),
                            uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                            format = c.str(8)?.substringAfter('/'),
                        ).also { years[albumId] = c.getInt(9) })
                    }
                }
            }.orEmpty()
        }

    private val years = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    suspend fun albums(artistId: Long? = null): List<Album> = albumsOf(
        artistId?.let { tracks(MediaStore.Audio.Media.ARTIST_ID + " = ?", arrayOf("$it")) } ?: tracks())

    private fun albumsOf(tracks: List<Track>): List<Album> = tracks.groupBy { it.albumId }.map { (albumId, t) ->
        val first = t.first()
        val raw = albumId?.removePrefix(LOCAL)?.toLongOrNull() ?: 0L
        Album(albumId ?: "", first.album, first.artist, first.artistId, years[raw]?.takeIf { it > 0 }, first.cover, t.size,
            (t.sumOf { it.durationMs } / 1000).toInt())
    }.sortedBy { it.title.lowercase() }

    suspend fun artists(): List<Artist> {
        val albums = albums()
        return albums.groupBy { it.artistId }.map { (id, a) -> Artist(id ?: "", a.first().artist, a.size, a.first().cover) }
            .sortedBy { it.name.lowercase() }
    }

    suspend fun album(id: Long): AlbumDetail? {
        val tracks = tracks(MediaStore.Audio.Media.ALBUM_ID + " = ?", arrayOf("$id"), MediaStore.Audio.Media.TRACK)
        val album = albumsOf(tracks).firstOrNull() ?: return null
        return AlbumDetail(album, tracks)
    }

    /**
     * Letra de una canción del teléfono: el .lrc (sincronizada) o el .txt con el mismo nombre, en su
     * carpeta. Solo con permiso de carpeta (los archivos de texto no se pueden leer con el de audio).
     */
    suspend fun lyrics(id: Long): Lyrics? = withContext(Dispatchers.IO) {
        sideLyrics(id) ?: embeddedLyrics(id)
    }

    /** La letra guardada dentro del propio archivo (basta el permiso de audio). */
    private fun embeddedLyrics(id: Long): Lyrics? = suspendRunCatching {
        resolver.openFileDescriptor(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), "r")?.use { fd ->
            java.io.FileInputStream(fd.fileDescriptor).channel.use { ch -> EmbeddedLyrics.read(ChannelBytes(ch)) }
        }
    }.getOrNull()?.let { text -> Lrc.parse(text) }

    private suspend fun sideLyrics(id: Long): Lyrics? {
        val o = options()
        if (!o.lyrics) return null
        val tree = o.tree?.let(Uri::parse) ?: return null
        val cols = arrayOf(MediaStore.Audio.Media.RELATIVE_PATH, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.VOLUME_NAME)
        val (rel, name, volume) = resolver.query(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), cols, null, null, null)?.use { c ->
            if (c.moveToFirst()) Triple(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2).orEmpty()) else null
        } ?: return null
        val vol = if (volume == MediaStore.VOLUME_EXTERNAL_PRIMARY || volume.isEmpty()) "primary" else volume.uppercase()
        val base = name.substringBeforeLast('.')
        for (ext in listOf("lrc", "txt")) {
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, "$vol:$rel$base.$ext")
            val text = suspendRunCatching { resolver.openInputStream(doc)?.use { it.readBytes().decodeToString() } }.getOrNull() ?: continue
            Lrc.parse(text)?.let { return it }
        }
        return null
    }

    suspend fun artist(id: Long): ArtistDetail? {
        val artist = artists().firstOrNull { it.id == LOCAL + id } ?: return null
        val albums = albums(id).sortedByDescending { it.year ?: 0 }
        val top = tracks(MediaStore.Audio.Media.ARTIST_ID + " = ?", arrayOf("$id")).take(10)
        return ArtistDetail(artist, albums.firstOrNull()?.cover, albums, top, emptyList())
    }

    /** Carpeta del selector ("primary:Music/Rock") como ruta relativa de MediaStore ("Music/Rock/"). */
    companion object {
        fun folderOf(tree: Uri): String {
            val id = DocumentsContract.getTreeDocumentId(tree)
            val path = id.substringAfter(':', "")
            return if (path.isEmpty()) "" else path.trimEnd('/') + "/"
        }
    }

    private fun Cursor.str(i: Int) = getString(i)?.takeIf { it.isNotBlank() }
    private fun Cursor.artist(i: Int) = str(i)?.takeIf { it != "<unknown>" } ?: text(R.string.unknown_artist)
}
