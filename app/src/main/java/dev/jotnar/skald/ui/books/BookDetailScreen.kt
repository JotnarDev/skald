@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.BookDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.rememberGlobalSec
import dev.jotnar.skald.ui.theme.SpokenTheme

/** Ficha del libro: portada, autor/narrador/serie, progreso, Play/Resume, sinopsis y capítulos. */
@Composable
fun BookDetailScreen(vm: BookDetailViewModel, onBack: () -> Unit, bottomBar: @Composable () -> Unit) = SpokenTheme(podcast = false) {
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
            is Loadable.Ready -> BookContent(vm, s.value, padding)
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun BookContent(vm: BookDetailViewModel, d: BookDetail, padding: PaddingValues) {
    val player = LocalPlayer.current
    val b = d.book
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val head = entrance(0, m.slowSpatialSpec())
    val rest = entrance(120, m.defaultSpatialSpec())
    val playingThis = player.current?.absItemId == b.id
    val livePos by player.rememberGlobalSec(1000)
    var expanded by rememberSaveable { mutableStateOf(false) }
    val started = (b.progress?.currentSec ?: 0.0) > 0 && b.progress?.finished != true
    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(b.cover, Modifier.size(240.dp).rise(head.value, px).shadow(24.dp, RoundedCornerShape(28.dp)), RoundedCornerShape(28.dp), Icons.Rounded.AutoStories)
                Spacer(Modifier.height(20.dp))
                Text(b.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.rise(rest.value, px))
                Text(b.author, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp).rise(rest.value, px))
                Text(
                    listOfNotNull(b.narrator?.let { "Read by $it" }, b.series, b.year).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp).rise(rest.value, px),
                )
                Column(Modifier.fillMaxWidth().padding(top = 20.dp).rise(rest.value, px)) {
                    ProgressLine(b.progress)
                    Text(
                        "${spokenDuration(b.durationSec)} · ${remaining(b.durationSec, b.progress)}" + (b.progress?.takeIf { !it.finished && it.fraction > 0 }?.let { " · ${(it.fraction * 100).toInt()}%" } ?: ""),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
                androidx.compose.foundation.layout.Row(Modifier.padding(vertical = 20.dp).rise(rest.value, px), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { if (playingThis) player.toggle() else vm.start(b.id, null) { s, speed -> player.playSession(s, speed) } },
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    if (vm.starting != null) LoadingIndicator(Modifier.size(32.dp), color = MaterialTheme.colorScheme.onPrimary)
                    else {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null); Spacer(Modifier.width(8.dp))
                        Text(when { playingThis && player.isPlaying -> "Playing"; playingThis -> "Continue"; started -> "Resume"; else -> "Play" })
                    }
                }
                dev.jotnar.skald.ui.components.DownloadButton(
                    dev.jotnar.skald.data.downloads.Downloads.bookGroup(b.id), "this audiobook", Modifier.padding(start = 12.dp),
                ) { vm.download(b.id, null, downloads) }
                }
                d.description?.takeIf { it.isNotBlank() }?.let { text ->
                    Text(
                        text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 5, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(m.defaultSpatialSpec()).clickable { expanded = !expanded },
                    )
                }
            }
        }
        if (d.chapters.isNotEmpty()) {
            item { Text("${d.chapters.size} chapters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, top = 24.dp, bottom = 4.dp)) }
            itemsIndexed(d.chapters, key = { i, _ -> i }) { i, c ->
                val pos = if (playingThis) livePos else b.progress?.currentSec ?: -1.0
                val current = pos >= c.startSec && pos < c.endSec
                val done = pos >= c.endSec
                ListItem(
                    modifier = Modifier.clickable {
                        if (playingThis) player.seekGlobal(c.startSec)
                        else vm.start(b.id, null) { s, speed -> player.playSession(s.copy(startSec = c.startSec), speed) }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Text("${i + 1}", style = MaterialTheme.typography.bodyMedium, color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
                    trailingContent = { Text(spokenDuration(c.endSec - c.startSec), style = MaterialTheme.typography.bodySmall) },
                ) {
                    Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = when { current -> MaterialTheme.colorScheme.primary; done -> MaterialTheme.colorScheme.onSurfaceVariant; else -> MaterialTheme.colorScheme.onSurface })
                }
            }
        }
    }
}

