@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.home

import androidx.compose.foundation.clickable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    onSettings: () -> Unit,
    onDownloads: () -> Unit,
    contentPadding: PaddingValues,
) {
    LaunchedEffect(sources) { vm.show(sources) }
    if (!sources.any) { NothingConnected(onSettings); return }
    val player = LocalPlayer.current
    val downloadsRepo = dev.jotnar.skald.ui.components.LocalDownloads.current
    val allDownloads by (downloadsRepo?.groups ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())).collectAsStateWithLifecycle()
    val downloaded = allDownloads.filter { it.complete }
    PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        val empty = vm.continueItems.isEmpty() && vm.recentlyPlayed.isEmpty() && vm.recentlyAdded.isEmpty() && vm.newEpisodes.isEmpty() && downloaded.isEmpty()
        when {
            vm.loading && empty -> CenteredLoading()
            empty -> NothingYet()
            else -> LazyColumn(
                contentPadding = PaddingValues(top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                var section = 0
                if (vm.continueItems.isNotEmpty()) {
                    val n = section++
                    item(key = "continue") {
                        Section(n, "Continue listening") {
                            val row = rememberLazyListState()
                            // Píldoras solo si hay más de un tipo; si el filtrado desaparece, se vuelve a "All".
                            val kinds = ContinueKind.entries.filter { k -> vm.continueItems.any { it.kind == k } }
                            val filter = vm.continueFilter?.takeIf { it in kinds && kinds.size > 1 }
                            val shown = if (filter == null) vm.continueItems else vm.continueItems.filter { it.kind == filter }
                            if (kinds.size > 1) ContinueFilters(kinds, filter) { vm.continueFilter = it }
                            // Lo más reciente va primero: si cambia el orden o el filtro, se vuelve al principio.
                            LaunchedEffect(shown.firstOrNull()?.key(), filter) { row.animateScrollToItem(0) }
                            LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(shown, key = { it.key() }) { c ->
                                    ContinueCard(c, vm, Modifier.animateItem(), onAlbum, onBook, onPodcast)
                                }
                            }
                        }
                    }
                }
                if (vm.recentlyPlayed.isNotEmpty()) {
                    val n = section++
                    item(key = "played") { AlbumShelf(n, "Recently played", vm.recentlyPlayed, onAlbum, onMusicTab) }
                }
                if (vm.newEpisodes.isNotEmpty()) {
                    val n = section++
                    item(key = "episodes") {
                        Section(n, "New episodes", onMore = onPodcastsTab) {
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
                        Section(n, "Downloaded", onMore = onDownloads) {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(downloaded, key = { it.group }) { g -> DownloadedTile(g, onAlbum, onBook, onPodcast) }
                            }
                        }
                    }
                }
                if (vm.recentlyAdded.isNotEmpty()) {
                    val n = section++
                    item(key = "added") { AlbumShelf(n, "Recently added", vm.recentlyAdded, onAlbum, onMusicTab) }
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

/** Sección con título que entra subiendo, un poco después que la anterior. */
@Composable
private fun Section(index: Int, title: String, onMore: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = entrance(60L * index, MaterialTheme.motionScheme.slowSpatialSpec())
    val px = with(LocalDensity.current) { 32.dp.toPx() }
    Column(Modifier.padding(bottom = 20.dp).rise(p.value, px)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (onMore != null) TextButton(onClick = onMore) { Text("See all"); Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.padding(start = 4.dp).size(18.dp)) }
        }
        content()
    }
}

/** Píldoras "All · Music · Books · Podcasts" (solo los tipos que hay en la fila). */
@Composable
private fun ContinueFilters(kinds: List<ContinueKind>, selected: ContinueKind?, onSelect: (ContinueKind?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 10.dp),
    ) {
        item(key = "all") {
            androidx.compose.material3.FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("All") })
        }
        items(kinds, key = { it.name }) { k ->
            androidx.compose.material3.FilterChip(
                selected = selected == k,
                onClick = { onSelect(if (selected == k) null else k) },
                label = { Text(k.label) },
                leadingIcon = {
                    Icon(
                        when (k) {
                            ContinueKind.Music -> Icons.Rounded.Album
                            ContinueKind.Audiobooks -> Icons.Rounded.AutoStories
                            ContinueKind.Podcasts -> Icons.Rounded.Podcasts
                        },
                        contentDescription = null, modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun AlbumShelf(index: Int, title: String, albums: List<Album>, onAlbum: (String) -> Unit, onMore: () -> Unit) = Section(index, title, onMore) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums, key = { it.id }) { a -> AlbumTile(a, width = 140.dp) { onAlbum(a.id) } }
    }
}

@Composable
private fun ContinueCard(c: ContinueItem, vm: HomeViewModel, modifier: Modifier, onAlbum: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val player = LocalPlayer.current
    when (c) {
        is ContinueItem.Music -> {
            val t = c.last.current ?: return
            val playing = player.current?.id == t.id
            val frac = if (t.durationMs > 0) c.last.positionMs.toDouble() / t.durationMs else 0.0
            CardBody(
                modifier, t.cover, Icons.Rounded.Album, "Music", t.title, t.artist,
                Progress(c.last.positionMs / 1000.0, frac, false, c.last.at).takeIf { frac > 0.01 },
                playing = playing, isPlaying = playing && player.isPlaying, starting = false,
                onOpen = { t.albumId?.let(onAlbum) },
                onPlay = { if (playing) player.toggle() else player.play(c.last.tracks, c.last.index, startMs = c.last.positionMs) },
            )
        }
        is ContinueItem.Spoken -> SpokenTheme(podcast = c.item.episode != null) {
            val i = c.item
            val ep = i.episode
            val itemId = ep?.let { i.podcast!!.id } ?: i.book!!.id
            val playing = if (ep != null) player.current?.absEpisodeId == ep.id else player.current?.absItemId == itemId && player.current?.absEpisodeId == null
            val progress = ep?.progress ?: i.book?.progress
            CardBody(
                modifier, ep?.let { i.podcast!!.cover } ?: i.book!!.cover,
                if (ep != null) Icons.Rounded.Podcasts else Icons.Rounded.AutoStories,
                if (ep != null) "Podcast" else "Audiobook",
                ep?.title ?: i.book!!.title,
                remaining(ep?.durationSec ?: i.book!!.durationSec, progress),
                progress, playing = playing, isPlaying = playing && player.isPlaying, starting = vm.starting == (ep?.id ?: itemId),
                onOpen = { if (ep != null) onPodcast(itemId) else onBook(itemId) },
                onPlay = { if (playing) player.toggle() else vm.start(itemId, ep?.id) { s, speed -> player.playSession(s, speed) } },
            )
        }
    }
}

@Composable
private fun CardBody(
    modifier: Modifier, cover: String?, icon: ImageVector, label: String, title: String, subtitle: String, progress: Progress?,
    playing: Boolean, isPlaying: Boolean, starting: Boolean, onOpen: () -> Unit, onPlay: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Surface(onClick = onOpen, color = c.surfaceContainer, shape = RoundedCornerShape(24.dp), modifier = modifier.width(168.dp)) {
        Column(Modifier.padding(10.dp)) {
            Box {
                Cover(cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(18.dp), icon)
                FilledIconButton(onClick = onPlay, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(44.dp)) {
                    when {
                        starting -> LoadingIndicator(Modifier.size(28.dp), color = c.onPrimary)
                        isPlaying -> Icon(Icons.Rounded.Pause, contentDescription = "Pause")
                        else -> Icon(Icons.Rounded.PlayArrow, contentDescription = if (progress != null) "Resume" else "Play")
                    }
                }
            }
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (playing) Box(Modifier.padding(end = 6.dp)) { EqualizerBars(c.primary, isPlaying) }
                else Icon(icon, null, tint = c.primary, modifier = Modifier.padding(end = 4.dp).size(14.dp))
                Text(label, style = MaterialTheme.typography.labelMedium, color = c.primary)
            }
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressLine(progress, Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun NewEpisodeRow(e: InProgress, starting: Boolean, onOpen: () -> Unit, onPlay: () -> Unit) {
    val ep = e.episode ?: return
    val player = LocalPlayer.current
    val thisOne = player.current?.absEpisodeId == ep.id
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(e.podcast!!.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp), Icons.Rounded.Podcasts)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(ep.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (thisOne) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            Text(
                listOfNotNull(e.podcast.title, ep.publishedAt?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }, remaining(ep.durationSec, ep.progress)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        FilledTonalIconButton(onClick = { if (thisOne) player.toggle() else onPlay() }) {
            when {
                starting -> LoadingIndicator(Modifier.size(28.dp))
                thisOne && player.isPlaying -> Icon(Icons.Rounded.Pause, contentDescription = "Pause")
                else -> Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
            }
        }
    }
}

@Composable
private fun DownloadedTile(g: dev.jotnar.skald.data.downloads.DownloadGroup, onAlbum: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val icon = when (g.kind) { "book" -> Icons.Rounded.AutoStories; "episode" -> Icons.Rounded.Podcasts; else -> Icons.Rounded.Album }
    Column(Modifier.width(132.dp).clickable {
        val id = g.openId ?: return@clickable
        when (g.kind) { "album" -> onAlbum(id); "book" -> onBook(id); else -> onPodcast(id) }
    }) {
        Cover(g.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp), icon)
        Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(g.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NothingConnected(onSettings: () -> Unit) = Column(
    Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    SkaldLogo(Modifier.size(96.dp))
    Text("Nothing connected yet", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 20.dp))
    Text("Connect a music server or Audiobookshelf, or turn on music from this phone.", style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
    Button(onClick = onSettings, modifier = Modifier.padding(top = 20.dp)) { Text("Open settings") }
}

@Composable
private fun NothingYet() = Column(
    Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
) {
    SkaldLogo(Modifier.size(80.dp))
    Text("Play something and it will show up here.", style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp))
    Spacer(Modifier.height(8.dp))
}
