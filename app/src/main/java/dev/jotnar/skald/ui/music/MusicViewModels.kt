package dev.jotnar.skald.ui.music

import kotlinx.coroutines.withContext
import dev.jotnar.skald.data.cache.SavedOnly
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.music.ArtistLogos
import dev.jotnar.skald.data.music.SRV
import dev.jotnar.skald.data.music.Starred

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.AlbumDetail
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.data.music.ArtistDetail
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.Playlist
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.data.music.Track
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
    data class Failed(val message: String) : Loadable<Nothing>
}

private fun Throwable.friendly() = message ?: javaClass.simpleName

class LibraryViewModel(private val repo: MusicRepository) : ViewModel() {
    var filter by mutableStateOf(SourceFilter.All); private set
    var includeLocal by mutableStateOf(false); private set
    var albums by mutableStateOf<Loadable<List<Album>>>(Loadable.Loading); private set
    var artists by mutableStateOf<Loadable<List<Artist>>>(Loadable.Loading); private set
    var refreshing by mutableStateOf(false); private set
    var playlists by mutableStateOf<Loadable<List<Playlist>>>(Loadable.Loading); private set
    private var started = false

    init {
        viewModelScope.launch { repo.playlistsChanged.collect { loadPlaylists() } }
        // Otra carpeta o filtros del teléfono: se recarga la lista.
        viewModelScope.launch { repo.localChanged.collect { if (started && includeLocal) load(refresh = false) } }
    }

    private suspend fun loadPlaylists() {
        playlists = suspendRunCatching { Loadable.Ready(repo.playlists()) }.getOrElse { Loadable.Failed(it.friendly()) }
    }

    private var serverConnected = false

    /** Se vuelve a cargar si cambian las fuentes: si se abría Música antes de conectar el servidor,
     *  la lista se quedaba vacía hasta refrescar a mano. */
    fun start(includeLocal: Boolean, serverConnected: Boolean) {
        if (started && includeLocal == this.includeLocal && serverConnected == this.serverConnected) return
        started = true
        this.includeLocal = includeLocal
        this.serverConnected = serverConnected
        load(refresh = false)
    }

    fun changeFilter(f: SourceFilter) { if (f != filter) { filter = f; load(false) } }

    fun refresh() { refreshing = true; load(true) }

    private fun load(refresh: Boolean) = viewModelScope.launch {
        if (!refresh) {
            albums = Loadable.Loading; artists = Loadable.Loading
            // Lo guardado, al momento; lo del servidor llega encima.
            withContext(SavedOnly) {
                suspendRunCatching { repo.albums(filter, includeLocal) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { albums = Loadable.Ready(it) }
                suspendRunCatching { repo.artists(filter, includeLocal) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { artists = Loadable.Ready(it) }
                suspendRunCatching { repo.playlists() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { playlists = Loadable.Ready(it) }
            }
        }
        albums = suspendRunCatching { Loadable.Ready(repo.albums(filter, includeLocal, refresh)) }.getOrElse { Loadable.Failed(it.friendly()) }
        artists = suspendRunCatching { Loadable.Ready(repo.artists(filter, includeLocal)) }.getOrElse { Loadable.Failed(it.friendly()) }
        loadPlaylists()
        if (favorites !is Loadable.Loading) loadFavorites()
        refreshing = false
    }

    var favorites by mutableStateOf<Loadable<Starred>>(Loadable.Loading); private set

    /** Favoritos del servidor (se piden al abrir la pestaña y al refrescar). */
    fun loadFavorites() = viewModelScope.launch {
        favorites = suspendRunCatching { Loadable.Ready(repo.starred() ?: Starred(emptyList(), emptyList(), emptyList())) }.getOrElse { Loadable.Failed(it.friendly()) }
    }

    suspend fun createPlaylist(name: String): String? = suspendRunCatching { repo.createPlaylist(name, emptyList()) }.getOrNull()

    suspend fun shuffleAll(): List<Track> = suspendRunCatching { repo.shuffleAll(filter, includeLocal) }.getOrDefault(emptyList())
}

class AlbumViewModel(
    private val repo: MusicRepository,
    private val id: String,
    private val factsSource: dev.jotnar.skald.data.music.AlbumFactsSource? = null,
) : ViewModel() {
    var state by mutableStateOf<Loadable<AlbumDetail>>(Loadable.Loading); private set
    /** "About this album" de Edda (null: nada que mostrar). Solo álbumes del servidor. */
    var facts by mutableStateOf<dev.jotnar.skald.data.music.AlbumFacts?>(null); private set
    private var factsAsked = false
    init { load() }
    fun load() = viewModelScope.launch {
        state = Loadable.Loading
        state = suspendRunCatching { repo.album(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed(str(R.string.album_not_found)) }.getOrElse { Loadable.Failed(it.friendly()) }
        val a = (state as? Loadable.Ready)?.value?.album ?: return@launch
        val src = factsSource ?: return@launch
        if (factsAsked || !a.id.startsWith(dev.jotnar.skald.data.music.SRV)) return@launch
        factsAsked = true
        launch {
            facts = src.cached(a.id)?.takeUnless { it.isEmpty }
            src.fetch(a.id, a.artist, a.title)?.let { facts = it.takeUnless { f -> f.isEmpty } }
        }
    }
}

class ArtistViewModel(
    private val repo: MusicRepository,
    private val id: String,
    private val logos: ArtistLogos? = null,
    private val infoSource: dev.jotnar.skald.data.music.ArtistInfoSource? = null,
    private val discoSource: dev.jotnar.skald.data.music.DiscographySource? = null,
    private val showMissing: kotlinx.coroutines.flow.Flow<Boolean>? = null,
) : ViewModel() {
    /** Discografía de Music Tags (null: apagada en Ajustes, o nada guardado ni alcanzable). */
    var discography by mutableStateOf<dev.jotnar.skald.data.music.Discography?>(null); private set
    /** Ajuste "Show missing albums on artist pages". */
    var missingOn by mutableStateOf(true); private set
    /** Lo escrito en Music Tags (null: nada o no se pudo leer). */
    var info by mutableStateOf<dev.jotnar.skald.data.music.ArtistInfo?>(null); private set
    var state by mutableStateOf<Loadable<ArtistDetail>>(Loadable.Loading); private set
    /** Logo del grupo (null: se escribe el nombre). */
    var logo by mutableStateOf<String?>(null); private set
    var starred by mutableStateOf(false); private set
    /** Si falla al guardar el favorito (el corazón vuelve atrás). */
    var starError by mutableStateOf(false)
    val canStar get() = id.startsWith(SRV)
    init { load() }
    fun load() = viewModelScope.launch {
        state = Loadable.Loading
        state = suspendRunCatching { repo.artist(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed(str(R.string.artist_not_found)) }.getOrElse { Loadable.Failed(it.friendly()) }
        (state as? Loadable.Ready)?.value?.let { d ->
            starred = d.starred
            // Logo: primero el de Music Tags (servidor del usuario), luego TheAudioDB, si no el nombre.
            val name = d.artist.name
            loadDiscography(name, d.mbid)
            infoSource?.cached(name, d.mbid)?.let { c -> info = c; c.logoUrl?.let { logo = it } }
            val fresh = infoSource?.fetch(name, d.mbid)
            if (fresh != null) info = fresh
            logo = info?.logoUrl ?: logos?.logo(name, d.mbid)
        }
    }

    private var discoJob: kotlinx.coroutines.Job? = null

    /** A la vez que lo demás; sigue el ajuste (al encenderlo se pide, al apagarlo desaparece). */
    private fun loadDiscography(name: String, mbid: String?) {
        val src = discoSource ?: return
        discoJob?.cancel()
        discoJob = viewModelScope.launch {
            (showMissing ?: kotlinx.coroutines.flow.flowOf(true)).collectLatest { on ->
                missingOn = on
                if (!on) { discography = null; return@collectLatest }
                src.cached(name, mbid)?.let { discography = it }
                src.fetch(name, mbid)?.let { discography = it }
            }
        }
    }

    /** Solo cuando el usuario toca el corazón: se marca enseguida y se deshace si el servidor falla. */
    fun toggleStar() {
        val on = !starred
        starred = on
        viewModelScope.launch {
            suspendRunCatching { repo.setArtistStarred(id, on) }.onFailure { starred = !on; starError = true }
        }
    }

    /** Todas las canciones del artista (álbum por álbum) para "Shuffle". */
    suspend fun allTracks(detail: ArtistDetail): List<Track> =
        detail.albums.flatMap { a -> suspendRunCatching { repo.album(a.id)?.tracks }.getOrNull().orEmpty() }.ifEmpty { detail.topTracks }
}
