@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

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

/** Ficha del podcast: cabecera y episodios del más nuevo al más viejo, cada uno con su progreso. */
@Composable
fun PodcastDetailScreen(vm: PodcastDetailViewModel, onBack: () -> Unit, bottomBar: @Composable () -> Unit) = SpokenTheme(podcast = true) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        when (val s = vm.state) {
            Loadable.Loading -> CenteredLoading(Modifier.padding(padding))
            is Loadable.Failed -> ErrorMessage(s.message, vm::load, Modifier.padding(padding))
            is Loadable.Ready -> PodcastContent(vm, s.value, padding)
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun PodcastContent(vm: PodcastDetailViewModel, d: PodcastDetail, padding: PaddingValues) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(d.podcast.cover, Modifier.size(128.dp), RoundedCornerShape(24.dp), Icons.Rounded.Podcasts)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(d.podcast.title, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(d.podcast.author, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    Text("${d.episodes.size} episodes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            d.description?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(24.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()).clickable { expanded = !expanded },
                )
            }
        }
        items(d.episodes, key = { it.id }) { e ->
            val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
            EpisodeRow(e, starting = vm.starting == e.id, onDownload = { vm.download(d.podcast.id, e.id, downloads) }) { session ->
                vm.start(d.podcast.id, e.id, session)
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun EpisodeRow(e: Episode, starting: Boolean, onDownload: () -> Unit, start: ((dev.jotnar.skald.data.books.PlaybackSession, Float) -> Unit) -> Unit) {
    val player = LocalPlayer.current
    val thisOne = player.current?.absEpisodeId == e.id
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            e.publishedAt?.let { Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (thisOne) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            e.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (e.progress?.finished == true) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                Text(remaining(e.durationSec, e.progress), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (e.progress?.finished != true) Box(Modifier.padding(top = 6.dp, end = 32.dp)) { ProgressLine(e.progress) }
        }
        dev.jotnar.skald.ui.components.DownloadButton(dev.jotnar.skald.data.downloads.Downloads.episodeGroup(e.podcastId, e.id), "this episode", onDownload = onDownload)
        FilledTonalIconButton(onClick = {
            if (thisOne) player.toggle() else start { s, speed -> player.playSession(s, speed) }
        }) {
            when {
                starting -> LoadingIndicator(Modifier.size(28.dp))
                thisOne && player.isPlaying -> Icon(Icons.Rounded.Pause, contentDescription = "Pause")
                else -> Icon(Icons.Rounded.PlayArrow, contentDescription = "Play")
            }
        }
    }
}
