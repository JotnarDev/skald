package dev.jotnar.skald.data.music

import kotlinx.serialization.Serializable

/**
 * Modelo común para música del servidor y del teléfono. Los ids llevan prefijo de origen:
 * "srv:<id del servidor>" o "local:<id de MediaStore>", así el repositorio sabe a quién preguntar.
 */
enum class Origin { Server, Local }

fun originOf(id: String) = if (id.startsWith(LOCAL)) Origin.Local else Origin.Server
fun rawId(id: String) = id.substringAfter(':')
const val SRV = "srv:"
const val LOCAL = "local:"

@Serializable data class Artist(val id: String, val name: String, val albumCount: Int, val cover: String?)

@Serializable data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val year: Int?,
    val cover: String?,
    val songCount: Int,
    val durationSec: Int,
    /** Fecha en que se añadió al servidor (ISO 8601, ordena como texto). */
    val added: String? = null,
)

@Serializable data class Track(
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
    /** ReplayGain del servidor (null si no lo tiene). */
    val gain: Gain? = null,
)

/** Nivelado de volumen (ReplayGain): ganancia en dB y pico (1.0 = 0 dBFS) de la canción y del álbum. */
@Serializable data class Gain(val track: Float? = null, val album: Float? = null, val trackPeak: Float? = null, val albumPeak: Float? = null)

/** Un artista de la canción (con varios artistas, cada uno por separado). */
@Serializable data class ArtistRef(val id: String, val name: String)

@Serializable data class AlbumDetail(val album: Album, val tracks: List<Track>)

@Serializable data class ArtistDetail(
    val artist: Artist,
    /** Imagen grande para la cabecera cuadrada (Last.fm/Spotify vía Navidrome, o la portada de un álbum). */
    val image: String?,
    val albums: List<Album>,
    val topTracks: List<Track>,
    val similar: List<Artist>,
    /** MusicBrainz: sirve para buscar el logo de la banda sin confundir nombres. */
    val mbid: String? = null,
    val starred: Boolean = false,
)

/** Favoritos del servidor (estrella en Navidrome). */
data class Starred(val artists: List<Artist>, val albums: List<Album>, val tracks: List<Track>)

/** Lista de reproducción del servidor. [editable]: solo las propias (las de otros usuarios se pueden escuchar). */
@Serializable data class Playlist(
    val id: String,
    val name: String,
    val comment: String?,
    val owner: String?,
    val songCount: Int,
    val durationSec: Int,
    val cover: String?,
    val editable: Boolean,
    val changed: String? = null,
)

@Serializable data class PlaylistDetail(val playlist: Playlist, val tracks: List<Track>)

/** Letra: sincronizada (líneas con milisegundo de inicio) o simple. */
/** [source]: de dónde salió si no es del servidor ni del teléfono (p. ej. "LRCLIB"). */
@Serializable data class Lyrics(val synced: Boolean, val lines: List<LyricLine>, val source: String? = null)
@Serializable data class LyricLine(val startMs: Long?, val text: String)

/** Qué fuentes mostrar en la biblioteca (chips "All sources / Server / This phone"). */
enum class SourceFilter { All, Server, Local }

/** Resultado de búsqueda de música (servidor + teléfono). */
data class MusicResults(val artists: List<Artist> = emptyList(), val albums: List<Album> = emptyList(), val tracks: List<Track> = emptyList())

/** ¿Contiene [q] sin distinguir mayúsculas ni acentos? */
fun String.matches(q: String): Boolean {
    fun n(s: String) = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    return n(this).contains(n(q))
}

/** Detalles de la canción que suena (pantalla "Details" y corazón del reproductor). */
data class SongInfo(
    val starred: Boolean, val format: String?, val bitRate: Int?, val year: Int?,
    val artists: List<ArtistRef> = emptyList(),
    val composer: String? = null,
    val genre: String? = null,
    val bitDepth: Int? = null,
    val sampleRate: Int? = null,
    val gain: Gain? = null,
    /** Estrellas del usuario (0 = sin valorar). */
    val rating: Int = 0,
)

/** Una canción del servidor con lo que miran las listas inteligentes. */
@Serializable data class SongMeta(
    val track: Track,
    val starred: Boolean = false,
    val rating: Int = 0,
    val plays: Long = 0,
    val lastPlayed: Long? = null,
    val added: Long? = null,
    val year: Int? = null,
    val genre: String? = null,
    /** Bytes del archivo, para calcular cuánto ocupa descargarlo. */
    val size: Long? = null,
)
