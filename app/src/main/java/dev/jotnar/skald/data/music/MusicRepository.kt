package dev.jotnar.skald.data.music

import dev.jotnar.skald.data.cache.NothingSaved
import dev.jotnar.skald.data.cache.savedOnly
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.MutableSharedFlow
import dev.jotnar.skald.data.cache.DiskCache
import dev.jotnar.skald.data.sources.AccountStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import dev.jotnar.skald.data.subsonic.SubsonicAuth
import dev.jotnar.skald.data.subsonic.SubsonicClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.text.Collator

private const val SOURCE = "music"

/**
 * Une la biblioteca del servidor y la del teléfono. Guarda en memoria las listas grandes
 * (álbumes, artistas) hasta que se pide refrescar; el detalle se pide siempre al origen.
 */
class MusicRepository(
    private val accountsRef: AccountStore,
    private val client: SubsonicClient,
    private val json: Json,
    val local: LocalMusicSource,
    scope: CoroutineScope,
    private val disk: DiskCache,
    localOptions: kotlinx.coroutines.flow.Flow<dev.jotnar.skald.data.settings.LocalOptions> = kotlinx.coroutines.flow.emptyFlow(),
) {
    /** Cambian la carpeta o los filtros del teléfono: la lista en memoria deja de valer. */
    val localChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    init {
        scope.launch {
            localOptions.drop(1).collect {
                mutex.withLock { cache = cache - Origin.Local }
                localChanged.tryEmit(Unit)
            }
        }
    }

    /** Fuente del servidor conectado (null si no hay cuenta). */
    val server: StateFlow<SubsonicMusicSource?> = accountsRef.musicServerCore.map { a ->
        a ?: return@map null
        val secret = accountsRef.musicSecret(a) ?: return@map null
        val auth = if (a.useApiKey) SubsonicAuth.ApiKey(secret) else SubsonicAuth.Password(a.username, secret, a.legacyAuth)
        SubsonicMusicSource(client, json, a, auth)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val mutex = Mutex()
    private var cache: Map<Origin, Pair<List<Album>, List<Artist>>> = emptyMap()
    private val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }

    /** Al arrancar la cuenta tarda unos milisegundos en cargarse (secreto cifrado): se espera si existe. */
    private suspend fun server(): SubsonicMusicSource? {
        server.value?.let { return it }
        if (accountsRef.musicServer.first() == null) return null
        return withTimeoutOrNull(3_000) { server.first { it != null } }
    }

    /** Si hay servidor de música; recién abierta la app, espera a que se lea la cuenta. */
    suspend fun hasServer() = server() != null

    suspend fun albums(filter: SourceFilter, includeLocal: Boolean, refresh: Boolean = false): List<Album> =
        load(filter, includeLocal, refresh) { it.first }.sortedWith(compareBy(collator) { it.title })

    suspend fun artists(filter: SourceFilter, includeLocal: Boolean, refresh: Boolean = false): List<Artist> =
        load(filter, includeLocal, refresh) { it.second }.sortedWith(compareBy(collator) { it.name })

    private suspend fun <T> load(filter: SourceFilter, includeLocal: Boolean, refresh: Boolean, pick: (Pair<List<Album>, List<Artist>>) -> List<T>): List<T> = coroutineScope {
        val origins = buildList {
            if (filter != SourceFilter.Local && server() != null) add(Origin.Server)
            if (filter != SourceFilter.Server && includeLocal) add(Origin.Local)
        }
        origins.map { o -> async { pick(cached(o, refresh)) } }.flatMap { it.await() }
    }

    private suspend fun cached(origin: Origin, refresh: Boolean): Pair<List<Album>, List<Artist>> {
        // Lo guardado no espera a quien esté pidiendo al servidor, ni se queda en memoria: si no, ya no
        // se volvería a pedir.
        if (savedOnly()) return cache[origin] ?: fetchLibrary(origin)
        return mutex.withLock {
            cache[origin]?.takeIf { !refresh } ?: fetchLibrary(origin).also { cache = cache + (origin to it) }
        }
    }

    private suspend fun fetchLibrary(origin: Origin): Pair<List<Album>, List<Artist>> =
        coroutineScope {
            when (origin) {
                Origin.Server -> {
                    val s = server()!!
                    val a = async { disk.fetch(SOURCE, key(s, "albums"), ListSerializer(Album.serializer())) { s.albums() } }
                    val r = async { disk.fetch(SOURCE, key(s, "artists"), ListSerializer(Artist.serializer())) { s.artists() } }
                    a.await() to r.await()
                }
                Origin.Local -> { val a = async { local.albums() }; val r = async { local.artists() }; a.await() to r.await() }
            }
        }

    suspend fun album(id: String): AlbumDetail? = when (originOf(id)) {
        Origin.Server -> server()?.let { s ->
            try { disk.fetch(SOURCE, key(s, "album:$id"), AlbumDetail.serializer().nullable) { s.album(rawId(id)) } }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { downloadedAlbum(id) ?: throw e }
        }
        Origin.Local -> rawId(id).toLongOrNull()?.let { local.album(it) }
    }

    suspend fun artist(id: String): ArtistDetail? = when (originOf(id)) {
        Origin.Server -> server()?.let { s -> disk.fetch(SOURCE, key(s, "artist:$id"), ArtistDetail.serializer().nullable) { s.artist(rawId(id)) } }
        Origin.Local -> rawId(id).toLongOrNull()?.let { local.artist(it) }
    }

    // --- Listas de reproducción (solo del servidor) ---

    /** Avisa a las pantallas abiertas de que una lista cambió (o se borró). */
    val playlistsChanged = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 8)

    suspend fun playlists(): List<Playlist> = server()?.let { s ->
        disk.fetch(SOURCE, key(s, "playlists"), ListSerializer(Playlist.serializer())) { s.playlists() }
            .sortedWith(compareBy(collator) { it.name })
    }.orEmpty()

    suspend fun playlist(id: String): PlaylistDetail? = server()?.let { s ->
        disk.fetch(SOURCE, key(s, "playlist:$id"), PlaylistDetail.serializer().nullable) { s.playlist(rawId(id)) }
    }

    private suspend fun edit(id: String?, block: suspend (SubsonicMusicSource) -> Unit) {
        val s = server() ?: throw IllegalStateException(str(R.string.no_music_server_connected))
        block(s) // la copia en disco se renueva en la siguiente lectura (siempre se pregunta antes al servidor)
        playlistsChanged.tryEmit(id ?: "")
    }

    private fun serverIds(ids: List<String>) = ids.filter { originOf(it) == Origin.Server }.map { rawId(it) }

    /** Crea una lista con esas canciones (las del teléfono se ignoran: el servidor no las conoce). */
    suspend fun createPlaylist(name: String, trackIds: List<String>): String? {
        var created: String? = null
        edit(null) { s -> created = s.createPlaylist(name, serverIds(trackIds))?.let { SRV + it } }
        return created
    }

    suspend fun addToPlaylist(id: String, trackIds: List<String>) = edit(id) { it.updatePlaylist(rawId(id), add = serverIds(trackIds)) }
    suspend fun renamePlaylist(id: String, name: String) = edit(id) { it.updatePlaylist(rawId(id), name = name) }
    suspend fun removeFromPlaylist(id: String, index: Int) = edit(id) { it.updatePlaylist(rawId(id), removeIndexes = listOf(index)) }
    /** Guarda la lista tal cual queda tras editar (orden nuevo y canciones quitadas). */
    suspend fun savePlaylistSongs(id: String, trackIds: List<String>) = edit(id) { it.replacePlaylistSongs(rawId(id), serverIds(trackIds)) }
    suspend fun deletePlaylist(id: String) = edit(id) { it.deletePlaylist(rawId(id)) }

    /** Álbumes descargados (los rellena el grafo): ficha sin conexión aunque nunca se abriera. */
    var downloadedAlbum: (String) -> AlbumDetail? = { null }

    private fun key(s: SubsonicMusicSource, what: String) = "srv:${s.account.id}:${s.account.url}:$what"

    /** Álbumes escuchados hace poco (según el servidor). Vacío sin servidor. */
    suspend fun recentlyPlayed(size: Int = 20): List<Album> = server()?.let { s ->
        disk.fetch(SOURCE, key(s, "recent"), ListSerializer(Album.serializer())) { s.albumList("recent", size) }
    }.orEmpty()

    /** Álbumes añadidos hace poco al servidor. */
    suspend fun recentlyAdded(size: Int = 20): List<Album> = server()?.let { s ->
        disk.fetch(SOURCE, key(s, "newest"), ListSerializer(Album.serializer())) { s.albumList("newest", size) }
    }.orEmpty()

    /**
     * Busca en el servidor (search3) y en el teléfono. Si el servidor no responde, busca en la
     * copia guardada (álbumes y artistas; las canciones solo llegan del servidor).
     */
    suspend fun search(q: String, includeServer: Boolean, includeLocal: Boolean): MusicResults = coroutineScope {
        val srv = async {
            val s = if (includeServer) server() else null
            if (s == null) MusicResults() else try {
                s.search(q)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
                val albums = disk.get(key(s, "albums"), ListSerializer(Album.serializer())).orEmpty()
                val artists = disk.get(key(s, "artists"), ListSerializer(Artist.serializer())).orEmpty()
                if (albums.isEmpty() && artists.isEmpty()) throw e
                MusicResults(artists.filter { it.name.matches(q) }.take(8), albums.filter { it.title.matches(q) || it.artist.matches(q) }.take(20))
            }
        }
        val loc = async {
            if (!includeLocal) MusicResults() else suspendRunCatching {
                val (albums, artists) = cached(Origin.Local, false)
                val tracks = local.tracks().filter { it.title.matches(q) || it.artist.matches(q) }.take(30)
                MusicResults(artists.filter { it.name.matches(q) }.take(8), albums.filter { it.title.matches(q) || it.artist.matches(q) }.take(20), tracks)
            }.getOrDefault(MusicResults())
        }
        val a = srv.await(); val b = loc.await()
        MusicResults(a.artists + b.artists, a.albums + b.albums, a.tracks + b.tracks)
    }

    /** Para "Shuffle all": aleatorias del servidor y/o del teléfono. */
    suspend fun shuffleAll(filter: SourceFilter, includeLocal: Boolean): List<Track> = coroutineScope {
        val s = if (filter != SourceFilter.Local) async { suspendRunCatching { server()?.randomTracks(150) }.getOrNull().orEmpty() } else null
        val l = if (filter != SourceFilter.Server && includeLocal) async { local.tracks().shuffled().take(150) } else null
        (s?.await().orEmpty() + l?.await().orEmpty()).shuffled()
    }

    /** LRCLIB (lo pone el grafo); null si no hay cliente. */
    var lrcLib: LrcLib? = null
    private val lrcMisses = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * Letra del servidor o del teléfono; si no hay y [online] (ajuste "Find lyrics online"), de LRCLIB.
     * Lo encontrado en LRCLIB se guarda en disco y lo que no, se recuerda en esta sesión.
     */
    suspend fun lyrics(trackId: String, title: String = "", artist: String = "", album: String = "", durationMs: Long = 0, online: Boolean = false): Lyrics? {
        val own = if (originOf(trackId) == Origin.Server) suspendRunCatching { server()?.lyrics(rawId(trackId)) }.getOrNull()
            else suspendRunCatching { rawId(trackId).toLongOrNull()?.let { local.lyrics(it) } }.getOrNull()
        if (own != null || !online || title.isBlank() || artist.isBlank()) return own
        val lib = lrcLib ?: return null
        val key = "lrclib:$trackId"
        disk.get(key, Lyrics.serializer())?.let { return it }
        if (key in lrcMisses) return null
        val found = suspendRunCatching { lib.find(title, artist, album, (durationMs / 1000).toInt()) }.getOrNull()
        if (found != null) disk.put(key, Lyrics.serializer(), found) else lrcMisses += key
        return found
    }

    /**
     * Mix a partir de una canción, álbum o artista del servidor ([seedId] con prefijo): parecidas según
     * Navidrome y, si son pocas, las más escuchadas del artista y otras del mismo género. Sin [exclude].
     */
    suspend fun mix(seedId: String, artist: String?, genre: String?, exclude: Set<String> = emptySet(), size: Int = 25): List<Track> {
        val s = server() ?: return emptyList()
        if (originOf(seedId) != Origin.Server) return emptyList()
        val picked = LinkedHashMap<String, Track>()
        fun add(list: List<Track>) = list.forEach { t -> if (t.id !in exclude && t.id != seedId && picked.size < size * 2) picked.putIfAbsent(t.id, t) }
        add(suspendRunCatching { s.similar(rawId(seedId), size * 2) }.getOrDefault(emptyList()))
        if (picked.size < size && !artist.isNullOrBlank()) add(suspendRunCatching { s.topSongs(artist, 20) }.getOrDefault(emptyList()))
        if (picked.size < size && !genre.isNullOrBlank()) add(suspendRunCatching { s.genreTracks(genre, size) }.getOrDefault(emptyList()))
        if (picked.size < size) add(suspendRunCatching { s.randomTracks(size) }.getOrDefault(emptyList()))
        return mixOrder(picked.values.toList(), size)
    }

    /** null para canciones del teléfono o si el servidor no responde. */
    suspend fun songInfo(trackId: String): SongInfo? =
        if (originOf(trackId) == Origin.Server) suspendRunCatching { server()?.song(rawId(trackId)) }.getOrNull() else null

    suspend fun setStarred(trackId: String, on: Boolean) {
        if (originOf(trackId) == Origin.Server) { server()?.setStarred(rawId(trackId), on); touchSong(trackId) { it.copy(starred = on) } }
    }

    /** Estrellas (0 quita la valoración). Solo canciones del servidor. */
    suspend fun setRating(trackId: String, stars: Int) {
        if (originOf(trackId) != Origin.Server) return
        server()?.setRating(rawId(trackId), stars)
        touchSong(trackId) { it.copy(rating = stars) }
    }

    // --- Índice de canciones para las listas inteligentes ---

    private val songsMutex = Mutex()
    /** De qué servidor, cuándo se pidió y las canciones. */
    private var songs: Triple<String, Long, List<SongMeta>>? = null

    /**
     * Todas las canciones del servidor con reproducciones, fechas y estrellas. Se piden de nuevo si la
     * copia tiene más de [maxAgeMs] (las reproducciones cambian); sin conexión, la guardada.
     * Con [fromDisk] esa edad vale también para la copia del disco, de un arranque anterior: con una
     * biblioteca grande son muchas peticiones.
     */
    suspend fun songIndex(maxAgeMs: Long = 10 * 60_000L, fromDisk: Boolean = false): List<SongMeta> {
        val s = server() ?: return emptyList()
        val from = key(s, "songindex")
        val serializer = kotlinx.serialization.builtins.ListSerializer(SongMeta.serializer())
        if (savedOnly()) return songs?.takeIf { it.first == from }?.third ?: disk.get(from, serializer) ?: throw NothingSaved()
        return songsMutex.withLock {
            songs?.takeIf { it.first == from && System.currentTimeMillis() - it.second < maxAgeMs }?.let { return@withLock it.third }
            if (fromDisk) disk.savedAt(from)?.takeIf { System.currentTimeMillis() - it < maxAgeMs }?.let { at ->
                disk.get(from, serializer)?.let { songs = Triple(from, at, it); return@withLock it }
            }
            val list = disk.fetch(SOURCE, from, serializer) { s.allSongs() }
            songs = Triple(from, System.currentTimeMillis(), list)
            list
        }
    }

    /** Lo que el usuario acaba de cambiar (favorita, estrellas) se ve ya en las listas, sin esperar al índice. */
    private suspend fun touchSong(trackId: String, f: (SongMeta) -> SongMeta) = songsMutex.withLock {
        songs = songs?.let { (from, t, l) -> Triple(from, t, l.map { if (it.track.id == trackId) f(it) else it }) }
    }

    /** Artista favorito (solo del servidor). */
    suspend fun setArtistStarred(artistId: String, on: Boolean) {
        if (originOf(artistId) == Origin.Server) server()?.setStarred(rawId(artistId), on, "artistId")
    }

    /** Álbum favorito (solo del servidor; al tocar el corazón). */
    suspend fun setAlbumStarred(albumId: String, on: Boolean) {
        if (originOf(albumId) == Origin.Server) server()?.setStarred(rawId(albumId), on, "albumId")
    }

    /** Favoritos del servidor; null si no hay servidor. */
    suspend fun starred(): Starred? = server()?.starred()

    suspend fun scrobble(trackId: String, submission: Boolean) {
        if (originOf(trackId) == Origin.Server) suspendRunCatching { server()?.scrobble(rawId(trackId), submission) }
    }
}
