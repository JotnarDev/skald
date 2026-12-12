package dev.jotnar.skald.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.ui.books.spokenDuration
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.theme.SpokenTheme

/** Capítulos del libro que suena: el actual con barras animadas; tocar uno salta a su inicio. */
@Composable
fun ChaptersScreen(chapters: List<Chapter>, onClose: () -> Unit) {
    val player = LocalPlayer.current
    val now = player.current ?: run { onClose(); return }
    SpokenTheme(podcast = now.isPodcast) {
        val pos by player.rememberGlobalSec(500)
        val current = chapters.indexOfLast { it.startSec <= pos + 0.5 }
        val list = rememberLazyListState()
        LaunchedEffect(Unit) { if (current > 2) list.scrollToItem(current - 2) }
        Scaffold(topBar = {
            TopAppBar(
                title = { Text("Chapters") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close") } },
            )
        }) { padding ->
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(padding)) {
                itemsIndexed(chapters) { i, c ->
                    val active = i == current
                    ListItem(
                        modifier = Modifier.clickable { player.seekGlobal(c.startSec); onClose() },
                        colors = ListItemDefaults.colors(containerColor = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent),
                        leadingContent = { if (active) EqualizerBars(MaterialTheme.colorScheme.primary, player.isPlaying) else Text("${i + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        supportingContent = { Text("Starts at ${dev.jotnar.skald.ui.music.formatDuration((c.startSec * 1000).toLong())}") },
                        trailingContent = { Text(spokenDuration(c.endSec - c.startSec)) },
                    ) { Text(c.title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
                }
            }
        }
    }
}
