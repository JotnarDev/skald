package dev.jotnar.skald.ui.books

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.components.focusFrame
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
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
import androidx.compose.foundation.layout.Box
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

/**
 * Pestaña Podcasts (lienzo aprobado): "Latest episodes" (los empezados y los nuevos, con su podcast,
 * fecha y progreso) y "Your podcasts" en cuadrícula.
 */
@Composable
fun PodcastsScreen(vm: PodcastsViewModel, connected: Boolean, onPodcast: (String) -> Unit, contentPadding: PaddingValues) = SpokenTheme(podcast = true) {
    if (!connected) { ErrorMessage(str(R.string.connect_audiobookshelf_in_settings_to_see_2), onRetry = null); return@SpokenTheme }
    val player = LocalPlayer.current
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    dev.jotnar.skald.ui.components.RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        when (val s = vm.podcasts) {
            Loadable.Loading -> CenteredLoading()
            is Loadable.Failed -> ErrorMessage(s.message, vm::refresh)
            is Loadable.Ready -> {
                val enter = List(2) { entrance(40L + it * 80L, m.defaultSpatialSpec()) }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (dev.jotnar.skald.ui.components.LocalLayout.current.tv) 118.dp else 104.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (vm.latest.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "latestTitle") { SectionTitle(str(R.string.latest_episodes), Modifier.padding(top = 12.dp).rise(enter[0].value, px)) }
                        items(vm.latest, key = { "l" + it.episode!!.id }, span = { GridItemSpan(maxLineSpan) }) { c ->
                            LatestEpisode(c, starting = vm.starting == c.episode!!.id, modifier = Modifier.animateItem().rise(enter[0].value, px), onOpen = { onPodcast(c.podcast!!.id) }) {
                                if (player.current?.absEpisodeId == c.episode.id) player.toggle()
                                else vm.start(c.podcast!!.id, c.episode.id) { session, speed -> player.playSession(session, speed) }
                            }
                        }
                    }
                    item(span = { GridItemSpan(maxLineSpan) }, key = "yoursTitle") {
                        SectionTitle(str(R.string.your_podcasts), Modifier.padding(top = if (vm.latest.isEmpty()) 12.dp else 4.dp).rise(enter[1].value, px))
                    }
                    items(s.value, key = { it.id }) { p -> PodcastTile(p, Modifier.animateItem().rise(enter[1].value, px)) { onPodcast(p.id) } }
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600), modifier = modifier)

/** Episodio reciente: portada del podcast, su nombre (punto si es nuevo), título, fecha y progreso. */
@Composable
private fun LatestEpisode(c: InProgress, starting: Boolean, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val e = c.episode!!
    val cs = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val thisOne = player.current?.absEpisodeId == e.id
    val p = e.progress
    Row(modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(c.podcast!!.cover, Modifier.size(64.dp), RoundedCornerShape(14.dp), Icons.Rounded.Podcasts)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (p == null) Box(Modifier.padding(end = 6.dp).size(8.dp).background(cs.primary, CircleShape))
                Text(c.podcast.title, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(e.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (thisOne) cs.primary else cs.onSurface)
            Text(listOfNotNull(e.publishedAt?.let(::relativeDate), remaining(e.durationSec, p)).joinToString(" · "),
                fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = cs.onSurfaceVariant, maxLines = 1)
            if (p != null && !p.finished && p.fraction > 0) SlimProgress(p.fraction.toFloat(), Modifier.padding(top = 6.dp).width(80.dp))
        }
        OutlinedPlay(thisOne && player.isPlaying, starting, p?.finished == true, onClick = onPlay)
    }
}

@Composable
private fun PodcastTile(p: Podcast, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = onClick)) {
        Cover(p.cover, Modifier.fillMaxWidth().aspectRatio(1f).focusFrame(source, RoundedCornerShape(20.dp)), RoundedCornerShape(20.dp), Icons.Rounded.Podcasts)
        Text(p.title, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight(550), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}
