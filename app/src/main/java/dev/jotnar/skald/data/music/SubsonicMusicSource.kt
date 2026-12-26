package dev.jotnar.skald.data.music

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.sources.MusicServerAccount
import dev.jotnar.skald.data.subsonic.SAlbum
import dev.jotnar.skald.data.subsonic.SAlbumList
import dev.jotnar.skald.data.subsonic.SArtist
import dev.jotnar.skald.data.subsonic.SArtistIndex
import dev.jotnar.skald.data.subsonic.SArtistInfo
import dev.jotnar.skald.data.subsonic.SStarred2
import dev.jotnar.skald.data.subsonic.SLyricsList
import dev.jotnar.skald.data.subsonic.SPlaylist
import dev.jotnar.skald.data.subsonic.SPlaylists
import dev.jotnar.skald.data.subsonic.SSong
import dev.jotnar.skald.data.subsonic.SReplayGain
import dev.jotnar.skald.data.subsonic.SSimilar
import dev.jotnar.skald.data.subsonic.SSearch3
import dev.jotnar.skald.data.subsonic.SSongs
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

private val MEDIA_METHODS = setOf("stream", "download", "getCoverArt")

/** /rest/stream, /rest/download o /rest/getCoverArt (con o sin ".view"). */
internal fun isSubsonicMedia(url: HttpUrl): Boolean {
    val s = url.pathSegments
    return s.size >= 2 && s[s.size - 2] == "rest" && s.last().removeSuffix(".view") in MEDIA_METHODS
}

/**
 * Biblioteca de un servidor Subsonic/OpenSubsonic. Las URLs de portadas y audio que genera no llevan
 * credenciales: [dev.jotnar.skald.core.net.SubsonicMediaAuth] las añade al pedirlas.
 */
class SubsonicMusicSource(
    private val client: SubsonicClient,
    private val json: Json,
    val account: MusicServerAccount,
    private val auth: SubsonicAuth,
) {
    val base: HttpUrl = account.url.toHttpUrl()

    /**
     * Firma una URL de este servidor para portadas y audio. null si no es de este servidor o si pide otra cosa:
     * una URL que llegue de fuera (cola, copia importada) nunca puede borrar ni cambiar nada en tu nombre.
     */
    fun authorize(url: HttpUrl): HttpUrl? {
        if (url.host != base.host || url.port != base.port || !isSubsonicMedia(url)) return null
        if (url.queryParameter("u") != null || url.queryParameter("apiKey") != null) return null
        return url.newBuilder().apply {
            (SubsonicAuth.params(auth) + listOf("v" to SubsonicClient.API_VERSION, "c" to SubsonicClient.CLIENT))
                .forEach { (k, v) -> addQueryParameter(k, v) }
        }.build()
    }
    private val formPost = "formPost" in account.extensions

    private suspend fun <T> get(method: String, key: String, s: DeserializationStrategy<T>, vararg params: Pair<String, String>): T? {
        val r: JsonObject = client.call(base, auth, method, params.toList(), formPost)
        return r[key]?.let { json.decodeFromJsonElement(s, it) }
    }

    suspend fun artists(): List<Artist> =
        get("getArtists", "artists", SArtistIndex.serializer())?.index.orEmpty().flatMap { it.artist }.map { it.toArtist() }

    /** Todos los álbumes por nombre, en páginas de 500 (máximo de la API). */
    suspend fun albums(): List<Album> {
        val out = mutableListOf<Album>()
        var offset = 0
        while (true) {
            val page = get("getAlbumList2", "albumList2", SAlbumList.serializer(),
                "type" to "alphabeticalByName", "size" to "500", "offset" to "$offset")?.album.orEmpty()
            out += page.map { it.toAlbum() }
            if (page.size < 500 || offset > 50_000) break
            offset += 500
        }
        return out
    }

    /** Listas del servidor: "newest" (añadidos), "recent" (escuchados), "frequent", "random"… */
    suspend fun albumList(type: String, size: Int = 20): List<Album> =
        get("getAlbumList2", "albumList2", SAlbumList.serializer(), "type" to type, "size" to "$size")?.album.orEmpty().map { it.toAlbum() }

    suspend fun album(id: String): AlbumDetail? = get("getAlbum", "album", SAlbum.serializer(), "id" to id)?.let { a ->
        AlbumDetail(a.toAlbum(), a.song.sortedWith(compareBy({ it.discNumber ?: 1 }, { it.track ?: 0 })).map { it.toTrack() })
    }

    suspend fun artist(id: String): ArtistDetail? {
        val a = get("getArtist", "artist", SArtist.serializer(), "id" to id) ?: return null
        val info = suspendRunCatching { get("getArtistInfo2", "artistInfo2", SArtistInfo.serializer(), "id" to id, "count" to "12") }.getOrNull()
        val top = suspendRunCatching {
            get("getTopSongs", "topSongs", SSongs.serializer(), "artist" to a.name, "count" to "10")?.song.orEmpty()
        }.getOrDefault(emptyList())
        val albums = a.album.map { it.toAlbum() }.sortedByDescending { it.year ?: 0 }
        val image = info?.largeImageUrl?.takeIf { it.isNotBlank() && !it.contains("2a96cbd8b46e442fc41c2b86b821562f") } // estrella vacía de Last.fm
            ?: a.artistImageUrl?.takeIf { it.isNotBlank() }
            ?: albums.firstOrNull()?.cover
        return ArtistDetail(
            a.toArtist(), image, albums, top.map { it.toTrack() }, info?.similarArtist.orEmpty().map { it.toArtist() },
            mbid = (a.musicBrainzId ?: info?.musicBrainzId)?.takeIf { it.isNotBlank() }, starred = a.starred != null,
        )
    }

    suspend fun search(q: String): MusicResults {
        val r = get("search3", "searchResult3", SSearch3.serializer(), "query" to q, "artistCount" to "8", "albumCount" to "20", "songCount" to "30")
            ?: return MusicResults()
        return MusicResults(r.artist.map { it.toArtist() }, r.album.map { it.toAlbum() }, r.song.map { it.toTrack() })
    }

    // --- Listas de reproducción ---
    // Solo cambian el servidor cuando el usuario lo pide desde la app (crear, renombrar, añadir, quitar, ordenar, borrar).

    suspend fun playlists(): List<Playlist> =
        get("getPlaylists", "playlists", SPlaylists.serializer())?.playlist.orEmpty().map { it.toPlaylist() }

    suspend fun playlist(id: String): PlaylistDetail? = get("getPlaylist", "playlist", SPlaylist.serializer(), "id" to id)?.let { p ->
        PlaylistDetail(p.toPlaylist(), p.entry.map { it.toTrack() })
    }

    /** Crea una lista con esas canciones (ids del servidor, sin prefijo). Devuelve su id. */
    suspend fun createPlaylist(name: String, songIds: List<String>): String? {
        val r: JsonObject = client.call(base, auth, "createPlaylist", listOf("name" to name) + songIds.map { "songId" to it }, formPost)
        return r["playlist"]?.let { json.decodeFromJsonElement(SPlaylist.serializer(), it).id }
    }

    /** Cambia nombre, añade canciones al final y/o quita por posición (0 = primera). */
    suspend fun updatePlaylist(id: String, name: String? = null, add: List<String> = emptyList(), removeIndexes: List<Int> = emptyList()) {
        val params = buildList {
            add("playlistId" to id)
            name?.let { add("name" to it) }
            add.forEach { add("songIdToAdd" to it) }
            removeIndexes.forEach { add("songIndexToRemove" to "$it") }
        }
        client.call(base, auth, "updatePlaylist", params, formPost)
    }

    /** Sustituye todas las canciones (la API no tiene "mover"; así se guarda un nuevo orden). */
    suspend fun replacePlaylistSongs(id: String, songIds: List<String>) {
        client.call(base, auth, "createPlaylist", listOf("playlistId" to id) + songIds.map { "songId" to it }, formPost)
    }

    suspend fun deletePlaylist(id: String) {
        client.call(base, auth, "deletePlaylist", listOf("id" to id), formPost)
    }

    suspend fun randomTracks(size: Int = 100): List<Track> =
        get("getRandomSongs", "randomSongs", SSongs.serializer(), "size" to "$size")?.song.orEmpty().map { it.toTrack() }

    suspend fun lyrics(trackId: String): Lyrics? {
        if ("songLyrics" !in account.extensions) return null
        val list = get("getLyricsBySongId", "lyricsList", SLyricsList.serializer(), "id" to trackId)?.structuredLyrics.orEmpty()
        val best = list.firstOrNull { it.synced } ?: list.firstOrNull() ?: return null
        if (best.line.isEmpty()) return null
        return Lyrics(best.synced, best.line.map { LyricLine(if (best.synced) it.start else null, it.value) })
    }

    /** Datos de una canción (favorita, formato, bitrate). */
    suspend fun song(id: String): SongInfo? = get("getSong", "song", SSong.serializer(), "id" to id)?.let {
        SongInfo(
            starred = it.starred != null, format = it.suffix, bitRate = it.bitRate, year = it.year,
            artists = it.artists.filter { a -> a.id.isNotBlank() }.map { a -> ArtistRef(SRV + a.id, a.name) },
            composer = it.displayComposer?.takeIf { c -> c.isNotBlank() },
            genre = it.genre?.takeIf { g -> g.isNotBlank() },
            bitDepth = it.bitDepth?.takeIf { b -> b > 0 }, sampleRate = it.samplingRate?.takeIf { r -> r > 0 },
            gain = it.replayGain?.toGain(),
            rating = it.userRating ?: 0,
        )
    }

    /** Estrellas de 0 (quitar) a 5. Solo cuando el usuario las toca. */
    suspend fun setRating(id: String, rating: Int) {
        client.call(base, auth, "setRating", listOf("id" to id, "rating" to "${rating.coerceIn(0, 5)}"), formPost)
    }

    /**
     * Todas las canciones con lo que piden las listas inteligentes, de [page] en [page] (search3 con
     * búsqueda vacía, que Navidrome entiende como "todo").
     */
    suspend fun allSongs(page: Int = 500): List<SongMeta> {
        val out = ArrayList<SongMeta>()
        var offset = 0
        while (true) {
            val r = get("search3", "searchResult3", SSearch3.serializer(),
                "query" to "", "artistCount" to "0", "albumCount" to "0", "songCount" to "$page", "songOffset" to "$offset")
                ?: break
            r.song.forEach { s ->
                out += SongMeta(
                    s.toTrack(), starred = s.starred != null, rating = s.userRating ?: 0, plays = s.playCount ?: 0,
                    lastPlayed = s.played?.let(::isoMillis), added = s.created?.let(::isoMillis), year = s.year?.takeIf { it > 0 },
                    genre = s.genre?.takeIf { it.isNotBlank() }, size = s.size,
                )
            }
            if (r.song.size < page) break
            offset += page
        }
        return out
    }

    /** Marca o desmarca como favorita (solo cuando el usuario toca el corazón). [param]: id, albumId o artistId. */
    suspend fun setStarred(id: String, on: Boolean, param: String = "id") {
        client.call(base, auth, if (on) "star" else "unstar", listOf(param to id), formPost)
    }

    suspend fun starred(): Starred = get("getStarred2", "starred2", SStarred2.serializer()).let { r ->
        Starred(r?.artist.orEmpty().map { it.toArtist() }, r?.album.orEmpty().map { it.toAlbum() }, r?.song.orEmpty().map { it.toTrack() })
    }

    /** Navidrome: submission=false marca "sonando ahora"; true cuenta la reproducción. */
    suspend fun scrobble(trackId: String, submission: Boolean) {
        client.call(base, auth, "scrobble", listOf("id" to trackId, "submission" to "$submission"), formPost)
    }

    fun coverUrl(coverArt: String?, size: Int = 600): String? = coverArt?.let {
        base.newBuilder().addPathSegment("rest").addPathSegment("getCoverArt")
            .addQueryParameter("id", it).addQueryParameter("size", "$size").build().toString()
    }

    fun streamUrl(id: String): String = base.newBuilder().addPathSegment("rest").addPathSegment("stream")
        .addQueryParameter("id", id).build().toString()

    private fun SArtist.toArtist() = Artist(SRV + id, name, albumCount, coverUrl(coverArt, 300) ?: artistImageUrl)
    private fun SAlbum.toAlbum() = Album(SRV + id, name, displayArtist ?: artist, artistId?.let { SRV + it }, year?.takeIf { it > 0 }, coverUrl(coverArt), songCount, duration, created)
    private fun SPlaylist.toPlaylist() = Playlist(
        SRV + id, name, comment?.takeIf { it.isNotBlank() }, owner, songCount, duration, coverUrl(coverArt ?: "pl-$id"),
        // Con clave de API no siempre se sabe el usuario: se deja editar y el servidor decide.
        editable = owner == null || account.username.isBlank() || owner.equals(account.username, ignoreCase = true),
        changed = changed,
    )

    private fun SSong.toTrack() = Track(
        SRV + id, title, displayArtist ?: artist, artistId?.let { SRV + it }, album, albumId?.let { SRV + it },
        duration * 1000L, track, discNumber, coverUrl(coverArt), streamUrl(id), suffix,
        gain = replayGain?.toGain(),
    )

    private fun SReplayGain.toGain() = Gain(trackGain, albumGain, trackPeak, albumPeak).takeIf { it.track != null || it.album != null }

    /**
     * Canciones parecidas a una canción, álbum o artista ([id] de cualquiera de ellos). Navidrome las
     * saca de Last.fm; si no tiene, devuelve una lista vacía.
     */
    suspend fun similar(id: String, count: Int = 50): List<Track> =
        get("getSimilarSongs", "similarSongs", SSimilar.serializer(), "id" to id, "count" to "$count")?.song.orEmpty().map { it.toTrack() }

    /** Canciones de un género, al azar (para completar un mix). */
    suspend fun genreTracks(genre: String, count: Int = 50): List<Track> =
        get("getRandomSongs", "randomSongs", SSongs.serializer(), "size" to "$count", "genre" to genre)?.song.orEmpty().map { it.toTrack() }

    /** Las más escuchadas de un artista (por nombre). */
    suspend fun topSongs(artist: String, count: Int = 20): List<Track> =
        get("getTopSongs", "topSongs", SSongs.serializer(), "artist" to artist, "count" to "$count")?.song.orEmpty().map { it.toTrack() }
}

/** "2024-03-01T10:20:30.123Z" → milisegundos (null si no se entiende). */
internal fun isoMillis(s: String): Long? = suspendRunCatching { java.time.Instant.parse(s).toEpochMilli() }.getOrNull()
    ?: suspendRunCatching { java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrNull()
