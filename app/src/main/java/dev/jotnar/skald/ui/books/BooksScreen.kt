package dev.jotnar.skald.ui.books

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.Book
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme

/** Pestaña Books: "Continue listening" arriba (reanudar con un toque) y todos los libros debajo. */
@Composable
fun BooksScreen(vm: BooksViewModel, connected: Boolean, onBook: (String) -> Unit, contentPadding: PaddingValues) = SpokenTheme(podcast = false) {
    if (!connected) { ErrorMessage("Connect Audiobookshelf in Settings to see your audiobooks.", onRetry = null); return@SpokenTheme }
    val player = LocalPlayer.current
    PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        when (val s = vm.books) {
            Loadable.Loading -> CenteredLoading()
            is Loadable.Failed -> ErrorMessage(s.message, vm::refresh)
            is Loadable.Ready -> LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (vm.continueItems.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column {
                            Text("Continue listening", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(vm.continueItems, key = { "c" + it.id }) { b ->
                                    ContinueCard(b, starting = vm.starting == b.id, onOpen = { onBook(b.id) }) {
                                        vm.start(b.id, null) { session, speed -> player.playSession(session, speed) }
                                    }
                                }
                            }
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(if (s.value.size == 1) "1 book" else "${s.value.size} books", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(s.value, key = { it.id }) { b -> BookTile(b, Modifier.animateItem()) { onBook(b.id) } }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun ContinueCard(b: Book, starting: Boolean, onOpen: () -> Unit, onResume: () -> Unit) {
    Column(Modifier.width(150.dp).clickable(onClick = onOpen)) {
        Box {
            Cover(b.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp), Icons.Rounded.AutoStories)
            FilledIconButton(onClick = onResume, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(44.dp)) {
                if (starting) LoadingIndicator(Modifier.size(28.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Icon(Icons.Rounded.PlayArrow, contentDescription = "Resume")
            }
        }
        ProgressLine(b.progress, Modifier.padding(top = 8.dp))
        Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(remaining(b.durationSec, b.progress), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BookTile(b: Book, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(onClick = onClick)) {
        Box {
            Cover(b.cover, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(20.dp), Icons.Rounded.AutoStories)
            if (b.progress?.finished == true) Icon(
                Icons.Rounded.CheckCircle, contentDescription = "Finished", tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp),
            )
        }
        ProgressLine(b.progress?.takeIf { !it.finished }, Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(6.dp))
        Text(b.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(b.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ErrorSnack(message: String, onDismiss: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.material3.Snackbar(
            action = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("OK") } },
        ) { Text(message) }
    }
}

