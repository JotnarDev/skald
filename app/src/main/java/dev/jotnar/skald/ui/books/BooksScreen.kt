package dev.jotnar.skald.ui.books

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.components.focusFrame
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver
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
import dev.jotnar.skald.ui.theme.LocalSkaldColors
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

/**
 * Pestaña Audiobooks (lienzo aprobado): chips All · In progress · Not started · Finished, la
 * tarjeta grande "Continue" del último libro empezado y la cuadrícula de portadas de libro.
 */
@Composable
fun BooksScreen(vm: BooksViewModel, connected: Boolean, onBook: (String) -> Unit, contentPadding: PaddingValues) = SpokenTheme(podcast = false) {
    if (!connected) { ErrorMessage(str(R.string.connect_audiobookshelf_in_settings_to_see), onRetry = null); return@SpokenTheme }
    val player = LocalPlayer.current
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    dev.jotnar.skald.ui.components.RefreshBox(isRefreshing = vm.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        when (val s = vm.books) {
            Loadable.Loading -> CenteredLoading()
            is Loadable.Failed -> ErrorMessage(s.message, vm::refresh)
            is Loadable.Ready -> {
                val hero = vm.continueItems.firstOrNull()?.let { c -> s.value.firstOrNull { it.id == c.id } ?: c }
                val shown = remember(s.value, vm.filter, vm.sort) { s.value.filter { it.matches(vm.filter) }.sortedFor(vm.sort) }
                val enter = List(3) { entrance(40L + it * 70L, m.defaultSpatialSpec()) }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (dev.jotnar.skald.ui.components.LocalLayout.current.tv) 118.dp else 104.dp),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "chips") {
                        LazyRow(
                            Modifier.padding(top = 4.dp).rise(enter[0].value, px),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(BookFilter.entries, key = { it.name }) { f -> SkaldChip(f.label, vm.filter == f) { vm.filter = f } }
                        }
                    }
                    if (hero != null && (vm.filter == BookFilter.All || vm.filter == BookFilter.InProgress)) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hero") {
                            ContinueHero(hero, starting = vm.starting == hero.id, modifier = Modifier.rise(enter[1].value, px), onOpen = { onBook(hero.id) }) {
                                if (player.current?.absItemId == hero.id) player.toggle()
                                else vm.start(hero.id, null) { session, speed -> player.playSession(session, speed) }
                            }
                        }
                    }
                    if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                        Text(str(R.string.no_books_here), fontFamily = GoogleSans, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 24.dp))
                    }
                    items(shown, key = { it.id }) { b -> BookTile(b, Modifier.animateItem().rise(enter[2].value, px)) { onBook(b.id) } }
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

/** Menú de orden de Audiobooks (botón de la cabecera). */
@Composable
fun BookSortButton(vm: BooksViewModel) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = str(R.string.sort)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            BookSort.entries.forEach { s ->
                DropdownMenuItem(text = { Text(s.label) }, onClick = { open = false; vm.sort = s }, trailingIcon = { if (vm.sort == s) Icon(Icons.Rounded.Check, null) })
            }
        }
    }
}

/** Tarjeta "CONTINUE": portada de libro, título, autor, progreso, lo que queda y reanudar. */
@Composable
private fun ContinueHero(b: Book, starting: Boolean, modifier: Modifier, onOpen: () -> Unit, onResume: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val playing = player.current?.absItemId == b.id && player.isPlaying
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onOpen, interactionSource = source, shape = RoundedCornerShape(28.dp),
        color = c.primary.copy(alpha = 0.10f).compositeOver(c.surface),
        modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.padding(16.dp).height(140.dp)) {
            Cover(b.cover, Modifier.size(100.dp, 140.dp), RoundedCornerShape(14.dp), Icons.Rounded.AutoStories)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text("CONTINUE", fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight(650), letterSpacing = 0.5.sp, color = c.primary)
                Text(b.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600)),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                Text(b.author, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                SlimProgress((b.progress?.fraction ?: 0.0).toFloat(), height = 6.dp, track = c.primary.copy(alpha = 0.18f).compositeOver(c.surface))
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(remaining(b.durationSec, b.progress), fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                    val corner by animateDpAsState(if (playing) 24.dp else 16.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "heroPlay")
                    Surface(onClick = onResume, shape = RoundedCornerShape(corner), color = c.primary, contentColor = c.onPrimary, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            when {
                                starting -> LoadingIndicator(Modifier.size(30.dp), color = c.onPrimary)
                                playing -> Icon(Icons.Rounded.Pause, contentDescription = str(R.string.pause), modifier = Modifier.size(28.dp))
                                else -> Icon(Icons.Rounded.PlayArrow, contentDescription = str(R.string.resume_2), modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Libro en la cuadrícula: portada vertical (radio 12), progreso o "Finished", título y autor. */
@Composable
fun BookTile(b: Book, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Cover(b.cover, Modifier.fillMaxWidth().aspectRatio(116f / 164f).focusFrame(source, RoundedCornerShape(12.dp)), RoundedCornerShape(12.dp), Icons.Rounded.AutoStories)
        val p = b.progress
        when {
            p?.finished == true -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = LocalSkaldColors.current.success, modifier = Modifier.size(14.dp))
                Text(str(R.string.finished), fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = LocalSkaldColors.current.success, modifier = Modifier.padding(start = 4.dp))
            }
            p != null && p.fraction > 0 -> SlimProgress(p.fraction.toFloat())
            else -> Spacer(Modifier.height(4.dp))
        }
        Column {
            Text(b.title, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(b.author, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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

