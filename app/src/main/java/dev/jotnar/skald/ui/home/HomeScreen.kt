@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.home

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.components.UpdateCard
import dev.jotnar.skald.data.update.Update
import androidx.compose.foundation.interaction.collectIsFocusedAsState

import dev.jotnar.skald.ui.components.focusFrame
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.OpenInFull
import dev.jotnar.skald.ui.player.rememberPosition
import dev.jotnar.skald.ui.player.rememberGlobalSec
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.books.Progress
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.ProgressLine
import dev.jotnar.skald.ui.books.remaining
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.SkaldLogo
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.AlbumTile
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme
import java.text.DateFormat
import java.util.Date

/**
 * Inicio: "Continue listening" mezcla libros, episodios y la última música (lo más reciente
 * primero); debajo, álbumes escuchados y añadidos hace poco y los episodios nuevos.
 */
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    sources: HomeSources,
    onAlbum: (String) -> Unit,
    onMusicTab: () -> Unit,
    onBook: (String) -> Unit,
    onPodcast: (String) -> Unit,
    onPodcastsTab: () -> Unit,
    onOpenPlayer: () -> Unit,
    onSettings: () -> Unit,
    onDownloads: () -> Unit,
    contentPadding: PaddingValues,
    update: Update? = null,
    onDismissUpdate: () -> Unit = {},
) {
    LaunchedEffect(sources) { vm.show(sources) }
    if (!sources.any) { NothingConnected(onSettings); return }
    val player = LocalPlayer.current
    val playing = player.current
    val downloadsRepo = dev.jotnar.skald.ui.components.LocalDownloads.current
    val allDownloads by (downloadsRepo?.groups ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())).collectAsStateWithLifecycle()
    val downloaded = allDownloads.filter { it.complete }
    // La tarjeta llega cuando la lista ya está puesta y se colaría por encima, fuera de la pantalla.
    val list = rememberLazyListState()
    // El foco va a "Sonando ahora" solo al entrar: la lista recompone la tarjeta al volver a subir.
    var heroFocused by remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(update != null) { if (update != null && list.firstVisibleItemIndex <= 1) list.scrollToItem(0) }
    dev.jotnar.skald.ui.components.RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        val empty = playing == null && vm.continueItems.isEmpty() && vm.recentlyPlayed.isEmpty() && vm.recentlyAdded.isEmpty() && vm.newEpisodes.isEmpty() && downloaded.isEmpty()
        when {
            vm.loading && empty -> CenteredLoading()
            empty -> NothingYet()
            else -> LazyColumn(
                state = list,
                contentPadding = PaddingValues(top = 0.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (update != null) item(key = "update") { UpdateCard(update, onDismissUpdate, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)) }
                if (playing != null) item(key = "now") { NowHero(playing, onOpenPlayer, focusOnEntry = { !heroFocused.also { heroFocused = true } }) }
                var section = 0
                if (vm.continueItems.isNotEmpty()) {
                    val n = section++
                    item(key = "continue") {
                        Section(n, str(R.string.continue_listening)) {
                            val row = rememberLazyListState()
                            val shown = vm.continueItems
                            // Lo más reciente va primero: si cambia el orden, se vuelve al principio.
                            LaunchedEffect(shown.firstOrNull()?.key()) { row.animateScrollToItem(0) }
                            LazyRow(state = row, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(shown, key = { it.key() }) { c ->
                                    ContinueCard(c, vm, Modifier.animateItem())
                                }
                            }
                        }
                    }
                }
                if (vm.recentlyPlayed.isNotEmpty()) {
                    val n = section++
                    item(key = "played") { AlbumShelf(n, str(R.string.recently_played), vm.recentlyPlayed, onAlbum, onMusicTab) }
                }
                if (vm.newEpisodes.isNotEmpty()) {
                    val n = section++
                    item(key = "episodes") {
                        Section(n, str(R.string.new_episodes), onMore = onPodcastsTab) {
                            SpokenTheme(podcast = true) {
                                Column { vm.newEpisodes.forEach { e -> NewEpisodeRow(e, vm.starting == e.episode?.id, onOpen = { onPodcast(e.podcast!!.id) }) {
                                    vm.start(e.podcast!!.id, e.episode!!.id) { s, speed -> player.playSession(s, speed) }
                                } } }
                            }
                        }
                    }
                }
                if (downloaded.isNotEmpty()) {
                    val n = section++
                    item(key = "downloads") {
                        Section(n, str(R.string.downloaded), onMore = onDownloads) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(downloaded, key = { it.group }) { g -> DownloadedTile(g, onAlbum, onBook, onPodcast) }
                            }
                        }
                    }
                }
                if (vm.recentlyAdded.isNotEmpty()) {
                    val n = section++
                    item(key = "added") { AlbumShelf(n, str(R.string.recently_added), vm.recentlyAdded, onAlbum, onMusicTab) }
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

private fun ContinueItem.key() = when (this) {
    is ContinueItem.Music -> "music"
    is ContinueItem.Spoken -> item.episode?.id ?: item.book?.id ?: ""
}

/** Sección con título (20/600) y "See all"; entra subiendo, un poco después que la anterior. */
@Composable
private fun Section(index: Int, title: String, onMore: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = entrance(60L * index, MaterialTheme.motionScheme.slowSpatialSpec())
    val px = with(LocalDensity.current) { 32.dp.toPx() }
    Column(Modifier.rise(p.value, px)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 20.dp, bottom = 10.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600), modifier = Modifier.weight(1f))
            if (onMore != null) Text(
                str(R.string.see_all), fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onMore).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
        content()
    }
}

@Composable
private fun AlbumShelf(index: Int, title: String, albums: List<Album>, onAlbum: (String) -> Unit, onMore: () -> Unit) = Section(index, title, onMore) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums, key = { it.id }) { a -> SmallTile(a.cover, Icons.Rounded.Album, a.title, a.artist) { onAlbum(a.id) } }
    }
}

@Composable
private fun ContinueCard(c: ContinueItem, vm: HomeViewModel, modifier: Modifier) {
    val player = LocalPlayer.current
    when (c) {
        is ContinueItem.Music -> {
            val t = c.last.current ?: return
            val playing = player.current?.id == t.id
            val frac = if (t.durationMs > 0) c.last.positionMs.toDouble() / t.durationMs else 0.0
            TvContinueCard(
                modifier, t.cover, Icons.Rounded.Album, str(R.string.music), t.title, t.artist,
                Progress(c.last.positionMs / 1000.0, frac, false, c.last.at).takeIf { frac > 0.01 },
                playing = playing, isPlaying = playing && player.isPlaying, starting = false,
                onPlay = { if (playing) player.toggle() else player.play(c.last.tracks, c.last.index, startMs = c.last.positionMs) },
            )
        }
        is ContinueItem.Spoken -> SpokenTheme(podcast = c.item.episode != null) {
            val i = c.item
            val ep = i.episode
            val itemId = ep?.let { i.podcast!!.id } ?: i.book!!.id
            val playing = if (ep != null) player.current?.absEpisodeId == ep.id else player.current?.absItemId == itemId && player.current?.absEpisodeId == null
            val progress = ep?.progress ?: i.book?.progress
            TvContinueCard(
                modifier, ep?.let { i.podcast!!.cover } ?: i.book!!.cover,
                if (ep != null) Icons.Rounded.Podcasts else Icons.Rounded.AutoStories,
                if (ep != null) str(R.string.podcast) else str(R.string.audiobook),
                ep?.title ?: i.book!!.title,
                remaining(ep?.durationSec ?: i.book!!.durationSec, progress),
                progress, playing = playing, isPlaying = playing && player.isPlaying, starting = vm.starting == (ep?.id ?: itemId),
                onPlay = { if (playing) player.toggle() else vm.start(itemId, ep?.id) { s, speed -> player.playSession(s, speed) } },
            )
        }
    }
}

/**
 * "Sonando ahora" (propuesta de la tele aprobada el 24-12-2026): portada grande, título, progreso y
 * los controles, con el foco en play/pausa al entrar.
 */
@Composable
private fun NowHero(now: dev.jotnar.skald.ui.player.NowPlaying, onOpenPlayer: () -> Unit, focusOnEntry: () -> Boolean) {
    val player = LocalPlayer.current
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Arriba del todo: sin esto, ▲ (y ▶ desde el último botón) saltaban al menú lateral.
    val top = Modifier.focusProperties { up = androidx.compose.ui.focus.FocusRequester.Cancel }
    val end = top.focusProperties { right = androidx.compose.ui.focus.FocusRequester.Cancel }
    LaunchedEffect(Unit) { if (focusOnEntry()) dev.jotnar.skald.core.suspendRunCatching { playFocus.requestFocus() } }
    val position by player.rememberPosition(500)
    val global by player.rememberGlobalSec(1000)
    val progress = if (now.isSpoken && now.totalSec > 0) (global / now.totalSec).toFloat()
        else if (player.durationMs > 0) position.toFloat() / player.durationMs else 0f
    dev.jotnar.skald.ui.theme.CoverTheme(now.cover) {
        val c = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 24.dp).background(c.surfaceContainerLow, RoundedCornerShape(28.dp)).padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(now.cover, Modifier.size(168.dp), RoundedCornerShape(20.dp))
            Column(Modifier.weight(1f).padding(start = 24.dp)) {
                Text(str(R.string.now_playing) + now.album.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(), fontFamily = GoogleSans, fontSize = 13.sp, fontWeight = FontWeight(600), color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.title, fontFamily = dev.jotnar.skald.ui.theme.GoogleSansRounded, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight(700), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(now.artist, fontFamily = GoogleSans, fontSize = 16.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 12.dp).fillMaxWidth(0.8f).height(5.dp).background(c.outlineVariant, RoundedCornerShape(5.dp))) {
                    Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(5.dp).background(c.primary, RoundedCornerShape(5.dp)))
                }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    dev.jotnar.skald.ui.player.TvRound(
                        if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.isPlaying) str(R.string.pause) else str(R.string.play), player::toggle, 56.dp,
                        modifier = top.focusRequester(playFocus), main = true,
                    )
                    if (!now.isSpoken) dev.jotnar.skald.ui.player.TvRound(Icons.Rounded.SkipNext, str(R.string.next), player::next, 48.dp, modifier = top, enabled = player.hasNext)
                    dev.jotnar.skald.ui.player.TvChip(Icons.Rounded.OpenInFull, str(R.string.open_player), onOpenPlayer, end)
                }
            }
        }
    }
}

/** Portada pequeña de 112 dp con título y subtítulo (escuchados, añadidos, descargas). */
@Composable
private fun SmallTile(cover: String?, icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        Modifier.width(112.dp).graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Cover(cover, Modifier.size(112.dp).focusFrame(source, RoundedCornerShape(16.dp)), RoundedCornerShape(16.dp), icon)
        Text(title, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(subtitle, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NewEpisodeRow(e: InProgress, starting: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    val ep = e.episode ?: return
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val thisOne = player.current?.absEpisodeId == ep.id
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(e.podcast!!.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp), Icons.Rounded.Podcasts)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(ep.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (thisOne) c.primary else c.onSurface)
            Text(
                listOfNotNull(e.podcast.title, ep.publishedAt?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }, remaining(ep.durationSec, ep.progress)).joinToString(" · "),
                fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            onClick = { if (thisOne) player.toggle() else onPlay() }, shape = CircleShape, color = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = c.primary, border = BorderStroke(1.dp, c.outlineVariant), modifier = Modifier.size(44.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                when {
                    starting -> LoadingIndicator(Modifier.size(28.dp))
                    thisOne && player.isPlaying -> Icon(Icons.Rounded.Pause, contentDescription = str(R.string.pause))
                    else -> Icon(Icons.Rounded.PlayArrow, contentDescription = str(R.string.play))
                }
            }
        }
    }
}

@Composable
private fun DownloadedTile(g: dev.jotnar.skald.data.downloads.DownloadGroup, onAlbum: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val icon = when (g.kind) { "book" -> Icons.Rounded.AutoStories; "episode" -> Icons.Rounded.Podcasts; else -> Icons.Rounded.Album }
    SmallTile(g.cover, icon, g.title, g.subtitle) {
        val id = g.openId ?: return@SmallTile
        when (g.kind) { "album" -> onAlbum(id); "book" -> onBook(id); else -> onPodcast(id) }
    }
}

@Composable
private fun NothingConnected(onSettings: () -> Unit) = Column(
    Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    SkaldLogo(Modifier.size(96.dp))
    Text(str(R.string.nothing_connected_yet), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp))
    Text(str(R.string.connect_a_music_server_or_audiobookshelf), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    Button(onClick = onSettings, modifier = Modifier.padding(top = 20.dp)) { Text(str(R.string.open_settings)) }
}

@Composable
private fun NothingYet() = Column(
    Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    SkaldLogo(Modifier.size(80.dp))
    Text(str(R.string.play_something_and_it_will_show), style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
    Spacer(Modifier.height(8.dp))
}

/**
 * "Continue listening" en la tele (tablero TV · Home): tarjeta ancha con la portada, el tipo, el
 * título, lo que queda y la barra; OK reanuda (o pausa si ya suena). Con foco crece y lleva marco blanco.
 */
@Composable
private fun TvContinueCard(
    modifier: Modifier, cover: String?, icon: ImageVector, label: String, title: String, subtitle: String, progress: Progress?,
    playing: Boolean, isPlaying: Boolean, starting: Boolean, onPlay: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "tvCard")
    Surface(
        onClick = onPlay, interactionSource = source, shape = RoundedCornerShape(22.dp), color = c.primaryContainer.copy(alpha = 0.35f),
        border = if (focused) androidx.compose.foundation.BorderStroke(3.dp, c.onSurface) else null,
        modifier = modifier.width(300.dp).height(112.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Cover(cover, Modifier.size(84.dp), RoundedCornerShape(14.dp), icon)
                if (starting) LoadingIndicator(Modifier.size(32.dp))
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (playing) Box(Modifier.padding(end = 6.dp).size(15.dp), contentAlignment = Alignment.Center) { EqualizerBars(c.primary, isPlaying) }
                    else Icon(icon, null, tint = c.primary, modifier = Modifier.padding(end = 6.dp).size(15.dp))
                    Text(label, fontFamily = GoogleSans, fontSize = 12.sp, fontWeight = FontWeight(600), color = c.primary)
                }
                Text(title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (progress != null) Box(Modifier.padding(top = 9.dp).fillMaxWidth().height(4.dp).background(c.outlineVariant, RoundedCornerShape(4.dp))) {
                    Box(Modifier.fillMaxWidth(progress.fraction.toFloat().coerceIn(0f, 1f)).height(4.dp).background(c.primary, RoundedCornerShape(4.dp)))
                }
            }
        }
    }
}
