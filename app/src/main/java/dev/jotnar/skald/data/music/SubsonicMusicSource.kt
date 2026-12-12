package dev.jotnar.skald.data.music

import dev.jotnar.skald.data.sources.MusicServerAccount
import dev.jotnar.skald.data.subsonic.SAlbum
import dev.jotnar.skald.data.subsonic.SAlbumList
import dev.jotnar.skald.data.subsonic.SArtist
import dev.jotnar.skald.data.subsonic.SArtistIndex
import dev.jotnar.skald.data.subsonic.SArtistInfo
import dev.jotnar.skald.data.subsonic.SLyricsList
import dev.jotnar.skald.data.subsonic.SSong
import dev.jotnar.skald.data.subsonic.SSearch3
import dev.jotnar.skald.data.subsonic.SSongs
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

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

    /** Firma una URL de este servidor (/rest/…) para portadas y audio. null si no es de este servidor. */
    fun authorize(url: HttpUrl): HttpUrl? {
        if (url.host != base.host || url.port != base.port || "rest" !in url.pathSegments) return null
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
        val info = runCatching { get("getArtistInfo2", "artistInfo2", SArtistInfo.serializer(), "id" to id, "count" to "12") }.getOrNull()
        val top = runCatching {
            get("getTopSongs", "topSongs", SSongs.serializer(), "artist" to a.name, "count" to "10")?.song.orEmpty()
        }.getOrDefault(emptyList())
        val albums = a.album.map { it.toAlbum() }.sortedByDescending { it.year ?: 0 }
        val image = info?.largeImageUrl?.takeIf { it.isNotBlank() && !it.contains("2a96cbd8b46e442fc41c2b86b821562f") } // estrella vacía de Last.fm
            ?: a.artistImageUrl?.takeIf { it.isNotBlank() }
            ?: albums.firstOrNull()?.cover
        return ArtistDetail(a.toArtist(), image, albums, top.map { it.toTrack() }, info?.similarArtist.orEmpty().map { it.toArtist() })
    }

    suspend fun search(q: String): MusicResults {
        val r = get("search3", "searchResult3", SSearch3.serializer(), "query" to q, "artistCount" to "8", "albumCount" to "20", "songCount" to "30")
            ?: return MusicResults()
        return MusicResults(r.artist.map { it.toArtist() }, r.album.map { it.toAlbum() }, r.song.map { it.toTrack() })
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
    private fun SAlbum.toAlbum() = Album(SRV + id, name, displayArtist ?: artist, artistId?.let { SRV + it }, year?.takeIf { it > 0 }, coverUrl(coverArt), songCount, duration)
    private fun SSong.toTrack() = Track(
        SRV + id, title, displayArtist ?: artist, artistId?.let { SRV + it }, album, albumId?.let { SRV + it },
        duration * 1000L, track, discNumber, coverUrl(coverArt), streamUrl(id), suffix,
    )
}
