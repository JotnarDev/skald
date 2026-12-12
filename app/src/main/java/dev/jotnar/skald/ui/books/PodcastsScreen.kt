package dev.jotnar.skald.ui.books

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.InProgress
import dev.jotnar.skald.data.books.Podcast
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme

/** Pestaña Podcasts: episodios a medias arriba y todos los podcasts debajo. */
@Composable
fun PodcastsScreen(vm: PodcastsViewModel, connected: Boolean, onPodcast: (String) -> Unit, contentPadding: PaddingValues) = SpokenTheme(podcast = true) {
    if (!connected) { ErrorMessage("Connect Audiobookshelf in Settings to see your podcasts.", onRetry = null); return@SpokenTheme }
    val player = LocalPlayer.current
    PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        when (val s = vm.podcasts) {
            Loadable.Loading -> CenteredLoading()
            is Loadable.Failed -> ErrorMessage(s.message, vm::refresh)
            is Loadable.Ready -> LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (vm.continueItems.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("Continue listening", style = MaterialTheme.typography.titleLarge)
                    }
                    items(vm.continueItems, key = { "c" + it.episode!!.id }, span = { GridItemSpan(maxLineSpan) }) { c ->
                        ContinueEpisode(c, starting = vm.starting == c.episode!!.id, onOpen = { onPodcast(c.podcast!!.id) }) {
                            vm.start(c.podcast!!.id, c.episode.id) { session, speed -> player.playSession(session, speed) }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(if (s.value.size == 1) "1 podcast" else "${s.value.size} podcasts", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
                items(s.value, key = { it.id }) { p -> PodcastTile(p, Modifier.animateItem()) { onPodcast(p.id) } }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun ContinueEpisode(c: InProgress, starting: Boolean, onOpen: () -> Unit, onResume: () -> Unit) {
    val e = c.episode!!
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(c.podcast!!.cover, Modifier.size(64.dp), RoundedCornerShape(14.dp), Icons.Rounded.Podcasts)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${c.podcast.title} · ${remaining(e.durationSec, e.progress)}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ProgressLine(e.progress, Modifier.padding(top = 6.dp))
            }
            FilledIconButton(onClick = onResume) {
                if (starting) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume")
            }
        }
    }
}

@Composable
private fun PodcastTile(p: Podcast, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.width(110.dp).clickable(onClick = onClick)) {
        Cover(p.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(18.dp), Icons.Rounded.Podcasts)
        Spacer(Modifier.height(6.dp))
        Text(p.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (p.episodeCount == 1) "1 episode" else "${p.episodeCount} episodes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
