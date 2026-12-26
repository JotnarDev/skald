@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.downloads

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.offline.syncedText
import dev.jotnar.skald.ui.offline.Tag
import dev.jotnar.skald.ui.offline.StorageCard
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.LaunchedEffect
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
    rules: dev.jotnar.skald.data.downloads.OfflineRules,
    onBack: () -> Unit,
    onOpen: (DownloadGroup) -> Unit,
    bottomBar: @Composable () -> Unit,
    /** Null donde no se ofrece (TV, o sin servidores). */
    library: dev.jotnar.skald.data.downloads.LibraryDownload? = null,
    wifiOnly: Boolean = false,
) {
    val groups by downloads.groups.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val player = LocalPlayer.current
    var confirmAll by remember { mutableStateOf(false) }
    val state by rules.state.collectAsStateWithLifecycle()
    var storage by remember { mutableStateOf<dev.jotnar.skald.data.downloads.Storage?>(null) }
    LaunchedEffect(groups) { storage = downloads.storage() }
    // Un archivo puede estar en un álbum y en una playlist: el total sale de la caché, no de sumar grupos.
    val total = storage?.downloads ?: groups.sumOf { it.bytes }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) } },
                actions = { if (groups.isNotEmpty()) IconButton(onClick = { confirmAll = true }) { Icon(Icons.Rounded.DeleteSweep, contentDescription = str(R.string.remove_all_downloads)) } },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "title") {
                    Text(str(R.string.downloads), style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight(600)),
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
                }
                item(key = "storage") { StorageCard(storage, header = false) }
                if (library != null) item(key = "library") {
                    val pending by downloads.pending.collectAsStateWithLifecycle()
                    LibraryDownloadRow(library, pending, wifiOnly)
                }
                if (groups.isEmpty()) item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.DownloadForOffline, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(str(R.string.nothing_downloaded_yet), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 16.dp))
                        Text(str(R.string.use_the_download_button_on_an),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                // Lo que se mantiene solo: playlists guardadas y podcasts con descarga automática.
                val keptLists = groups.filter { it.kind == "playlist" && it.openId in state.playlists }
                val keptPods = state.podcasts.mapNotNull { (id, rule) ->
                    val eps = groups.filter { it.kind == "episode" && it.openId == id }
                    eps.firstOrNull()?.let { Triple(id, rule, eps) }
                }
                if (keptLists.isNotEmpty() || keptPods.isNotEmpty()) {
                    item(key = "hkept") { Header(str(R.string.kept_offline)) }
                    items(keptLists, key = { it.group }) { g ->
                        val synced = state.playlists[g.openId] ?: 0L
                        val sub = if (g.complete) str(R.string.playlist_songs_2, g.total, syncedText(synced)) else str(R.string.playlist_syncing_of, g.done, g.total)
                        KeptRow(g.cover, Icons.AutoMirrored.Rounded.QueueMusic, g.title, sub, if (g.complete) str(R.string.synced) else null, MaterialTheme.colorScheme.primary,
                            Modifier.animateItem(), onOpen = { onOpen(g) }) { player.play(g.tracks) }
                    }
                    items(keptPods, key = { "pod:" + it.first }) { (id, rule, eps) ->
                        SpokenTheme(podcast = true) {
                            val first = eps.first()
                            KeptRow(first.cover, Icons.Rounded.Podcasts, first.subtitle,
                                str(R.string.podcast_latest, rule.keep, Formatter.formatShortFileSize(context, eps.sumOf { it.bytes })), str(R.string.auto), MaterialTheme.colorScheme.primary,
                                Modifier.animateItem(), onOpen = { onOpen(first.copy(kind = "podcast", openId = id)) }) { onOpen(first.copy(kind = "podcast", openId = id)) }
                        }
                    }
                }
                listOf("album" to str(R.string.music), "book" to str(R.string.audiobooks), "episode" to str(R.string.podcast_episodes)).forEach { (kind, label) ->
                    val list = groups.filter { it.kind == kind }
                    if (list.isNotEmpty()) {
                        item(key = "h$kind") { Header(label) }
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
        title = { Text(str(R.string.remove_all_downloads_2)) },
        text = { Text(str(R.string.this_frees_your_libraries_and_progress, Formatter.formatShortFileSize(context, total))) },
        confirmButton = { TextButton(onClick = { confirmAll = false; downloads.removeAll() }) { Text(str(R.string.remove_all)) } },
        dismissButton = { TextButton(onClick = { confirmAll = false }) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun GroupRow(g: DownloadGroup, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    val context = LocalContext.current
    val icon = when (g.kind) { "book" -> Icons.Rounded.AutoStories; "episode" -> Icons.Rounded.Podcasts; else -> Icons.Rounded.Album }
    ListItem(
        modifier = modifier.clickable(onClick = onPlay),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Cover(g.cover, Modifier.size(56.dp).clickable(onClickLabel = str(R.string.open_item), onClick = onOpen), RoundedCornerShape(12.dp), icon) },
        supportingContent = {
            Column {
                Text(g.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val size = Formatter.formatShortFileSize(context, g.bytes)
                val files = if (g.total == 1) "" else str(R.string.files, g.total)
                Text(
                    when {
                        g.complete -> str(R.string.downloaded_2, size, files)
                        g.failed > 0 && g.done + g.failed == g.total -> str(R.string.of_failed, g.failed, g.total)
                        else -> str(R.string.downloading, (g.progress * 100).toInt(), size)
                    },
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                )
                if (!g.complete && g.failed == 0) LinearWavyProgressIndicator(progress = { g.progress }, modifier = Modifier.padding(top = 6.dp).width(160.dp))
            }
        },
        trailingContent = { DownloadButton(g.group, "this ${if (g.kind == "episode") "episode" else g.kind}") {} },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(g.title, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (g.auto) Tag(str(R.string.auto), MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Header(text: String) = Text(
    text, fontFamily = GoogleSans, fontWeight = FontWeight(600), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp),
)

/** Fila de "Kept offline": portada, título con etiqueta y estado. */
@Composable
private fun KeptRow(cover: String?, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, tag: String?, tagColor: Color, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit) {
    ListItem(
        modifier = modifier.clickable(onClick = onPlay),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Cover(cover, Modifier.size(56.dp).clickable(onClickLabel = str(R.string.open_item), onClick = onOpen), RoundedCornerShape(14.dp), icon) },
        supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            tag?.let { Tag(it, tagColor) }
        }
    }
}
