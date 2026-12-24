package dev.jotnar.skald.ui.music

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState

import dev.jotnar.skald.ui.components.focusFrame
import dev.jotnar.skald.ui.smart.smartListsSection
import dev.jotnar.skald.ui.player.graph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.data.music.Starred
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import kotlinx.coroutines.launch

private val audioPermission = Manifest.permission.READ_MEDIA_AUDIO

/** Pestañas de la biblioteca (en el orden del lienzo). */
private enum class LibTab(private val res: Int, val serverOnly: Boolean) {
    Artists(R.string.tab_artists, false), Albums(R.string.tab_albums, false), Playlists(R.string.tab_playlists, true), Favorites(R.string.tab_favorites, true);

    val label get() = str(res)
}

/** Orden de los álbumes. */
private enum class AlbumSort(private val res: Int) { Added(R.string.albumsort_added), Name(R.string.albumsort_name), Artist(R.string.albumsort_artist), Year(R.string.albumsort_year); val label get() = str(res) }

private fun List<Album>.sorted(by: AlbumSort): List<Album> = when (by) {
    AlbumSort.Added -> sortedWith(compareByDescending<Album, String?>(nullsFirst()) { it.added }) // sin fecha (teléfono) al final
    AlbumSort.Name -> this
    AlbumSort.Artist -> sortedWith(compareBy({ it.artist.lowercase() }, { it.year ?: 0 }))
    AlbumSort.Year -> sortedWith(compareByDescending<Album> { it.year ?: 0 }.thenBy { it.title.lowercase() })
}

/**
 * Pestaña Música (lienzo "Music library", aprobado): selector segmentado Artists · Albums ·
 * Playlists · Favorites, chips de origen (si hay servidor y teléfono), orden, aleatorio,
 * cuadrícula o lista, y tirar para refrescar.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MusicScreen(
    vm: LibraryViewModel,
    serverConnected: Boolean,
    localEnabled: Boolean,
    /** "Show in one library": si es false, servidor y teléfono se ven por separado (sin "All sources"). */
    mixed: Boolean = true,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit,
    contentPadding: PaddingValues,
    onSmart: (String) -> Unit = {},
    onNewSmart: (dev.jotnar.skald.data.smart.SmartList) -> Unit = {},
    /** Teléfono: una sola sección ("Artists", "Albums", "Favorites"), sin el selector de arriba. */
    only: String? = null,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val includeLocal = localEnabled && granted
    LaunchedEffect(includeLocal, serverConnected) { vm.start(includeLocal, serverConnected) }
    LaunchedEffect(mixed, serverConnected, localEnabled) {
        if (!mixed && serverConnected && localEnabled && vm.filter == SourceFilter.All) vm.changeFilter(SourceFilter.Server)
    }
    var tab by rememberSaveable { mutableStateOf(only?.let { o -> LibTab.entries.firstOrNull { it.name.equals(o, true) } } ?: LibTab.Albums) }
    var sort by rememberSaveable { mutableStateOf(AlbumSort.Added) }
    var grid by rememberSaveable { mutableStateOf(true) }
    val tabs = LibTab.entries.filter { serverConnected || !it.serverOnly }
    if (tab !in tabs) tab = LibTab.Albums
    LaunchedEffect(tab) { if (tab == LibTab.Favorites) vm.loadFavorites() }
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        if (only == null) Segmented(tabs, tab) { tab = it }
        if (serverConnected && localEnabled && tab != LibTab.Playlists && tab != LibTab.Favorites) {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(SourceFilter.All to str(R.string.all_sources), SourceFilter.Server to str(R.string.server), SourceFilter.Local to str(R.string.this_phone))
                    .filter { mixed || it.first != SourceFilter.All }.forEach { (f, label) ->
                        SourceChip(label, vm.filter == f) { vm.changeFilter(f) }
                    }
            }
        }
        if (localEnabled && !granted) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Smartphone, contentDescription = null)
                    Text(str(R.string.allow_skald_to_read_the_music), Modifier.weight(1f).padding(horizontal = 12.dp))
                    Button(onClick = { ask.launch(audioPermission) }) { Text(str(R.string.allow)) }
                }
            }
        }
        if (!serverConnected && !includeLocal) {
            ErrorMessage(str(R.string.connect_a_music_server_in_settings), onRetry = null)
            return@Column
        }
        dev.jotnar.skald.ui.components.RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
            AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lib") { t ->
                when (t) {
                    LibTab.Albums -> AlbumsView(
                        vm.albums, sort, grid, contentPadding, onAlbum, onRetry = vm::refresh,
                        onSort = { sort = it }, onGrid = { grid = !grid },
                        onShuffle = { scope.launch { player.play(vm.shuffleAll(), shuffled = true) } },
                    )
                    LibTab.Artists -> ArtistsList(vm.artists, contentPadding, onArtist, onRetry = vm::refresh)
                    LibTab.Playlists -> PlaylistsList(vm.playlists, contentPadding, onPlaylist, onRetry = vm::refresh, onCreate = { name ->
                        scope.launch { vm.createPlaylist(name)?.let(onPlaylist) }
                    }, onSmart = onSmart, onNewSmart = onNewSmart)
                    LibTab.Favorites -> FavoritesView(vm.favorites, contentPadding, onAlbum, onArtist, onRetry = vm::loadFavorites)
                }
            }
        }
    }
}

/** Selector segmentado de 44 dp: la píldora del elegido se desliza con un resorte. */
@Composable
private fun Segmented(tabs: List<LibTab>, selected: LibTab, onSelect: (LibTab) -> Unit) {
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp).fillMaxWidth().height(44.dp)
            .background(c.surfaceContainer, RoundedCornerShape(22.dp)).padding(4.dp),
    ) {
        val gap = 4.dp
        val w = (maxWidth - gap * (tabs.size - 1)) / tabs.size
        val index = tabs.indexOf(selected).coerceAtLeast(0)
        val x by animateDpAsState((w + gap) * index, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "seg")
        Box(Modifier.offset(x = x).width(w).fillMaxHeight().background(c.primary, RoundedCornerShape(18.dp)))
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            tabs.forEach { t ->
                val on = t == selected
                val source = remember { MutableInteractionSource() }
                val focused by source.collectIsFocusedAsState()
                val color by animateColorAsState(if (focused) c.surface else if (on) c.onPrimary else c.onSurfaceVariant, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "segText")
                Box(
                    // Con el mando, la pestaña con el foco se pinta en blanco (tablero "16 · TV").
                    Modifier.width(w).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(if (focused) c.onSurface else Color.Transparent)
                        .clickable(interactionSource = source, indication = null) { onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t.label, fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(if (on) 650 else 550), color = color, maxLines = 1)
                }
            }
        }
    }
}

/** Chip de origen (36 dp, radio 10): el elegido con fondo y ✓, los demás con borde. */
@Composable
private fun SourceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.secondaryContainer else c.surface, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "chip")
    Surface(
        onClick = onClick, shape = RoundedCornerShape(10.dp), color = bg,
        contentColor = if (selected) c.onSecondaryContainer else c.onSurfaceVariant,
        border = BorderStroke(1.dp, if (selected) c.secondaryContainer else c.outlineVariant),
        modifier = Modifier.height(36.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(selected) { Icon(Icons.Rounded.Check, null, Modifier.padding(end = 6.dp).size(18.dp)) }
            Text(label, fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(550))
        }
    }
}

@Composable
private fun AlbumsView(
    state: Loadable<List<Album>>, sort: AlbumSort, grid: Boolean, padding: PaddingValues, onAlbum: (String) -> Unit, onRetry: () -> Unit,
    onSort: (AlbumSort) -> Unit, onGrid: () -> Unit, onShuffle: () -> Unit,
) {
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> {
            val albums = remember(state.value, sort) { state.value.sorted(sort) }
            val tv = dev.jotnar.skald.ui.components.LocalLayout.current.tv
            val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
            // Tele, ordenado por nombre o artista: barra A–Z a la derecha para saltar de letra con el mando.
            val letterOf: ((Album) -> String)? = if (tv && grid) when (sort) {
                AlbumSort.Name -> { a -> initial(a.title) }
                AlbumSort.Artist -> { a -> initial(a.artist) }
                else -> null
            } else null
            Row(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = if (grid) GridCells.Adaptive(if (tv) 118.dp else 160.dp) else GridCells.Fixed(1),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(if (tv) 20.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (grid) if (tv) 22.dp else 16.dp else 4.dp),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "toolbar") { AlbumToolbar(sort, grid, albums.size, onSort, onGrid, onShuffle) }
                items(albums, key = { it.id }) { a ->
                    if (grid) AlbumTile(a, Modifier.animateItem()) { onAlbum(a.id) }
                    else AlbumRow(a, Modifier.animateItem()) { onAlbum(a.id) }
                }
            }
            if (letterOf != null) {
                val scope = rememberCoroutineScope()
                // Primera posición de cada letra (+1 por la barra de herramientas).
                val first = remember(albums, sort) { buildMap { albums.forEachIndexed { i, a -> putIfAbsent(letterOf(a), i + 1) } } }
                AzStrip(first.keys) { l -> first[l]?.let { scope.launch { gridState.scrollToItem(it) } } }
            }
            }
        }
    }
}

@Composable
private fun AlbumToolbar(sort: AlbumSort, grid: Boolean, count: Int, onSort: (AlbumSort) -> Unit, onGrid: () -> Unit, onShuffle: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Row(Modifier.offset(x = (-8).dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable { open = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
                AnimatedContent(sort.label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sort") {
                    Text(it, fontFamily = GoogleSans, fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                AlbumSort.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(s.label) }, onClick = { open = false; onSort(s) },
                        trailingIcon = { if (s == sort) Icon(Icons.Rounded.Check, null) },
                    )
                }
            }
        }
        Text(
            plural(R.plurals.albums, count), fontFamily = GoogleSans, fontSize = 12.sp, color = c.outline,
            modifier = Modifier.padding(start = 4.dp).weight(1f),
        )
        IconButton(onClick = onShuffle, modifier = Modifier.offset(x = 16.dp)) { Icon(Icons.Rounded.Shuffle, contentDescription = str(R.string.shuffle_all)) }
        IconButton(onClick = onGrid, modifier = Modifier.offset(x = 16.dp)) {
            AnimatedContent(grid, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "grid") { g ->
                Icon(if (g) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = if (g) str(R.string.list_view) else str(R.string.grid_view))
            }
        }
    }
}

/** Álbum en cuadrícula: portada con radio 20, título 15/550 y artista 13. Se encoge al pulsar. */
@Composable
fun AlbumTile(a: Album, modifier: Modifier = Modifier, width: Dp? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        modifier.then(if (width != null) Modifier.width(width) else Modifier).graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Cover(a.cover, Modifier.fillMaxWidth().aspectRatio(1f).focusFrame(source, RoundedCornerShape(20.dp)), RoundedCornerShape(20.dp))
        Text(a.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(listOfNotNull(a.artist, a.year?.toString()).joinToString(" · "), fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Álbum en lista: portada 56 con radio 14. */
@Composable
private fun AlbumRow(a: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(a.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(a.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(a.artist, a.year?.toString(), if (a.songCount > 0) str(R.string.songs_3, a.songCount) else null).joinToString(" · "),
                fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ArtistsList(state: Loadable<List<Artist>>, padding: PaddingValues, onArtist: (String) -> Unit, onRetry: () -> Unit) {
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp), modifier = Modifier.fillMaxSize()) {
            items(state.value, key = { it.id }) { a -> ArtistRow(a, Modifier.animateItem()) { onArtist(a.id) } }
        }
    }
}

@Composable
private fun ArtistRow(a: Artist, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(a.cover, Modifier.size(56.dp), CircleShape, Icons.Rounded.Person)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(a.name, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(plural(R.plurals.albums, a.albumCount), fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Favoritos del servidor: artistas, álbumes y canciones con estrella. */
@Composable
private fun FavoritesView(state: Loadable<Starred>, padding: PaddingValues, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, onRetry: () -> Unit) {
    val player = LocalPlayer.current
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> {
            val f = state.value
            if (f.artists.isEmpty() && f.albums.isEmpty() && f.tracks.isEmpty()) {
                ErrorMessage(str(R.string.no_favourites_yet_tap_the_heart), onRetry = null)
                return
            }
            LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp), modifier = Modifier.fillMaxSize()) {
                if (f.artists.isNotEmpty()) item(key = "artists") {
                    FavTitle(str(R.string.artists))
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(f.artists, key = { it.id }) { a ->
                            Column(Modifier.width(88.dp).clickable { onArtist(a.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Cover(a.cover, Modifier.size(88.dp), CircleShape, Icons.Rounded.Person)
                                Text(a.name, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 2,
                                    textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                if (f.albums.isNotEmpty()) item(key = "albums") {
                    FavTitle(str(R.string.albums))
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(f.albums, key = { it.id }) { a -> AlbumTile(a, width = 140.dp) { onAlbum(a.id) } }
                    }
                }
                if (f.tracks.isNotEmpty()) {
                    item(key = "songsTitle") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { FavTitle(str(R.string.songs)) }
                            IconButton(onClick = { player.play(f.tracks, shuffled = true) }, modifier = Modifier.padding(end = 12.dp, top = 10.dp)) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = str(R.string.shuffle_favourite_songs))
                            }
                        }
                    }
                    itemsIndexed(f.tracks, key = { _, t -> "fav" + t.id }) { i, t ->
                        SongRow(t, "${t.artist} · ${formatDuration(t.durationMs)}", player.current?.id == t.id, player.isPlaying,
                            onClick = { player.play(f.tracks, i) }, onAlbum = onAlbum, onArtist = onArtist, modifier = Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
private fun FavTitle(text: String) = Text(
    text, fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600),
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
)

@Composable
private fun PlaylistsList(
    state: Loadable<List<dev.jotnar.skald.data.music.Playlist>>, padding: PaddingValues, onPlaylist: (String) -> Unit,
    onRetry: () -> Unit, onCreate: (String) -> Unit,
    onSmart: (String) -> Unit, onNewSmart: (dev.jotnar.skald.data.smart.SmartList) -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    var newSmart by remember { mutableStateOf(false) }
    val smart by LocalContext.current.graph.smart.state.collectAsStateWithLifecycle()
    if (newSmart) dev.jotnar.skald.ui.smart.NewSmartSheet({ newSmart = false }) { newSmart = false; onNewSmart(it) }
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp), modifier = Modifier.fillMaxSize()) {
            smartListsSection(smart.lists, onSmart) { newSmart = true }
            item {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(plural(R.plurals.playlists, state.value.size),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    SmallExtendedFloatingActionButton(
                        onClick = { naming = true },
                        icon = { Icon(androidx.compose.material.icons.Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(str(R.string.new_playlist)) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                }
            }
            if (state.value.isEmpty()) item {
                Text(str(R.string.no_playlists_yet_create_one_here), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            items(state.value, key = { it.id }) { p ->
                ListItem(
                    modifier = Modifier.animateItem().clickable { onPlaylist(p.id) },
                    leadingContent = { Cover(p.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp), androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic) },
                    supportingContent = {
                        Text(listOfNotNull(dev.jotnar.skald.ui.playlists.songs(p.songCount), formatLong(p.durationSec).takeIf { p.songCount > 0 },
                            p.owner?.takeIf { !p.editable }?.let { str(R.string.by_owner, it) }).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                ) { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    if (naming) dev.jotnar.skald.ui.playlists.NameDialog(str(R.string.new_playlist), "", str(R.string.create), { naming = false }) { naming = false; onCreate(it) }
}

private const val AZ = "#ABCDEFGHIJKLMNOPQRSTUVWXYZ"

/** Letra para la barra A–Z: la primera letra sin acentos; números y símbolos van a "#". */
private fun initial(text: String): String {
    val ch = java.text.Normalizer.normalize(text.trim().removePrefix("The ").take(1), java.text.Normalizer.Form.NFD).firstOrNull()?.uppercaseChar() ?: return "#"
    return if (ch in 'A'..'Z') ch.toString() else "#"
}

/**
 * Barra A–Z de la tele (tablero TV · Music): cada letra con álbumes recibe el foco y con OK salta a
 * ella; las letras sin álbumes se ven apagadas y el mando se las salta.
 */
@Composable
private fun AzStrip(available: Set<String>, onLetter: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxHeight().padding(start = 4.dp, end = 12.dp, bottom = 12.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        AZ.forEach { ch ->
            val l = ch.toString()
            val on = l in available
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            Box(
                Modifier.size(width = 22.dp, height = 18.dp).clip(RoundedCornerShape(9.dp)).background(if (focused) c.onSurface else Color.Transparent)
                    .then(if (on) Modifier.clickable(interactionSource = source, indication = null) { onLetter(l) } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(l, fontFamily = GoogleSans, fontSize = 11.sp, fontWeight = FontWeight(650), color = when { focused -> c.surface; on -> c.onSurfaceVariant; else -> c.outlineVariant })
            }
        }
    }
}
