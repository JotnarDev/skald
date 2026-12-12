package dev.jotnar.skald.data.music

/**
 * Modelo común para música del servidor y del teléfono. Los ids llevan prefijo de origen:
 * "srv:<id del servidor>" o "local:<id de MediaStore>", así el repositorio sabe a quién preguntar.
 */
enum class Origin { Server, Local }

fun originOf(id: String) = if (id.startsWith(LOCAL)) Origin.Local else Origin.Server
fun rawId(id: String) = id.substringAfter(':')
const val SRV = "srv:"
const val LOCAL = "local:"

data class Artist(val id: String, val name: String, val albumCount: Int, val cover: String?)

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val year: Int?,
    val cover: String?,
    val songCount: Int,
    val durationSec: Int,
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val album: String,
    val albumId: String?,
    val durationMs: Long,
    val trackNo: Int?,
    val disc: Int?,
    val cover: String?,
    /** Dirección de reproducción SIN credenciales (las añade el interceptor al pedirla). */
    val uri: String,
    val format: String? = null,
)

data class AlbumDetail(val album: Album, val tracks: List<Track>)

data class ArtistDetail(
    val artist: Artist,
    /** Imagen grande para la cabecera cuadrada (Last.fm/Spotify vía Navidrome, o la portada de un álbum). */
    val image: String?,
    val albums: List<Album>,
    val topTracks: List<Track>,
    val similar: List<Artist>,
)

/** Letra: sincronizada (líneas con milisegundo de inicio) o simple. */
data class Lyrics(val synced: Boolean, val lines: List<LyricLine>)
data class LyricLine(val startMs: Long?, val text: String)

/** Qué fuentes mostrar en la biblioteca (chips "All sources / Server / This phone"). */
enum class SourceFilter { All, Server, Local }
