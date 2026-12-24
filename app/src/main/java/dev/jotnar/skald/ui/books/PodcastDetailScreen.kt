@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.Episode
import dev.jotnar.skald.data.books.PodcastDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme
import java.text.DateFormat
import java.util.Date

/**
 * Ficha del podcast (lienzo "Podcast detail", aprobado): portada y datos, descripción plegable,
 * "Play latest" y el filtro "Unplayed", y los episodios separados por líneas.
 */
@Composable
fun PodcastDetailScreen(vm: PodcastDetailViewModel, onBack: () -> Unit, bottomBar: @Composable () -> Unit) = SpokenTheme(podcast = true) {
    val c = MaterialTheme.colorScheme
    var oldestFirst by rememberSaveable { mutableStateOf(false) }
    var autoSheet by rememberSaveable { mutableStateOf(false) }
    val offline = vm.offline
    val rules by (offline?.rules?.state ?: kotlinx.coroutines.flow.MutableStateFlow(dev.jotnar.skald.data.downloads.OfflineState())).collectAsStateWithLifecycle()
    Scaffold(containerColor = c.surface, contentColor = c.onSurface, bottomBar = bottomBar) { padding ->
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.statusBarsPadding().height(64.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) }
                Spacer(Modifier.weight(1f))
                val ready = vm.state as? Loadable.Ready
                if (ready != null && offline != null) {
                    val on = ready.value.podcast.id in rules.podcasts
                    IconButton(onClick = { autoSheet = true }) {
                        Icon(if (on) Icons.Rounded.DownloadForOffline else Icons.Outlined.DownloadForOffline,
                            contentDescription = if (on) str(R.string.auto_download_is_on) else str(R.string.auto_download), tint = if (on) c.primary else c.onSurface)
                    }
                }
                if (vm.state is Loadable.Ready) Box {
                    var open by remember { mutableStateOf(false) }
                    IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more)) }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        DropdownMenuItem(
                            text = { Text(if (oldestFirst) str(R.string.newest_first) else str(R.string.oldest_first)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null) },
                            onClick = { open = false; oldestFirst = !oldestFirst },
                        )
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> PodcastContent(vm, s.value, padding, oldestFirst)
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
    val ready = vm.state as? Loadable.Ready
    if (autoSheet && ready != null && offline != null) {
        val d = ready.value
        val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
        val groups by (downloads?.groups ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList())).collectAsStateWithLifecycle()
        val mine = groups.filter { it.kind == "episode" && it.openId == d.podcast.id }
        val wifiOnly by vm.settings.downloadWifiOnly.collectAsStateWithLifecycle(initialValue = true)
        dev.jotnar.skald.ui.offline.AutoDownloadSheet(
            title = d.podcast.title, rule = rules.podcasts[d.podcast.id], lastCheck = rules.lastCheck,
            onDevice = mine.size, onDeviceBytes = android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, mine.sumOf { it.bytes }),
            wifiOnly = wifiOnly, onChange = { offline.setPodcastRule(d.podcast.id, it) }, onDismiss = { autoSheet = false },
        )
    }
}

@Composable
private fun PodcastContent(vm: PodcastDetailViewModel, d: PodcastDetail, padding: PaddingValues, oldestFirst: Boolean) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val player = LocalPlayer.current
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val parts = List(3) { entrance(40L + it * 70L, m.defaultSpatialSpec()) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var unplayed by rememberSaveable { mutableStateOf(false) }
    val episodes = remember(d.episodes, unplayed, oldestFirst) {
        d.episodes.filter { !unplayed || it.progress?.finished != true }.let { if (oldestFirst) it.reversed() else it }
    }
    val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
    LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "head") {
            Row(Modifier.padding(horizontal = 20.dp).rise(parts[0].value, px), verticalAlignment = Alignment.CenterVertically) {
                Cover(d.podcast.cover, Modifier.size(128.dp), RoundedCornerShape(24.dp), Icons.Rounded.Podcasts)
                Column(Modifier.padding(start = 18.dp)) {
                    Text(d.podcast.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight(600)), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(d.podcast.author, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    Text(plural(R.plurals.episodes, d.episodes.size), fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        d.description?.takeIf { it.isNotBlank() }?.let { text ->
            item(key = "about") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).rise(parts[1].value, px)) {
                    Text(text, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 21.sp, color = c.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.animateContentSize(m.defaultSpatialSpec()))
                    Text(if (expanded) str(R.string.less) else str(R.string.more), fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(550), color = c.primary,
                        modifier = Modifier.padding(top = 2.dp).clickable { expanded = !expanded })
                }
            }
        }
        item(key = "actions") {
            val latest = d.episodes.firstOrNull()
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp).rise(parts[1].value, px), verticalAlignment = Alignment.CenterVertically) {
                val source = remember { MutableInteractionSource() }
                val scale by pressScale(source)
                val latestPlaying = latest != null && player.current?.absEpisodeId == latest.id
                Surface(
                    onClick = {
                        latest ?: return@Surface
                        if (latestPlaying) player.toggle() else vm.start(d.podcast.id, latest.id) { s, speed -> player.playSession(s, speed) }
                    },
                    enabled = latest != null, interactionSource = source, shape = RoundedCornerShape(26.dp), color = c.primary, contentColor = c.onPrimary,
                    modifier = Modifier.weight(1f).height(52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (latest != null && vm.starting == latest.id) LoadingIndicator(Modifier.size(30.dp), color = c.onPrimary)
                        else {
                            Icon(if (latestPlaying && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(24.dp))
                            Text(if (latestPlaying && player.isPlaying) str(R.string.pause) else str(R.string.play_latest), fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                val bg by animateColorAsState(if (unplayed) c.primaryContainer else c.surfaceContainerHighest, m.defaultEffectsSpec(), label = "unplayed")
                Surface(
                    onClick = { unplayed = !unplayed }, shape = RoundedCornerShape(16.dp), color = bg,
                    contentColor = if (unplayed) c.onPrimaryContainer else c.onSurface, modifier = Modifier.padding(start = 8.dp).height(52.dp),
                ) {
                    Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FilterList, null, Modifier.size(20.dp))
                        Text(str(R.string.unplayed), fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(550), modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
        if (episodes.isEmpty()) item(key = "none") {
            Text(str(R.string.no_unplayed_episodes), fontFamily = GoogleSans, fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(20.dp))
        }
        items(episodes, key = { it.id }) { e ->
            val ref = dev.jotnar.skald.data.history.SpokenRef(d.podcast.id, e.id, e.title, d.podcast.title, d.podcast.cover)
            EpisodeRow(e, starting = vm.starting == e.id, modifier = Modifier.animateItem().rise(parts[2].value, px), onDownload = { vm.download(d.podcast.id, e.id, downloads) }, upNext = ref) { session ->
                vm.start(d.podcast.id, e.id, session)
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    e: Episode, starting: Boolean, modifier: Modifier, onDownload: () -> Unit,
    upNext: dev.jotnar.skald.data.history.SpokenRef,
    start: ((dev.jotnar.skald.data.books.PlaybackSession, Float) -> Unit) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val thisOne = player.current?.absEpisodeId == e.id
    val p = e.progress
    val finished = p?.finished == true
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.surfaceContainerHigh))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(listOfNotNull(e.publishedAt?.let(::relativeDate), remaining(e.durationSec, p)).joinToString(" · "),
                    fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
                Text(e.title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight(600), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = when { thisOne -> c.primary; finished -> c.outline; else -> c.onSurface }, modifier = Modifier.padding(top = 2.dp))
                e.description?.takeIf { it.isNotBlank() }?.let {
                    Text(it, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 19.sp, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
                if (p != null && !finished && p.fraction > 0) SlimProgress(p.fraction.toFloat(), Modifier.padding(top = 8.dp).width(96.dp))
            }
            dev.jotnar.skald.ui.components.DownloadButton(dev.jotnar.skald.data.downloads.Downloads.episodeGroup(e.podcastId, e.id), str(R.string.this_episode), onDownload = onDownload)
            OutlinedPlay(thisOne && player.isPlaying, starting, finished, size = 48.dp) {
                if (thisOne) player.toggle() else start { s, speed -> player.playSession(s, speed) }
            }
            if (!thisOne) dev.jotnar.skald.ui.player.UpNextMenu(upNext)
        }
    }
}
