package dev.jotnar.skald.ui.music

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.player.LocalPlayer
import kotlinx.coroutines.launch

private val audioPermission = Manifest.permission.READ_MEDIA_AUDIO

/**
 * Pestaña Música: chips de origen (si hay servidor y teléfono), pestañas Albums / Artists,
 * "Shuffle all" y tirar para refrescar.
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
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val includeLocal = localEnabled && granted
    LaunchedEffect(includeLocal, serverConnected) { vm.start(includeLocal, serverConnected) }
    LaunchedEffect(mixed, serverConnected, localEnabled) {
        if (!mixed && serverConnected && localEnabled && vm.filter == SourceFilter.All) vm.changeFilter(SourceFilter.Server)
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize()) {
        if (serverConnected && localEnabled) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(SourceFilter.All to "All sources", SourceFilter.Server to "Server", SourceFilter.Local to "This phone")
                    .filter { mixed || it.first != SourceFilter.All }.forEach { (f, label) ->
                    FilterChip(selected = vm.filter == f, onClick = { vm.changeFilter(f) }, label = { Text(label) })
                }
            }
        }
        if (localEnabled && !granted) {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.padding(16.dp).fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Smartphone, contentDescription = null)
                    Text("Allow Skald to read the music on this phone.", Modifier.weight(1f).padding(horizontal = 12.dp))
                    Button(onClick = { ask.launch(audioPermission) }) { Text("Allow") }
                }
            }
        }
        PrimaryTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Albums") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Artists") })
            if (serverConnected) Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Playlists") })
        }
        if (tab == 2 && !serverConnected) tab = 0
        if (!serverConnected && !includeLocal) {
            ErrorMessage("Connect a music server in Settings, or allow access to the music on this phone.", onRetry = null)
            return@Column
        }
        PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.weight(1f)) {
            AnimatedContent(tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "lib") { t ->
                if (t == 0) AlbumsGrid(vm.albums, contentPadding, onAlbum, onRetry = vm::refresh, header = {
                    SmallExtendedFloatingActionButton(
                        onClick = { scope.launch { player.play(vm.shuffleAll(), shuffled = true) } },
                        icon = { Icon(Icons.Rounded.Shuffle, contentDescription = null) },
                        text = { Text("Shuffle all") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                })
                else if (t == 1) ArtistsList(vm.artists, contentPadding, onArtist, onRetry = vm::refresh)
                else PlaylistsList(vm.playlists, contentPadding, onPlaylist, onRetry = vm::refresh, onCreate = { name ->
                    scope.launch { vm.createPlaylist(name)?.let(onPlaylist) }
                })
            }
        }
    }
}

@Composable
private fun AlbumsGrid(
    state: Loadable<List<Album>>, padding: PaddingValues, onAlbum: (String) -> Unit, onRetry: () -> Unit,
    header: @Composable () -> Unit,
) {
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.value.size == 1) "1 album" else "${state.value.size} albums", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    header()
                }
            }
            items(state.value, key = { it.id }) { a -> AlbumTile(a, Modifier.animateItem()) { onAlbum(a.id) } }
        }
    }
}

@Composable
fun AlbumTile(a: Album, modifier: Modifier = Modifier, width: androidx.compose.ui.unit.Dp? = null, onClick: () -> Unit) {
    Column(modifier.then(if (width != null) Modifier.size(width = width, height = width + 52.dp) else Modifier).clickable(onClick = onClick)) {
        Cover(a.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp))
        Spacer(Modifier.height(8.dp))
        Text(a.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(a.artist, a.year?.toString()).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ArtistsList(state: Loadable<List<Artist>>, padding: PaddingValues, onArtist: (String) -> Unit, onRetry: () -> Unit) {
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp), modifier = Modifier.fillMaxSize()) {
            items(state.value, key = { it.id }) { a ->
                ListItem(
                    modifier = Modifier.animateItem().clickable { onArtist(a.id) },
                    leadingContent = { Cover(a.cover, Modifier.size(52.dp), RoundedCornerShape(14.dp), Icons.Rounded.Person) },
                    supportingContent = { Text(if (a.albumCount == 1) "1 album" else "${a.albumCount} albums") },
                ) { Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun PlaylistsList(
    state: Loadable<List<dev.jotnar.skald.data.music.Playlist>>, padding: PaddingValues, onPlaylist: (String) -> Unit,
    onRetry: () -> Unit, onCreate: (String) -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    when (state) {
        Loadable.Loading -> CenteredLoading()
        is Loadable.Failed -> ErrorMessage(state.message, onRetry)
        is Loadable.Ready -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 16.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.value.size == 1) "1 playlist" else "${state.value.size} playlists",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    SmallExtendedFloatingActionButton(
                        onClick = { naming = true },
                        icon = { Icon(androidx.compose.material.icons.Icons.Rounded.Add, contentDescription = null) },
                        text = { Text("New playlist") },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    )
                }
            }
            if (state.value.isEmpty()) item {
                Text("No playlists yet. Create one here, or add songs with ⋮ › Add to playlist.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
            }
            items(state.value, key = { it.id }) { p ->
                ListItem(
                    modifier = Modifier.animateItem().clickable { onPlaylist(p.id) },
                    leadingContent = { Cover(p.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp), androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic) },
                    supportingContent = {
                        Text(listOfNotNull(dev.jotnar.skald.ui.playlists.songs(p.songCount), formatLong(p.durationSec).takeIf { p.songCount > 0 },
                            p.owner?.takeIf { !p.editable }?.let { "by $it" }).joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                ) { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    if (naming) dev.jotnar.skald.ui.playlists.NameDialog("New playlist", "", "Create", { naming = false }) { naming = false; onCreate(it) }
}
