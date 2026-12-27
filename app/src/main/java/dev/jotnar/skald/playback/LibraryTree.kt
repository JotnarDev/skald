@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.core.suspendRunCatching
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.R
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.books.Episode
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.books.Podcast
import dev.jotnar.skald.data.books.Progress
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.data.smart.Smart
import dev.jotnar.skald.data.smart.mostPlayedList
import dev.jotnar.skald.ui.home.SUGGESTIONS_AGE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import dev.jotnar.skald.data.cache.SavedOnly
import dev.jotnar.skald.data.settings.CarView

/**
 * Catálogo para Android Auto (y cualquier navegador de medios): cuatro pestañas — Listen now,
 * Music, Books, Podcasts — y la forma de convertir lo que se toca en una cola reproducible.
 *
 * Ids: "album:<id>", "artist:<id>", "podcast:<id>", "playlist:<id>" (carpetas); "track:<albumId>|<trackId>",
 * "pltrack:<playlistId>|<posición>",
 * "top:<trackId>" (una de las más escuchadas), "book:<id>", "ep:<itemId>/<episodeId>", "lastmusic", "dl:<grupo>", "shuffle" (reproducibles).
 */
class LibraryTree(
    private val graph: AppGraph, private val packageName: String, private val cacheDir: java.io.File,
    scope: CoroutineScope, changed: (parentId: String, count: Int) -> Unit,
) {
    /** Lista o cuadrícula, si el usuario eligió una en Ajustes. */
    @Volatile var view = CarView.Auto

    private val folders = SavedFirst<MediaItem>(scope, { a, b -> a.map(::shown) == b.map(::shown) }, changed)

    /** Lo que se ve de un elemento: si no cambia, no hace falta que el coche lo vuelva a pedir. */
    private fun shown(i: MediaItem) = i.mediaMetadata.let { m ->
        listOf(i.mediaId, m.title?.toString(), m.subtitle?.toString(), m.artworkUri,
            m.extras?.getDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE)?.let { (it * 100).toInt() })
    }
    companion object {
        const val ROOT = "root"
        /** Las pestañas del coche. */
        val TABS get() = listOf(LISTEN, MUSIC, BOOKS, PODCASTS)
        private const val LISTEN = "listen"
        private const val MUSIC = "music"
        private const val BOOKS = "books"
        private const val PODCASTS = "podcasts"
        /** Canciones y álbumes que caben en cada apartado de Música. */
        private const val SHELF = 8
        private const val ALBUMS = "music:albums"
        private const val ARTISTS = "music:artists"
        private const val PLAYLISTS = "music:playlists"

        /** ¿Es un id de este catálogo (y no una pista ya resuelta de la propia app)? */
        private const val MAX_QUERY = 200

        fun isTreeId(id: String) = listOf("track:", "pltrack:", "book:", "ep:", "dl:", "album:", "top:").any { id.startsWith(it) } || id == "lastmusic" || id == "shuffle"
    }

    private fun icon(res: Int) = "android.resource://$packageName/$res".toUri()

    fun root(): MediaItem = folder(ROOT, "Skald", type = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /** Hijos de una carpeta, ya paginados. */
    suspend fun children(id: String, page: Int, pageSize: Int): List<MediaItem> {
        // Fuera del hilo principal: con miles de álbumes, apuntar cada portada en disco lo bloqueaba.
        val load = suspend { withContext(Dispatchers.Default) { all(id) } }
        val all = if (id == ROOT) load() else folders.get(id, load)
        return all.drop(page * pageSize).take(pageSize)
    }

    private suspend fun all(id: String): List<MediaItem> = when {
            id == ROOT -> listOf(
                folder(LISTEN, str(R.string.listen_now), icon = icon(R.drawable.ic_tab_home), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
                folder(MUSIC, str(R.string.music), icon = icon(R.drawable.ic_tab_music), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
                folder(BOOKS, str(R.string.books), icon = icon(R.drawable.ic_tab_book), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM),
                folder(PODCASTS, str(R.string.podcasts), icon = icon(R.drawable.ic_tab_podcast), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM),
            )
            id == LISTEN -> listenNow()
            id == MUSIC -> music()
            id == ALBUMS -> graph.music.albums(SourceFilter.All, graph.settings.sources.first().local).map { albumItem(it) }
            id == ARTISTS -> graph.music.artists(SourceFilter.All, graph.settings.sources.first().local).map(::artistItem)
            id == PLAYLISTS -> graph.music.playlists().map { p ->
                folder("playlist:${p.id}", p.name, plural(R.plurals.songs, p.songCount), p.cover,
                    type = MediaMetadata.MEDIA_TYPE_PLAYLIST, childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
            }
            id.startsWith("playlist:") -> graph.music.playlist(id.removePrefix("playlist:"))?.let { d ->
                d.tracks.mapIndexed { i, t -> playable("pltrack:${d.playlist.id}|$i", t.title, t.artist, t.cover, MediaMetadata.MEDIA_TYPE_MUSIC) }
            }.orEmpty()
            id.startsWith("artist:") -> graph.music.artist(id.removePrefix("artist:"))?.albums.orEmpty().map { albumItem(it) }
            id.startsWith("album:") -> graph.music.album(id.removePrefix("album:"))?.let { d ->
                d.tracks.map { t -> trackItem(d.album.id, t) }
            }.orEmpty()
            id == BOOKS -> books()
            id == PODCASTS -> graph.books.podcasts().map(::podcastItem)
            id.startsWith("podcast:") -> graph.books.podcast(id.removePrefix("podcast:"))?.let { d ->
                d.episodes.map { episodeItem(it, d.podcast) }
            }.orEmpty()
            else -> emptyList()
    }

    private suspend fun listenNow(): List<MediaItem> = buildList {
        val cont = suspendRunCatching { graph.books.continueListening() }.getOrDefault(emptyList())
        val last = graph.history.load()
        val continueItems = cont.mapNotNull { spokenItem(it, str(R.string.continue_listening)) }.toMutableList()
        last?.current?.let { t ->
            continueItems.add(0, playable("lastmusic", t.title, t.artist, t.cover, MediaMetadata.MEDIA_TYPE_MUSIC, group = str(R.string.continue_listening)))
        }
        addAll(continueItems.take(10))
        graph.downloads.groups.value.filter { it.complete }.take(10).forEach { g ->
            add(playable("dl:${g.group}", g.title, g.subtitle, g.cover,
                if (g.kind == "album") MediaMetadata.MEDIA_TYPE_ALBUM else if (g.kind == "book") MediaMetadata.MEDIA_TYPE_AUDIO_BOOK else MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE,
                group = str(R.string.downloaded)))
        }
        suspendRunCatching { graph.books.newEpisodes().take(8) }.getOrDefault(emptyList()).forEach { n ->
            spokenItem(n, str(R.string.new_episodes))?.let(::add)
        }
    }

    /**
     * La pestaña Música: lo que se escucha, a la vista y agrupado, como Listen now; las listas completas
     * al final. Cada apartado que falle (o aún sin copia) se queda fuera sin llevarse a los demás.
     */
    private suspend fun music(): List<MediaItem> = buildList {
        val local = graph.settings.sources.first().local
        val server = graph.music.hasServer()
        if (server) {
            mostPlayed().take(SHELF).forEach { add(playable("top:${it.id}", it.title, it.artist, it.cover, MediaMetadata.MEDIA_TYPE_MUSIC, group = str(R.string.most_played))) }
            suspendRunCatching { graph.music.recentlyPlayed(40) }.getOrNull()?.take(SHELF)?.forEach { add(albumItem(it, str(R.string.recently_played))) }
            suspendRunCatching { graph.music.recentlyAdded(40) }.getOrNull()?.take(SHELF)?.forEach { add(albumItem(it, str(R.string.recently_added))) }
        }
        val library = str(R.string.library)
        // Abajo, con el resto: arriba, en algunos coches, ocupaba media pantalla.
        if (server || local) add(asRow(playable("shuffle", str(R.string.shuffle_all), str(R.string.random_songs_from_your_library), icon(R.drawable.ic_car_shuffle).toString(), MediaMetadata.MEDIA_TYPE_PLAYLIST, group = library)))
        if (server) add(asRow(folder(PLAYLISTS, str(R.string.playlists), icon = icon(R.drawable.ic_car_playlists), group = library)))
        add(asRow(folder(ALBUMS, str(R.string.albums), icon = icon(R.drawable.ic_car_albums), childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM, group = library)))
        add(asRow(folder(ARTISTS, str(R.string.artists), icon = icon(R.drawable.ic_car_artists), group = library)))
    }

    /** La misma lista que "Más escuchadas" de Inicio; se calcula con el índice de canciones, que se guarda un día. */
    private suspend fun mostPlayed(): List<Track> = suspendRunCatching {
        Smart.evaluate(mostPlayedList(), graph.music.songIndex(SUGGESTIONS_AGE, fromDisk = true))
    }.getOrDefault(emptyList())

    /** Una fila aunque la carpeta sea cuadrícula, salvo que en Ajustes se haya elegido una de las dos. */
    private fun asRow(item: MediaItem): MediaItem {
        if (view.style != null) return item
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle.EMPTY)
        extras.putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_SINGLE_ITEM, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }

    private suspend fun books(): List<MediaItem> {
        val all = suspendRunCatching { graph.books.books() }.getOrDefault(emptyList())
        val started = all.filter { (it.progress?.currentSec ?: 0.0) > 0 && it.progress?.finished != true }.sortedByDescending { it.progress?.updatedAt ?: 0 }
        return started.map { bookItem(it, str(R.string.continue_listening)) } + all.map { bookItem(it, str(R.string.all_audiobooks)) }.distinctBy { it.mediaId }
            .filterNot { item -> started.any { "book:${it.id}" == item.mediaId } }
    }

    // --- Elementos ---

    private fun folder(id: String, title: String, subtitle: String? = null, art: String? = null, icon: android.net.Uri? = null,
                       type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, childStyle: Int? = null, group: String? = null): MediaItem =
        MediaItem.Builder().setMediaId(id).setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtist(subtitle)
                .setArtworkUri(icon ?: ArtworkProvider.uriFor(cacheDir, art))
                .setIsBrowsable(true).setIsPlayable(false).setMediaType(type)
                .setExtras(styleExtras(childStyle).apply { group?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) } }).build()
        ).build()

    /** Cómo se ven los hijos de una carpeta: lo elegido en Ajustes manda sobre lo propio de cada una. */
    fun styleExtras(childStyle: Int?) = Bundle().apply {
        (view.style ?: childStyle)?.let {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, it)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, it)
        }
    }

    private fun playable(id: String, title: String, subtitle: String?, art: String?, type: Int, group: String? = null, progress: Progress? = null): MediaItem =
        MediaItem.Builder().setMediaId(id).setMediaMetadata(
            MediaMetadata.Builder().setTitle(title).setSubtitle(subtitle).setArtist(subtitle)
                .setArtworkUri(if (art?.startsWith("http") == true) ArtworkProvider.uriFor(cacheDir, art) else art?.toUri())
                .setIsBrowsable(false).setIsPlayable(true).setMediaType(type)
                .setExtras(Bundle().apply {
                    group?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) }
                    progress?.let { p ->
                        putInt(MediaConstants.EXTRAS_KEY_COMPLETION_STATUS, when {
                            p.finished -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                            p.currentSec > 0 -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                            else -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                        })
                        putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, p.fraction.coerceIn(0.0, 1.0))
                    }
                }).build()
        ).build()

    private fun albumItem(a: Album, group: String? = null) = MediaItem.Builder().setMediaId("album:${a.id}").setMediaMetadata(
        MediaMetadata.Builder().setTitle(a.title).setSubtitle(a.artist).setArtist(a.artist).setAlbumTitle(a.title)
            .setArtworkUri(if (a.cover?.startsWith("http") == true) ArtworkProvider.uriFor(cacheDir, a.cover) else a.cover?.toUri())
            .setIsBrowsable(true).setIsPlayable(false).setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
            .setExtras(styleExtras(null).apply { group?.let { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, it) } }).build()
    ).build()

    private fun artistItem(a: Artist) = folder("artist:${a.id}", a.name, plural(R.plurals.albums, a.albumCount), a.cover,
        type = MediaMetadata.MEDIA_TYPE_ARTIST, childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)

    private fun trackItem(albumId: String, t: Track) = playable("track:$albumId|${t.id}", t.title, t.artist, t.cover, MediaMetadata.MEDIA_TYPE_MUSIC)

    private fun bookItem(b: Book, group: String) = playable("book:${b.id}", b.title, b.author, b.cover, MediaMetadata.MEDIA_TYPE_AUDIO_BOOK, group, b.progress)

    private fun podcastItem(p: Podcast) = folder("podcast:${p.id}", p.title, p.author, p.cover, type = MediaMetadata.MEDIA_TYPE_PODCAST,
        childStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)

    private fun episodeItem(e: Episode, p: Podcast, group: String? = null) =
        playable("ep:${p.id}/${e.id}", e.title, p.title, p.cover, MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE, group, e.progress)

    private fun spokenItem(i: InProgress, group: String): MediaItem? = when {
        i.episode != null && i.podcast != null -> episodeItem(i.episode, i.podcast, group)
        i.book != null -> bookItem(i.book, group)
        else -> null
    }

    // --- Búsqueda (pantalla de Auto y "Ok Google, pon … en Skald") ---

    suspend fun search(q: String): List<MediaItem> {
        val s = graph.settings.sources.first()
        val music = suspendRunCatching { graph.music.search(q, graph.music.server.value != null && s.server, s.local) }.getOrNull()
        val spoken = suspendRunCatching { graph.books.search(q) }.getOrNull()
        return buildList {
            music?.tracks?.take(10)?.forEach { t -> t.albumId?.let { add(trackItem(it, t)) } }
            music?.albums?.take(8)?.forEach { add(albumItem(it)) }
            spoken?.first?.take(8)?.forEach { add(bookItem(it, str(R.string.audiobooks))) }
            spoken?.second?.take(5)?.forEach { add(podcastItem(it)) }
        }
    }

    // --- De lo tocado a una cola ---

    /** Cola resuelta: elementos con su URI, posición inicial y velocidad. */
    data class Resolved(val items: List<MediaItem>, val index: Int, val positionMs: Long, val speed: Float)

    suspend fun resolve(item: MediaItem): Resolved? {
        val id = item.mediaId
        val query = item.requestMetadata.searchQuery
        return when {
            id.isEmpty() && query != null -> resolveSearch(query)
            id.startsWith("track:") -> {
                val (albumId, trackId) = id.removePrefix("track:").split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                val tracks = savedOrFetched { graph.music.album(albumId) }?.tracks ?: return null
                Resolved(tracks.map { it.toMediaItem() }, tracks.indexOfFirst { it.id == trackId }.coerceAtLeast(0), 0, 1f)
            }
            id.startsWith("pltrack:") -> {
                val (plId, pos) = id.removePrefix("pltrack:").split('|', limit = 2).let { it[0] to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
                val tracks = savedOrFetched { graph.music.playlist(plId) }?.tracks?.takeIf { it.isNotEmpty() } ?: return null
                Resolved(tracks.map { it.toMediaItem() }, pos.coerceIn(0, tracks.lastIndex), 0, 1f)
            }
            id.startsWith("album:") -> savedOrFetched { graph.music.album(id.removePrefix("album:")) }?.tracks?.takeIf { it.isNotEmpty() }?.let { Resolved(it.map { t -> t.toMediaItem() }, 0, 0, 1f) }
            id == "lastmusic" -> graph.history.load()?.let { Resolved(it.tracks.map { t -> t.toMediaItem() }, it.index, it.positionMs, 1f) }
            id.startsWith("top:") -> {
                val tracks = withContext(SavedOnly) { mostPlayed() }.ifEmpty { mostPlayed() }.takeIf { it.isNotEmpty() } ?: return null
                Resolved(tracks.map { it.toMediaItem() }, tracks.indexOfFirst { it.id == id.removePrefix("top:") }.coerceAtLeast(0), 0, 1f)
            }
            id == "shuffle" -> {
                val s = graph.settings.sources.first()
                graph.music.shuffleAll(SourceFilter.All, s.local).takeIf { it.isNotEmpty() }?.let { Resolved(it.map { t -> t.toMediaItem() }, 0, 0, 1f) }
            }
            id.startsWith("book:") -> spoken(id.removePrefix("book:"), null)
            id.startsWith("ep:") -> id.removePrefix("ep:").split('/', limit = 2).let { spoken(it[0], it.getOrNull(1)) }
            id.startsWith("dl:") -> {
                val g = graph.downloads.group(id.removePrefix("dl:")) ?: return null
                if (g.kind == "album") Resolved(g.tracks.map { it.toMediaItem() }, 0, 0, 1f)
                else g.session?.let { spoken(it.itemId, it.episodeId) }
            }
            else -> null
        }
    }

    private suspend fun <T : Any> savedOrFetched(load: suspend () -> T?): T? =
        withContext(SavedOnly) { suspendRunCatching { load() }.getOrNull() } ?: load()

    private suspend fun spoken(itemId: String, episodeId: String?): Resolved? {
        val s = graph.books.startSession(itemId, episodeId) ?: return null
        if (s.tracks.isEmpty()) return null
        val (index, pos) = s.locate(s.startSec)
        return Resolved(s.toMediaItems(), index, pos, graph.settings.sound(itemId).first().speed)
    }

    /** Búsqueda por voz: canciones primero, luego álbumes, luego libros y podcasts. */
    private suspend fun resolveSearch(query: String): Resolved? {
        val q = query.take(MAX_QUERY) // puede venir de cualquier app
        if (q.isBlank()) return resolve(MediaItem.Builder().setMediaId("shuffle").build())
        val s = graph.settings.sources.first()
        val music = suspendRunCatching { graph.music.search(q, graph.music.server.value != null && s.server, s.local) }.getOrNull()
        music?.tracks?.takeIf { it.isNotEmpty() }?.let { return Resolved(it.map { t -> t.toMediaItem() }, 0, 0, 1f) }
        music?.albums?.firstOrNull()?.let { a -> resolve(MediaItem.Builder().setMediaId("album:${a.id}").build())?.let { return it } }
        val spoken = suspendRunCatching { graph.books.search(q) }.getOrNull()
        spoken?.first?.firstOrNull()?.let { return spoken(it.id, null) }
        spoken?.second?.firstOrNull()?.let { p -> graph.books.podcast(p.id)?.episodes?.firstOrNull()?.let { return spoken(p.id, it.id) } }
        return null
    }

}
