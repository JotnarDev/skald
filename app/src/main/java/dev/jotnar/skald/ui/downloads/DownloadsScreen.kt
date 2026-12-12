@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.downloads

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.data.books.BookRepository
import dev.jotnar.skald.data.downloads.DownloadGroup
import dev.jotnar.skald.data.downloads.Downloads
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.StartsPlayback
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.DownloadButton
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme

class DownloadsViewModel(books: BookRepository, settings: SettingsStore) : StartsPlayback(books, settings)

/** Todo lo descargado, por tipo: tocar reproduce (también sin conexión); ✓ ofrece borrar. */
@Composable
fun DownloadsScreen(
    vm: DownloadsViewModel,
    downloads: Downloads,
    onBack: () -> Unit,
    onOpen: (DownloadGroup) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val groups by downloads.groups.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = LocalPlayer.current
    var confirmAll by remember { mutableStateOf(false) }
    val total = groups.sumOf { it.bytes }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Downloads")
                        if (groups.isNotEmpty()) Text("${Formatter.formatShortFileSize(context, total)} on this phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                actions = { if (groups.isNotEmpty()) IconButton(onClick = { confirmAll = true }) { Icon(Icons.Rounded.DeleteSweep, contentDescription = "Remove all downloads") } },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (groups.isEmpty()) Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Rounded.DownloadForOffline, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Nothing downloaded yet", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                Text("Use the download button on an album, audiobook or episode to listen without a connection.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            } else LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                listOf("album" to "Music", "book" to "Audiobooks", "episode" to "Podcast episodes").forEach { (kind, label) ->
                    val list = groups.filter { it.kind == kind }
                    if (list.isNotEmpty()) {
                        item(key = "h$kind") { Text(label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp)) }
                        items(list, key = { it.group }) { g ->
                            val row = @Composable {
                                GroupRow(g, Modifier.animateItem(), onOpen = { onOpen(g) }) {
                                    when {
                                        g.kind == "album" -> player.play(g.tracks)
                                        else -> g.session?.let { s -> vm.start(s.itemId, s.episodeId) { session, speed -> player.playSession(session, speed) } }
                                    }
                                }
                            }
                            if (kind == "album") row() else SpokenTheme(podcast = kind == "episode") { row() }
                        }
                    }
                }
            }
            vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
        }
    }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false },
        title = { Text("Remove all downloads?") },
        text = { Text("This frees ${Formatter.formatShortFileSize(context, total)}. Your libraries and progress stay as they are.") },
        confirmButton = { TextButton(onClick = { confirmAll = false; downloads.removeAll() }) { Text("Remove all") } },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
    )
}

@Composable
private fun GroupRow(g: DownloadGroup, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val context = LocalContext.current
    val icon = when (g.kind) { "book" -> Icons.Rounded.AutoStories; "episode" -> Icons.Rounded.Podcasts; else -> Icons.Rounded.Album }
    ListItem(
        modifier = modifier.clickable(onClick = onPlay),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Cover(g.cover, Modifier.size(56.dp).clickable(onClick = onOpen), RoundedCornerShape(12.dp), icon) },
        supportingContent = {
            Column {
                Text(g.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val size = Formatter.formatShortFileSize(context, g.bytes)
                val files = if (g.total == 1) "" else " · ${g.total} files"
                Text(
                    when {
                        g.complete -> "Downloaded · $size$files"
                        g.failed > 0 && g.done + g.failed == g.total -> "${g.failed} of ${g.total} failed"
                        else -> "Downloading ${(g.progress * 100).toInt()}% · $size"
                    },
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                )
                if (!g.complete && g.failed == 0) LinearWavyProgressIndicator(progress = { g.progress }, modifier = Modifier.padding(top = 6.dp).width(160.dp))
            }
        },
        trailingContent = { DownloadButton(g.group, "this ${if (g.kind == "episode") "episode" else g.kind}") {} },
    ) { Text(g.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
}
