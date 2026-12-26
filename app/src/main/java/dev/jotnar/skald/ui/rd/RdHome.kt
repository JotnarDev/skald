package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.R
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Button
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.data.settings.HomeSection
import dev.jotnar.skald.data.settings.HomeLayout
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.components.UpdateCard
import dev.jotnar.skald.data.update.Update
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import dev.jotnar.skald.data.music.AlbumPick
import dev.jotnar.skald.data.music.HomeMix
import dev.jotnar.skald.data.music.MixKind
import dev.jotnar.skald.data.music.Suggestions
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.replay.Replay
import dev.jotnar.skald.data.replay.ReplaySummary
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.remaining
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.RefreshBox
import dev.jotnar.skald.ui.home.ContinueItem
import dev.jotnar.skald.ui.home.ContinueKind
import dev.jotnar.skald.ui.home.HomeSources
import dev.jotnar.skald.ui.home.HomeViewModel
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.setup.pressScale
import java.text.DateFormat
import java.util.Date

/** Una fila de "Continue": música, libro, episodio o un álbum escuchado hace poco. */
private class ContRow(
    val key: String, val kind: ContinueKind, val cover: String?, val icon: ImageVector, val title: String, val subtitle: String,
    val progress: Float?, val playing: Boolean, val isPlaying: Boolean,
    val onPlay: () -> Unit, val openLabel: String, val onOpen: (() -> Unit)?,
)

/**
 * Inicio del teléfono (tableros RDHome y RDHomeScrolled): "Listen now", chips de tipo, "Continue" en
 * columnas de cuatro filas que se pasan de lado, la tarjeta de Replay, lo añadido, tus libros y los
 * episodios nuevos.
 */
@Composable
fun RdHome(
    vm: HomeViewModel,
    sources: HomeSources,
    replay: ReplaySummary?,
    offline: Boolean,
    onAlbum: (String) -> Unit,
    onBook: (String) -> Unit,
    onPodcast: (String) -> Unit,
    onBooksTab: () -> Unit,
    onMusicTab: () -> Unit,
    onSettings: () -> Unit,
    onReplay: () -> Unit,
    onMix: (MixCard) -> Unit,
    contentPadding: PaddingValues,
    update: Update? = null,
    onDismissUpdate: () -> Unit = {},
    layout: HomeLayout = HomeLayout(),
) {
    LaunchedEffect(sources) { vm.show(sources, withSuggestions = true) }
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    val scroll by remember { derivedStateOf { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 900f } }
    val filter = vm.continueFilter
    fun shows(k: ContinueKind) = filter == null || filter == k

    val rows = buildRows(vm, onAlbum, onBook, onPodcast).filter { shows(it.kind) }
    Box(Modifier.fillMaxSize()) {
        RdBackdrop(player.current?.cover ?: rows.firstOrNull()?.cover, 0.40f, scroll = scroll)
        RdStatusScrim(list)
        RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()), modifier = Modifier.fillMaxSize()) {
                item(key = "top") {
                    Column {
                        RdTopRow(offline = offline, leading = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(26.dp), tint = c.primary) }) {
                            RdIconButton(Icons.Rounded.MoreVert, str(R.string.settings), onSettings, bg = c.s2)
                        }
                        RdH1(str(R.string.listen_now))
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RdChip(str(R.string.filter_all_home), filter == null, { vm.continueFilter = null }, Icons.Rounded.Explore)
                            if (sources.server || sources.local) RdChip(str(R.string.music), filter == ContinueKind.Music, { vm.continueFilter = ContinueKind.Music }, Icons.Rounded.MusicNote)
                            if (sources.abs) RdChip(str(R.string.books), filter == ContinueKind.Audiobooks, { vm.continueFilter = ContinueKind.Audiobooks }, Icons.Rounded.AutoStories)
                            if (sources.abs) RdChip(str(R.string.podcasts), filter == ContinueKind.Podcasts, { vm.continueFilter = ContinueKind.Podcasts }, Icons.Rounded.Podcasts)
                        }
                    }
                }
                if (update != null) item(key = "update") { UpdateCard(update, onDismissUpdate, Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) }
                if (!sources.any) {
                    item(key = "nothing") { EmptyNote(str(R.string.nothing_connected_yet_open_settings_to)) }
                    return@LazyColumn
                }
                if (vm.loading && rows.isEmpty()) item(key = "loading") { CenteredLoading(Modifier.padding(top = 80.dp)) }
                // En el orden elegido en Ajustes.
                layout.visible.forEach { section ->
                    when (section) {
                        HomeSection.MostPlayed -> if (shows(ContinueKind.Music) && vm.mostPlayed.isNotEmpty()) item(key = "mostplayed") { MostPlayedSection(vm.mostPlayed) }
                        HomeSection.Continue -> if (rows.isNotEmpty()) item(key = "continue") { ContinueSection(rows) }
                        HomeSection.Replay -> if (filter == null && replay != null && !replay.isEmpty) item(key = "replay") {
                            // Tablet: la tarjeta no pasa de 520 dp (a todo el ancho era un bloque enorme).
                            ReplayCard(replay, onReplay, Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).then(if (rdWide()) Modifier.widthIn(max = 520.dp) else Modifier).rdEnter(2))
                        }
                        HomeSection.Mixes -> if (shows(ContinueKind.Music)) mixes(vm.suggestions, onMix)
                        HomeSection.Discover -> if (shows(ContinueKind.Music)) albums("discover", str(R.string.albums_to_discover), vm.suggestions.albums, onAlbum)
                        HomeSection.Because -> if (shows(ContinueKind.Music)) vm.suggestions.because?.let { albums("because", str(R.string.because_you_listen, it.artist), it.albums, onAlbum) }
                        HomeSection.Added -> if (shows(ContinueKind.Music) && vm.recentlyAdded.isNotEmpty()) item(key = "added") {
                            Column(Modifier.padding(top = 28.dp)) {
                                RdH2(str(R.string.recently_added), action = str(R.string.see_all), onAction = onMusicTab)
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(vm.recentlyAdded, key = { it.id }) { a -> RdTile(a.cover, a.title, a.artist, { onAlbum(a.id) }, 156.dp, radius = 20.dp, placeholder = Icons.Rounded.Album) }
                                }
                            }
                        }
                        HomeSection.Books -> if (shows(ContinueKind.Audiobooks) && vm.yourBooks.isNotEmpty()) item(key = "books") {
                            Column(Modifier.padding(top = 26.dp)) {
                                RdH2(str(R.string.your_books), action = str(R.string.library), onAction = onBooksTab)
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(vm.yourBooks, key = { it.id }) { b ->
                                        RdTile(b.cover, b.title, null, { onBook(b.id) }, 120.dp, 180.dp, 16.dp, Icons.Rounded.AutoStories) {
                                            RdProgress((b.progress?.fraction ?: 0.0).toFloat(), Modifier.padding(top = 8.dp).fillMaxWidth())
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.Episodes -> if (shows(ContinueKind.Podcasts) && vm.newEpisodes.isNotEmpty()) item(key = "episodes") {
                            Column(Modifier.padding(top = 26.dp)) {
                                RdH2(str(R.string.new_episodes))
                                vm.newEpisodes.forEachIndexed { i, e ->
                                    val ep = e.episode ?: return@forEachIndexed
                                    val pod = e.podcast ?: return@forEachIndexed
                                    val thisOne = player.current?.absEpisodeId == ep.id
                                    var menu by remember { mutableStateOf(false) }
                                    RdRow(
                                        pod.cover, ep.title,
                                        listOfNotNull(ep.publishedAt?.let { dayLabel(it) }, remaining(ep.durationSec, ep.progress)).joinToString(" · "),
                                        onClick = { if (thisOne) player.toggle() else vm.start(pod.id, ep.id) { s, speed -> player.playSession(s, speed) } },
                                        accent = thisOne, placeholder = Icons.Rounded.Podcasts, modifier = Modifier.rdEnter(i),
                                    ) {
                                        Box {
                                            RdIconButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true }, size = 40.dp, fg = c.onv)
                                            DropdownMenu(menu, { menu = false }) {
                                                DropdownMenuItem({ Text(if (thisOne && player.isPlaying) str(R.string.pause) else str(R.string.play)) }, {
                                                    menu = false
                                                    if (thisOne) player.toggle() else vm.start(pod.id, ep.id) { s, speed -> player.playSession(s, speed) }
                                                }, leadingIcon = { Icon(if (thisOne && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null) })
                                                DropdownMenuItem({ Text(str(R.string.open_podcast)) }, { menu = false; onPodcast(pod.id) }, leadingIcon = { Icon(Icons.Rounded.Podcasts, null) })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!vm.loading && rows.isEmpty() && vm.suggestions.mixes.isEmpty() && vm.recentlyAdded.isEmpty() && vm.yourBooks.isEmpty() && vm.newEpisodes.isEmpty() && vm.mostPlayed.isEmpty()) item(key = "empty") {
                    EmptyNote(str(R.string.play_something_and_it_will_show))
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

/** Un mix tal como se enseña: lo que necesita su pantalla. */
data class MixCard(val id: String, val title: String, val subtitle: String, val cover: String?)

private fun cards(mixes: List<HomeMix>): List<MixCard> {
    // Portadas distintas para que los mixes no parezcan el mismo.
    val used = HashSet<String?>()
    return mixes.map { m ->
        val cover = m.songs.firstOrNull { it.track.cover !in used }?.track?.cover ?: m.songs.firstOrNull()?.track?.cover
        used += cover
        val artists = m.songs.map { it.track.artist }.distinct().take(3).joinToString(", ")
        val (title, subtitle) = when (m.kind) {
            MixKind.Discover -> str(R.string.mix_discover) to str(R.string.mix_discover_sub)
            MixKind.Daily -> str(R.string.mix_daily, m.number) to "${m.genre} · $artists"
            MixKind.Unheard -> str(R.string.mix_unheard) to str(R.string.mix_unheard_sub)
            MixKind.Forgotten -> str(R.string.forgotten_favourites) to str(R.string.mix_forgotten_sub)
            MixKind.Repeat -> str(R.string.on_repeat) to str(R.string.mix_repeat_sub)
        }
        MixCard(m.id, title, subtitle, cover)
    }
}

private fun LazyListScope.mixes(s: Suggestions, onMix: (MixCard) -> Unit) {
    if (s.mixes.isNotEmpty()) item(key = "mixes") {
        val cards = remember(s.mixes) { cards(s.mixes) }
        TileRow(str(R.string.made_for_you)) {
            items(cards, key = { it.id }) { m -> RdTile(m.cover, m.title, m.subtitle, { onMix(m) }, 156.dp, radius = 20.dp, placeholder = Icons.Rounded.MusicNote) }
        }
    }
}

/** "Albums to discover" y "Because you listen to…". */
private fun LazyListScope.albums(key: String, title: String, picks: List<AlbumPick>, onAlbum: (String) -> Unit) {
    if (picks.isNotEmpty()) item(key = key) {
        TileRow(title) {
            items(picks, key = { it.id }) { a -> RdTile(a.cover, a.title, a.artist, { onAlbum(a.id) }, 156.dp, radius = 20.dp, placeholder = Icons.Rounded.Album) }
        }
    }
}

@Composable
private fun TileRow(title: String, tiles: LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 28.dp)) {
        RdH2(title)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp), content = tiles)
    }
}

@Composable
private fun EmptyNote(text: String) = Text(
    text, style = rd(15, line = 21.sp), color = MaterialTheme.colorScheme.onv,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 40.dp),
)

@Composable
private fun buildRows(vm: HomeViewModel, onAlbum: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit): List<ContRow> {
    val player = LocalPlayer.current
    val out = mutableListOf<ContRow>()
    vm.continueItems.forEach { item ->
        when (item) {
            is ContinueItem.Music -> {
                val t = item.last.current ?: return@forEach
                val playing = player.current?.id == t.id
                out += ContRow(
                    "music", ContinueKind.Music, t.cover, Icons.Rounded.Album, t.title, listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · "),
                    null, playing, playing && player.isPlaying,
                    onPlay = { if (playing) player.toggle() else player.play(item.last.tracks, item.last.index, startMs = item.last.positionMs) },
                    openLabel = str(R.string.go_to_album), onOpen = t.albumId?.let { id -> { onAlbum(id) } },
                )
            }
            is ContinueItem.Spoken -> {
                val i = item.item
                val ep = i.episode
                val itemId = ep?.let { i.podcast!!.id } ?: i.book!!.id
                val playing = if (ep != null) player.current?.absEpisodeId == ep.id else player.current?.absItemId == itemId && player.current?.absEpisodeId == null
                val progress = ep?.progress ?: i.book?.progress
                out += ContRow(
                    ep?.id ?: itemId, if (ep != null) ContinueKind.Podcasts else ContinueKind.Audiobooks,
                    ep?.let { i.podcast!!.cover } ?: i.book!!.cover, if (ep != null) Icons.Rounded.Podcasts else Icons.Rounded.AutoStories,
                    ep?.title ?: i.book!!.title,
                    listOf(if (ep != null) i.podcast!!.title else i.book!!.author, remaining(ep?.durationSec ?: i.book!!.durationSec, progress)).filter { it.isNotBlank() }.joinToString(" · "),
                    (progress?.fraction ?: 0.0).toFloat(), playing, playing && player.isPlaying,
                    onPlay = { if (playing) player.toggle() else vm.start(itemId, ep?.id) { s, speed -> player.playSession(s, speed) } },
                    openLabel = if (ep != null) str(R.string.open_podcast) else str(R.string.open_book),
                    onOpen = { if (ep != null) onPodcast(itemId) else onBook(itemId) },
                )
            }
        }
    }
    // Detrás, los álbumes escuchados hace poco (lienzo: "God of War Ragnarök · Bear McCreary · album").
    vm.recentlyPlayed.forEach { a ->
        out += ContRow(
            "album:" + a.id, ContinueKind.Music, a.cover, Icons.Rounded.Album, a.title, str(R.string.album_2, a.artist),
            null, false, false, onPlay = { onAlbum(a.id) }, openLabel = str(R.string.go_to_album), onOpen = { onAlbum(a.id) },
        )
    }
    return out.distinctBy { it.key }
}

/**
 * Las más escuchadas, en páginas de cuatro como "Continue". Tocar una reproduce desde ahí; se enseñan las
 * primeras [MOST_PLAYED_SHOWN], y la lista entera suena seguida.
 */
@Composable
private fun MostPlayedSection(tracks: List<Track>) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    Column(Modifier.padding(top = 18.dp)) {
        RdH2(str(R.string.most_played)) {
            Button(onClick = { player.play(tracks) }, contentPadding = PaddingValues(start = 14.dp, end = 18.dp)) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
                Text(str(R.string.play), style = rd(14, 600), modifier = Modifier.padding(start = 6.dp))
            }
        }
        val pages = tracks.take(MOST_PLAYED_SHOWN).chunked(4)
        val pager = rememberPagerState { pages.size }
        HorizontalPager(
            pager, pageSize = PageSize.Fixed(320.dp), pageSpacing = 12.dp, contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
            verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 6.dp),
        ) { p ->
            Column {
                pages[p].forEachIndexed { i, t ->
                    val index = p * 4 + i
                    val playing = player.current?.id == t.id
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clickable { if (playing) player.toggle() else player.play(tracks, index) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${index + 1}", style = rd(14, 700), color = c.primary, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
                        Cover(t.cover, Modifier.padding(start = 8.dp).size(52.dp), RoundedCornerShape(12.dp), Icons.Rounded.MusicNote)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(t.title, style = rd(16, 600), color = if (playing) c.primary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        if (pages.size > 1) PageDots(pages.size, pager.currentPage)
    }
}

private const val MOST_PLAYED_SHOWN = 20

@Composable
private fun PageDots(count: Int, current: Int) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(start = 20.dp, top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val on = i == current
            val w by androidx.compose.animation.core.animateDpAsState(if (on) 18.dp else 6.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "dot")
            Box(Modifier.width(w).height(6.dp).clip(CircleShape).background(if (on) c.primary else c.dim))
        }
    }
}

/** "Continue": columnas de cuatro filas (paso de 70 dp) que se pasan de lado; la siguiente asoma. */
@Composable
private fun ContinueSection(rows: List<ContRow>) {
    val c = MaterialTheme.colorScheme
    var grid by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(top = 18.dp)) {
        RdH2(str(R.string.continue_label)) {
            RdIconButton(if (grid) Icons.Rounded.ViewAgenda else Icons.Outlined.GridView, if (grid) str(R.string.show_as_pages) else str(R.string.show_as_grid), { grid = !grid }, size = 40.dp, fg = c.onv, iconSize = 22.dp)
        }
        if (grid) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp)) { rows.forEachIndexed { i, r -> ContinueRow(r, Modifier.rdEnter(i)) } }
            return@Column
        }
        val pages = rows.chunked(4)
        val pager = rememberPagerState { pages.size }
        LaunchedEffect(rows.firstOrNull()?.key) { pager.animateScrollToPage(0) }
        HorizontalPager(
            pager, pageSize = PageSize.Fixed(320.dp), pageSpacing = 12.dp, contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
            verticalAlignment = Alignment.Top, modifier = Modifier.padding(top = 2.dp),
        ) { p ->
            Column { pages[p].forEachIndexed { i, r -> ContinueRow(r, Modifier.rdEnter(i + p)) } }
        }
        if (pages.size > 1) PageDots(pages.size, pager.currentPage)
    }
}

@Composable
private fun ContinueRow(r: ContRow, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().height(70.dp).padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = r.onPlay),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(r.cover, Modifier.size(56.dp), RoundedCornerShape(12.dp), r.icon)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(r.title, style = rd(16, 600), color = if (r.playing) c.primary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(r.subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                if (r.progress != null) RdProgress(r.progress, Modifier.padding(top = 6.dp).width(120.dp))
            }
        }
        Box {
            RdIconButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true }, size = 40.dp, fg = c.onv)
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(if (r.isPlaying) str(R.string.pause) else if (r.playing) str(R.string.resume_2) else str(R.string.play)) }, { menu = false; r.onPlay() },
                    leadingIcon = { Icon(if (r.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null) })
                r.onOpen?.let { open -> DropdownMenuItem({ Text(r.openLabel) }, { menu = false; open() }, leadingIcon = { Icon(r.icon, null) }) }
            }
        }
    }
}

/** Tarjeta de Replay (pc, radio 32, 168 dp) con la portada más escuchada girada 10°. */
@Composable
fun ReplayCard(s: ReplaySummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(32.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer,
        modifier = modifier.fillMaxWidth().height(168.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(Modifier.fillMaxSize()) {
            val cover = s.topSongs.firstOrNull()?.play?.cover ?: s.topArtists.firstOrNull()?.cover
            if (cover != null) Cover(
                cover,
                Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = 22.dp).size(132.dp).rotate(10f).shadow(20.dp, RoundedCornerShape(44.dp)),
                RoundedCornerShape(44.dp),
            )
            Column(Modifier.padding(horizontal = 22.dp, vertical = 20.dp)) {
                Text(str(R.string.your_replay, s.name.replaceFirstChar { it.uppercase() }), style = rd(14, 600), modifier = Modifier.graphicsLayer { alpha = 0.85f })
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
                    Text(Replay.number(s.minutes), style = rd(44, 800, 52.sp, (-1).sp))
                    Text(str(R.string.min_4), style = rd(20, 600), modifier = Modifier.padding(bottom = 7.dp))
                }
                Spacer(Modifier.height(8.dp))
                s.topArtists.firstOrNull()?.let { Text(str(R.string.top_artist, it.name), style = rd(14), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(220.dp)) }
                s.spoken.firstOrNull { !it.podcast }?.let { Text(str(R.string.top_book, it.title), style = rd(14), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(220.dp)) }
            }
        }
    }
}

/** "Today", "Yesterday" o la fecha. */
fun dayLabel(ms: Long): String {
    val days = java.util.concurrent.TimeUnit.MILLISECONDS.toDays(
        java.time.LocalDate.now().toEpochDay() * 86_400_000L - java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay() * 86_400_000L,
    )
    return when (days) {
        0L -> str(R.string.today)
        1L -> str(R.string.yesterday)
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
    }
}
