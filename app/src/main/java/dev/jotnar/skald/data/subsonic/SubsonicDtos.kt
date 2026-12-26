package dev.jotnar.skald.data.subsonic

import kotlinx.serialization.Serializable

// Solo los campos que usa la app; el resto se ignora (Json { ignoreUnknownKeys = true }).

@Serializable data class SArtistIndex(val index: List<SIndex> = emptyList())
@Serializable data class SIndex(val name: String = "", val artist: List<SArtist> = emptyList())
@Serializable data class SArtist(
    val id: String,
    val name: String = "",
    val coverArt: String? = null,
    val albumCount: Int = 0,
    val artistImageUrl: String? = null,
    val starred: String? = null,
    val musicBrainzId: String? = null,
    val album: List<SAlbum> = emptyList(),
)
@Serializable data class SAlbumList(val album: List<SAlbum> = emptyList())
@Serializable data class SAlbum(
    val id: String,
    val name: String = "",
    val artist: String = "",
    val artistId: String? = null,
    val displayArtist: String? = null,
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val created: String? = null,
    val year: Int? = null,
    val song: List<SSong> = emptyList(),
)
@Serializable data class SSong(
    val id: String,
    val title: String = "",
    val album: String = "",
    val albumId: String? = null,
    val artist: String = "",
    val artistId: String? = null,
    val displayArtist: String? = null,
    val track: Int? = null,
    val discNumber: Int? = null,
    val duration: Int = 0,
    val coverArt: String? = null,
    val suffix: String? = null,
    /** Bytes del archivo original. */
    val size: Long? = null,
    /** Fecha en que se marcó como favorita (null = no lo es). */
    val starred: String? = null,
    val bitRate: Int? = null,
    val year: Int? = null,
    // OpenSubsonic (Navidrome): varios artistas, compositor, género, calidad y nivelado de volumen.
    val artists: List<SRef> = emptyList(),
    val displayComposer: String? = null,
    val genre: String? = null,
    val bitDepth: Int? = null,
    val samplingRate: Int? = null,
    val replayGain: SReplayGain? = null,
    // Para las listas inteligentes: reproducciones, última vez, añadida y estrellas del usuario.
    val playCount: Long? = null,
    val played: String? = null,
    val created: String? = null,
    val userRating: Int? = null,
)
@Serializable data class SRef(val id: String = "", val name: String = "")
@Serializable data class SReplayGain(
    val trackGain: Float? = null, val albumGain: Float? = null,
    val trackPeak: Float? = null, val albumPeak: Float? = null,
)
@Serializable data class SSimilar(val song: List<SSong> = emptyList())
@Serializable data class SSongs(val song: List<SSong> = emptyList())
@Serializable data class SSearch3(val artist: List<SArtist> = emptyList(), val album: List<SAlbum> = emptyList(), val song: List<SSong> = emptyList())
@Serializable data class SArtistInfo(
    val musicBrainzId: String? = null,
    val largeImageUrl: String? = null,
    val mediumImageUrl: String? = null,
    val similarArtist: List<SArtist> = emptyList(),
)
@Serializable data class SLyricsList(val structuredLyrics: List<SStructuredLyrics> = emptyList())
@Serializable data class SStructuredLyrics(val synced: Boolean = false, val line: List<SLine> = emptyList(), val lang: String? = null)
@Serializable data class SLine(val start: Long? = null, val value: String = "")
@Serializable data class SPlaylists(val playlist: List<SPlaylist> = emptyList())
@Serializable data class SPlaylist(
    val id: String,
    val name: String = "",
    val comment: String? = null,
    val owner: String? = null,
    val public: Boolean = false,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val changed: String? = null,
    val entry: List<SSong> = emptyList(),
)
@Serializable data class SStarred2(val artist: List<SArtist> = emptyList(), val album: List<SAlbum> = emptyList(), val song: List<SSong> = emptyList())
