@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.rd

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.data.settings.SeriesView
import dev.jotnar.skald.data.books.seriesNumber
import dev.jotnar.skald.data.books.nextInSeries
import dev.jotnar.skald.data.books.groupBySeries
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.data.music.LOCAL
import dev.jotnar.skald.data.music.SourceFilter
import dev.jotnar.skald.data.smart.SmartList
import dev.jotnar.skald.ui.books.BookFilter
import dev.jotnar.skald.ui.books.BookSort
import dev.jotnar.skald.ui.books.BooksViewModel
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.matches
import dev.jotnar.skald.ui.books.remaining
import dev.jotnar.skald.ui.books.sortedFor
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.LocalDownloads
import dev.jotnar.skald.ui.components.RefreshBox
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.LibraryViewModel
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.playlists.NameDialog
import dev.jotnar.skald.ui.setup.pressScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Bytes en "2.4 GB" / "380 MB". */
fun sizeText(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f GB".format(java.util.Locale.ENGLISH, bytes / 1e9)
    bytes >= 1_000_000L -> str(R.string.mb_2, bytes / 1_000_000)
    bytes > 0 -> str(R.string.kb, bytes / 1000)
    else -> ""
}

private fun count(n: Int?) = n?.let { "%,d".format(java.util.Locale.ENGLISH, it) } ?: ""

/**
 * Pestaña Música del teléfono (tablero RDMusic): filas con icono en un cuadrado redondeado
 * (Artists, Albums, Songs…) y, debajo, las listas en fila, empezando por "New playlist".
 */
@Composable
fun RdMusicTab(
    vm: LibraryViewModel,
    serverConnected: Boolean,
    localEnabled: Boolean,
    smartLists: List<SmartList>,
    offline: Boolean,
    onSection: (String) -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    onPlaylist: (String) -> Unit,
    onSmart: (String) -> Unit,
    onNewSmart: () -> Unit,
    contentPadding: PaddingValues,
) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val permission = Manifest.permission.READ_MEDIA_AUDIO
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val includeLocal = localEnabled && granted
    LaunchedEffect(includeLocal, serverConnected) { vm.start(includeLocal, serverConnected) }
    LaunchedEffect(serverConnected) { if (serverConnected) vm.loadFavorites() }
    val scope = rememberCoroutineScope()
    val downloadsRepo = LocalDownloads.current
    val groups by (downloadsRepo?.groups ?: MutableStateFlow(emptyList())).collectAsStateWithLifecycle()
    val downloadedBytes = groups.filter { it.complete }.sumOf { it.bytes }
    var newPlaylist by remember { mutableStateOf(false) }
    var byName by rememberSaveable { mutableStateOf(false) }
    val player = LocalPlayer.current
    if (newPlaylist) NameDialog(str(R.string.new_playlist), "", str(R.string.create), { newPlaylist = false }) { name ->
        newPlaylist = false
        scope.launch { vm.createPlaylist(name)?.let(onPlaylist) }
    }
    val albums = (vm.albums as? Loadable.Ready)?.value
    val artists = (vm.artists as? Loadable.Ready)?.value
    val favs = (vm.favorites as? Loadable.Ready)?.value
    val list = rememberLazyListState()
    val scroll by remember { derivedStateOf { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 900f } }
    Box(Modifier.fillMaxSize()) {
        RdBackdrop(albums?.firstOrNull()?.cover ?: player.current?.cover, 0.30f, scroll = scroll)
        RdStatusScrim(list)
        RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()), modifier = Modifier.fillMaxSize()) {
                item(key = "top") {
                    Column {
                        RdTopRow(offline = offline) {
                            if (serverConnected && includeLocal) Box {
                                var menu by remember { mutableStateOf(false) }
                                RdIconButton(Icons.AutoMirrored.Rounded.Sort, str(R.string.sources), { menu = true }, fg = c.onv)
                                DropdownMenu(menu, { menu = false }) {
                                    listOf(SourceFilter.All to str(R.string.all_sources), SourceFilter.Server to str(R.string.server), SourceFilter.Local to str(R.string.this_phone)).forEach { (f, label) ->
                                        DropdownMenuItem({ Text(label, color = if (vm.filter == f) c.primary else c.onSurface) }, { menu = false; vm.changeFilter(f) })
                                    }
                                }
                            }
                            Box {
                                var menu by remember { mutableStateOf(false) }
                                RdIconButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true }, bg = c.s2)
                                DropdownMenu(menu, { menu = false }) {
                                    if (serverConnected) DropdownMenuItem({ Text(str(R.string.new_playlist)) }, { menu = false; newPlaylist = true }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
                                    if (serverConnected) DropdownMenuItem({ Text(str(R.string.new_smart_list)) }, { menu = false; onNewSmart() }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) })
                                    DropdownMenuItem({ Text(str(R.string.shuffle_everything)) }, { menu = false; scope.launch { player.play(vm.shuffleAll(), shuffled = true) } }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) })
                                    DropdownMenuItem({ Text(str(R.string.refresh)) }, { menu = false; vm.refresh() }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) })
                                    DropdownMenuItem({ Text(str(R.string.downloads)) }, { menu = false; onDownloads() }, leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null) })
                                    DropdownMenuItem({ Text(str(R.string.settings)) }, { menu = false; onSettings() }, leadingIcon = { Icon(Icons.Rounded.Settings, null) })
                                }
                            }
                        }
                        RdH1(str(R.string.music))
                    }
                }
                if (localEnabled && !granted) item(key = "allow") {
                    Surface(onClick = { ask.launch(permission) }, shape = RoundedCornerShape(20.dp), color = c.secondaryContainer, contentColor = c.onSecondaryContainer,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.Smartphone, null)
                            Text(str(R.string.allow_skald_to_read_the_music), style = rd(15, 550), modifier = Modifier.weight(1f))
                            Text(str(R.string.allow), style = rd(14, 700), color = c.primary)
                        }
                    }
                }
                if (!serverConnected && !includeLocal) {
                    item(key = "none") { ErrorMessage(str(R.string.connect_a_music_server_in_settings), onRetry = null, modifier = Modifier.padding(top = 40.dp)) }
                    return@LazyColumn
                }
                item(key = "rows") {
                    Column(Modifier.padding(top = 12.dp)) {
                        val rows = buildList {
                            add(Triple(Icons.Rounded.Person, str(R.string.artists), count(artists?.size)) to "artists")
                            add(Triple(Icons.Rounded.Album, str(R.string.albums), count(albums?.size)) to "albums")
                            if (serverConnected) add(Triple(Icons.Rounded.MusicNote, str(R.string.songs), count(albums?.sumOf { it.songCount })) to "songs")
                            if (serverConnected) add(Triple(Icons.Rounded.Favorite, str(R.string.favourites), count(favs?.tracks?.size)) to "favorites")
                            add(Triple(Icons.Rounded.DownloadForOffline, str(R.string.downloaded), sizeText(downloadedBytes)) to "downloaded")
                            if (localEnabled) add(Triple(Icons.Rounded.Smartphone, str(R.string.on_this_phone), count(albums?.filter { it.id.startsWith(LOCAL) }?.sumOf { it.songCount }?.takeIf { it > 0 })) to "local")
                            if (serverConnected) add(Triple(Icons.AutoMirrored.Rounded.TrendingUp, str(R.string.most_played), "") to "mostplayed")
                            if (serverConnected) add(Triple(Icons.Rounded.History, str(R.string.recently_played), "") to "recent")
                        }
                        // Tablet: en dos columnas (a todo el ancho, el número quedaba lejísimos del nombre).
                        val open: (String) -> Unit = { key -> if (key == "downloaded") onDownloads() else onSection(key) }
                        if (rdWide()) rows.chunked(2).forEachIndexed { i, pair ->
                            Row(Modifier.padding(horizontal = 8.dp)) {
                                pair.forEach { (r, key) -> Box(Modifier.weight(1f)) { LibraryRow(r.first, r.second, r.third, Modifier.rdEnter(i)) { open(key) } } }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        } else rows.forEachIndexed { i, (r, key) ->
                            LibraryRow(r.first, r.second, r.third, Modifier.rdEnter(i)) { open(key) }
                        }
                    }
                }
                if (serverConnected) item(key = "playlists") {
                    val playlists = ((vm.playlists as? Loadable.Ready)?.value.orEmpty()).let { l -> if (byName) l.sortedBy { it.name.lowercase() } else l.sortedByDescending { it.changed } }
                    Column(Modifier.padding(top = 22.dp)) {
                        RdH2(str(R.string.playlists), action = if (byName) str(R.string.recent) else str(R.string.sort), onAction = { byName = !byName })
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                            item(key = "new") {
                                Column(Modifier.width(108.dp).clickable { newPlaylist = true }) {
                                    Box(Modifier.size(108.dp).clip(RoundedCornerShape(24.dp)).background(c.s2), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Add, null, Modifier.size(36.dp), tint = c.primary)
                                    }
                                    Text(str(R.string.new_playlist), style = rd(14, 600), maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                                }
                            }
                            items(smartLists, key = { "s" + it.id }) { l ->
                                Column(Modifier.width(108.dp).clickable { onSmart(l.id) }) {
                                    dev.jotnar.skald.ui.smart.SmartTile(Modifier.size(108.dp), 24.dp, 36.dp)
                                    Text(l.name, style = rd(14, 600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                }
                            }
                            items(playlists, key = { it.id }) { p -> RdTile(p.cover, p.name, null, { onPlaylist(p.id) }, 108.dp, radius = 24.dp, placeholder = Icons.Rounded.QueueMusic) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryRow(icon: ImageVector, label: String, value: String, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Row(
        modifier.padding(horizontal = 12.dp, vertical = 1.dp).fillMaxWidth().height(52.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(16.dp)).clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(c.s2), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = c.primary) }
        Text(label, style = rd(17, 550), modifier = Modifier.weight(1f))
        Text(value, style = rd(14), color = c.onv)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(22.dp), tint = c.outline)
    }
}

/** Pantalla de una sección (Artists, Albums…) con la flecha atrás, el titular y la barra plegada. */
@Composable
fun RdSectionScreen(title: String, onBack: () -> Unit, bar: @Composable () -> Unit, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    val c = MaterialTheme.colorScheme
    val bottom = rdBottomPadding()
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            RdBackdrop(LocalPlayer.current.current?.cover, 0.22f)
            Column(Modifier.fillMaxSize()) {
                RdTopRow(start = 12.dp, leading = { RdIconButton(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back), onBack) }, actions = actions)
                RdH1(title, Modifier.padding(bottom = 8.dp))
                Box(Modifier.weight(1f)) { content(PaddingValues(bottom = bottom)) }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { bar() }
        }
    }
}

/**
 * Pestaña Libros del teléfono (tablero RDBooks): chips de estado, la tarjeta grande de "Continue"
 * y la biblioteca en portadas de 116 × 174.
 */
@Composable
fun RdBooksTab(vm: BooksViewModel, connected: Boolean, offline: Boolean, onBook: (String) -> Unit, contentPadding: PaddingValues, seriesView: SeriesView, onSeries: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val wideLib = rdWide()
    val player = LocalPlayer.current
    LaunchedEffect(connected) { if (connected) vm.load() }
    var series by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(series, connected) { if (series && connected) vm.loadSeries() }
    val list = rememberLazyListState()
    val scroll by remember { derivedStateOf { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 900f } }
    val hero = vm.continueItems.firstOrNull()
    Box(Modifier.fillMaxSize()) {
        RdBackdrop(hero?.cover ?: player.current?.cover, 0.30f, scroll = scroll)
        RdStatusScrim(list)
        RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()), modifier = Modifier.fillMaxSize()) {
                item(key = "top") {
                    Column {
                        RdTopRow(offline = offline) {
                            Box {
                                var menu by remember { mutableStateOf(false) }
                                RdIconButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true }, bg = c.s2)
                                DropdownMenu(menu, { menu = false }) {
                                    BookSort.entries.forEach { s ->
                                        DropdownMenuItem({ Text(str(R.string.sort_2, s.label)) }, { menu = false; vm.sort = s },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, tint = if (vm.sort == s) c.primary else c.onv) })
                                    }
                                    DropdownMenuItem({ Text(str(R.string.refresh)) }, { menu = false; vm.refresh() }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) })
                                }
                            }
                        }
                        RdH1(str(R.string.books))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            fun pick(f: BookFilter) { series = false; vm.filter = if (vm.filter == f) BookFilter.All else f }
                            RdChip(str(R.string.listening_filter), !series && vm.filter == BookFilter.InProgress, { pick(BookFilter.InProgress) })
                            RdChip(str(R.string.not_started), !series && vm.filter == BookFilter.NotStarted, { pick(BookFilter.NotStarted) })
                            RdChip(str(R.string.finished), !series && vm.filter == BookFilter.Finished, { pick(BookFilter.Finished) })
                            RdChip(str(R.string.series), series, { series = !series; vm.filter = BookFilter.All })
                        }
                    }
                }
                if (!connected) {
                    item(key = "none") { ErrorMessage(str(R.string.connect_audiobookshelf_in_settings_to_see_3), onRetry = null, modifier = Modifier.padding(top = 40.dp)) }
                    return@LazyColumn
                }
                if (hero != null && !series) item(key = "hero") { ContinueBook(hero, vm.starting == hero.id, { onBook(hero.id) }) {
                    val playing = player.current?.absItemId == hero.id && player.current?.absEpisodeId == null
                    if (playing) player.toggle() else vm.start(hero.id, null) { s, speed -> player.playSession(s, speed) }
                } }
                when (val state = vm.books) {
                    Loadable.Loading -> item(key = "loading") { CenteredLoading(Modifier.padding(top = 60.dp)) }
                    is Loadable.Failed -> item(key = "failed") { ErrorMessage(state.message, onRetry = vm::refresh, modifier = Modifier.padding(top = 40.dp)) }
                    is Loadable.Ready -> {
                        val books = state.value.filter { it.matches(vm.filter) }.sortedFor(vm.sort)
                        val seriesList = vm.series
                        if (series && seriesList == null) item(key = "seriesloading") { CenteredLoading(Modifier.padding(top = 60.dp)) }
                        else if (series) {
                            val groups = groupBySeries(state.value, seriesList.orEmpty())
                            val cols = when (seriesView) {
                                SeriesView.Grid -> if (wideLib) 5 else 2
                                SeriesView.Fan -> if (wideLib) 2 else 1
                            }
                            itemsIndexed(groups.chunked(cols), key = { _, row -> "series:${row.first().first.id}" }) { i, row ->
                                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = if (i == 0) 20.dp else 0.dp, bottom = 18.dp).rdEnter(i), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    row.forEach { (s, l) ->
                                        Box(Modifier.weight(1f)) {
                                            if (seriesView == SeriesView.Grid) SeriesStack(s.name, l) { onSeries(s.id) }
                                            else SeriesFan(s.name, l) { onSeries(s.id) }
                                        }
                                    }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (groups.isEmpty()) item(key = "noseries") { Text(str(R.string.none_of_your_books_is_part), style = rd(15), color = c.onv, modifier = Modifier.padding(20.dp)) }
                        } else {
                            item(key = "libhead") {
                                RdH2(str(R.string.in_your_library), Modifier.padding(top = 24.dp), action = if (vm.sort == BookSort.Author) str(R.string.recent) else str(R.string.authors),
                                    onAction = { vm.sort = if (vm.sort == BookSort.Author) BookSort.Recent else BookSort.Author })
                            }
                            val cols = if (wideLib) 6 else 3
                            itemsIndexed(books.chunked(cols), key = { _, row -> row.first().id }) { i, row ->
                                Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp).rdEnter(i), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { b -> Box(Modifier.weight(1f)) { BookCover(b, null) { onBook(b.id) } } }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            if (books.isEmpty()) item(key = "nobooks") { Text(str(R.string.no_books_here), style = rd(15), color = c.onv, modifier = Modifier.padding(20.dp)) }
                        }
                    }
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

private fun bookState(b: Book): String {
    val p = b.progress
    return when {
        p == null || p.fraction <= 0.0 -> str(R.string.not_started)
        p.finished -> str(R.string.finished)
        else -> "${(p.fraction * 100).toInt()}% · ${remaining(b.durationSec, p)}"
    }
}

@Composable
private fun BookCover(b: Book, width: Dp?, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column((if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = onClick)) {
        Cover(b.cover, Modifier.fillMaxWidth().aspectRatio(116f / 174f), RoundedCornerShape(16.dp), Icons.Rounded.AutoStories)
        Text(b.title, style = rd(14, 650), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(bookState(b), style = rd(12), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun seriesCount(books: List<Book>): String {
    val done = books.count { it.progress?.finished == true }
    return plural(R.plurals.series_books, books.size) + if (done > 0) " · " + plural(R.plurals.series_finished, done) else ""
}

/** Cuántos libros tiene la serie, sobre la portada de delante. */
@Composable
private fun CountBadge(n: Int, modifier: Modifier) {
    Box(modifier.padding(8.dp).heightIn(min = 30.dp).widthIn(min = 30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text("$n", style = rd(14, 750), color = Color.White)
    }
}

/** Serie como pila: la portada del primero delante y hasta dos asomando por detrás. */
@Composable
private fun SeriesStack(name: String, books: List<Book>, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val step = 10.dp
            for (i in minOf(books.size, 3) - 1 downTo 0) {
                Box(Modifier.fillMaxSize().padding(start = step * i, end = step * (2 - i), top = step * (2 - i), bottom = step * i)) {
                    Cover(books[i].cover, Modifier.fillMaxSize(), RoundedCornerShape(16.dp), Icons.Rounded.AutoStories)
                    if (i > 0) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color.Black.copy(alpha = 0.22f * i)))
                    else CountBadge(books.size, Modifier.align(Alignment.TopEnd))
                }
            }
        }
        Text(name, style = rd(15, 700), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(seriesCount(books), style = rd(12), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Serie como abanico: hasta seis portadas solapadas a lo ancho de la tarjeta. */
@Composable
private fun SeriesFan(name: String, books: List<Book>, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(16.dp), color = c.s2, contentColor = c.onSurface, modifier = Modifier.fillMaxWidth()) {
        Column {
            BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp)) {
                val side = 150.dp
                val n = minOf(books.size, 6)
                val step = if (n > 1) minOf((maxWidth - side) / (n - 1), side * 0.66f) else 0.dp
                // Con uno o dos libros no llena el ancho: al centro, no pegado a un lado.
                val start = (maxWidth - side - step * (n - 1)) / 2
                for (i in n - 1 downTo 0) Cover(books[i].cover, Modifier.offset(x = start + step * i).size(side), RoundedCornerShape(16.dp), Icons.Rounded.AutoStories)
                CountBadge(books.size, Modifier.align(Alignment.TopEnd))
            }
            Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, style = rd(16, 700), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(seriesCount(books), style = rd(14), color = c.onv, maxLines = 1)
            }
        }
    }
}

/** Una serie abierta: seguir por donde toca y sus libros en orden. */
@Composable
fun RdSeries(vm: BooksViewModel, id: String, onBack: () -> Unit, onBook: (String) -> Unit, bar: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    LaunchedEffect(id) { vm.loadSeries() }
    val state = vm.books
    val group = (state as? Loadable.Ready)?.let { ready -> vm.series?.let { groupBySeries(ready.value, it) } }?.firstOrNull { it.first.id == id }
    RdSectionScreen(group?.first?.name ?: str(R.string.series), onBack, bar) { padding ->
        Box(Modifier.fillMaxSize()) {
            when {
                state is Loadable.Failed -> ErrorMessage(state.message, onRetry = vm::refresh, modifier = Modifier.padding(top = 40.dp))
                state is Loadable.Loading || vm.series == null -> CenteredLoading(Modifier.padding(top = 60.dp))
                group == null -> Text(str(R.string.none_of_your_books_is_part), style = rd(15), color = c.onv, modifier = Modifier.padding(20.dp))
                else -> {
                    val (s, books) = group
                    val next = nextInSeries(books)
                    LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                        item(key = "about") {
                            val authors = books.map { it.author }.distinct()
                            Text(listOfNotNull(authors.singleOrNull(), seriesCount(books)).joinToString(" · "), style = rd(15), color = c.onv, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp))
                        }
                        if (next != null) item(key = "next") {
                            val (i, book) = next
                            val number = seriesNumber(book, s.name) ?: "${i + 1}"
                            val started = (book.progress?.fraction ?: 0.0) > 0.0
                            Surface(
                                onClick = { vm.start(book.id, null) { session, speed -> player.playSession(session, speed) } },
                                shape = CircleShape, color = c.primary, contentColor = c.onPrimary,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).widthIn(max = 640.dp).fillMaxWidth().height(52.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (vm.starting == book.id) LoadingIndicator(Modifier.size(28.dp), color = c.onPrimary)
                                    else Text(str(if (started) R.string.continue_book_n else R.string.start_book_n, number), style = rd(16, 700))
                                }
                            }
                        }
                        itemsIndexed(books, key = { _, b -> b.id }) { i, b ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onBook(b.id) }.padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(seriesNumber(b, s.name) ?: "${i + 1}", style = rd(15, 700), color = c.onv, modifier = Modifier.widthIn(min = 20.dp))
                                Cover(b.cover, Modifier.size(72.dp), RoundedCornerShape(12.dp), Icons.Rounded.AutoStories)
                                Column(Modifier.weight(1f)) {
                                    Text(b.title, style = rd(15, 700), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(bookState(b), style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    b.progress?.takeIf { !it.finished && it.fraction > 0.0 }?.let { RdProgress(it.fraction.toFloat(), Modifier.padding(top = 6.dp).width(120.dp)) }
                                }
                            }
                        }
                    }
                }
            }
            vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
        }
    }
}

@Composable
private fun ContinueBook(b: Book, starting: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val playing = player.current?.absItemId == b.id && player.isPlaying
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(32.dp), color = c.s2,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp).then(if (rdWide()) Modifier.widthIn(max = 640.dp) else Modifier).fillMaxWidth().height(196.dp).rdEnter(0),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Cover(b.cover, Modifier.width(110.dp).fillMaxHeight(), RoundedCornerShape(18.dp), Icons.Rounded.AutoStories)
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Text(str(R.string.continue_label), style = rd(13, 650), color = c.primary)
                Text(b.title, style = rd(20, 750, androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                Text(b.author, style = rd(14), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                RdProgress((b.progress?.fraction ?: 0.0).toFloat(), Modifier.fillMaxWidth(), height = 6.dp)
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(remaining(b.durationSec, b.progress), style = rd(13), color = c.onv, modifier = Modifier.weight(1f))
                    Surface(onClick = onPlay, shape = RoundedCornerShape(16.dp), color = c.primary, contentColor = c.onPrimary, modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                starting -> LoadingIndicator(Modifier.size(26.dp), color = c.onPrimary)
                                playing -> Icon(Icons.Rounded.Pause, str(R.string.pause), Modifier.size(26.dp))
                                else -> Icon(Icons.Rounded.PlayArrow, str(R.string.resume_2), Modifier.size(26.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Pestaña Podcasts del teléfono: la cabecera del rediseño encima de la pantalla de siempre. */
@Composable
fun RdPodcastsTab(offline: Boolean, onRefresh: () -> Unit, content: @Composable (PaddingValues) -> Unit, contentPadding: PaddingValues) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize()) {
        RdBackdrop(LocalPlayer.current.current?.cover, 0.26f)
        Column(Modifier.fillMaxSize()) {
            RdTopRow(offline = offline) { RdIconButton(Icons.Rounded.Refresh, str(R.string.refresh), onRefresh, bg = c.s2) }
            RdH1(str(R.string.podcasts), Modifier.padding(bottom = 8.dp))
            Box(Modifier.weight(1f)) { content(contentPadding) }
        }
    }
}
