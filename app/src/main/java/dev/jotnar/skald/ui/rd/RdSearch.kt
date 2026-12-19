package dev.jotnar.skald.ui.rd

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.remaining
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.search.SearchViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Buscar del teléfono (tablero RDSearch): campo en píldora con micrófono; sin texto, búsquedas
 * recientes, "Continue", tus artistas y géneros; con texto, los resultados de todas las fuentes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RdSearch(
    vm: SearchViewModel,
    onBack: () -> Unit,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
    onBook: (String) -> Unit,
    onPodcast: (String) -> Unit,
    onGenre: (String) -> Unit,
    bar: @Composable () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val wideSearch = rdWide()
    val player = LocalPlayer.current
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    LaunchedEffect(Unit) { vm.loadIdle() }
    val recent by (vm.recent?.items ?: MutableStateFlow(emptyList())).collectAsStateWithLifecycle()
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.query.setTextAndPlaceCursorAtEnd(it) }
    }
    // Lo buscado se guarda al abrir un resultado.
    fun remember(then: () -> Unit) { vm.recent?.add(vm.query.text.toString()); then() }
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            RdBackdrop(player.current?.cover, 0.22f)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.statusBarsPadding().padding(start = 12.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RdIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                    Row(
                        Modifier.weight(1f).height(56.dp).clip(CircleShape).background(c.s3).padding(start = 20.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            if (vm.query.text.isEmpty()) Text("Songs, artists, books, podcasts", style = rd(16), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            BasicTextField(
                                state = vm.query, textStyle = rd(16).copy(color = c.onSurface), cursorBrush = SolidColor(c.primary),
                                lineLimits = TextFieldLineLimits.SingleLine, modifier = Modifier.fillMaxWidth().focusRequester(focus),
                                onKeyboardAction = { vm.recent?.add(vm.query.text.toString()); keyboard.clearFocus() },
                            )
                        }
                        if (vm.query.text.isNotEmpty()) RdIconButton(Icons.Rounded.Close, "Clear", { vm.query.clearText() }, size = 44.dp, fg = c.onv)
                        else RdIconButton(Icons.Rounded.Mic, "Search by voice", {
                            runCatching {
                                voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                            }
                        }, size = 44.dp, fg = c.onv)
                    }
                }
                if (vm.searching) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 4.dp))
                val r = vm.results
                LazyColumn(contentPadding = PaddingValues(bottom = rdBottomPadding()), modifier = Modifier.weight(1f)) {
                    if (r == null) {
                        if (recent.isNotEmpty()) item(key = "recent") {
                            Column(Modifier.padding(top = 20.dp)) {
                                RdH2("Recent searches", action = "Clear", onAction = { vm.recent?.clear() })
                                FlowRow(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    recent.forEach { q -> RdChip(q, false, { vm.query.setTextAndPlaceCursorAtEnd(q) }, icon = Icons.Rounded.History) }
                                }
                            }
                        }
                        if (vm.shortcuts.isNotEmpty()) item(key = "continue") {
                            Column(Modifier.padding(top = 22.dp)) {
                                RdH2("Continue")
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(vm.shortcuts, key = { it.kind + it.id }) { s ->
                                        RdTile(s.cover, s.title, s.subtitle, {
                                            when (s.kind) { "album" -> onAlbum(s.id); "book" -> onBook(s.id); else -> s.podcastId?.let(onPodcast) }
                                        }, 120.dp, placeholder = when (s.kind) { "album" -> Icons.Rounded.Album; "book" -> Icons.Rounded.AutoStories; else -> Icons.Rounded.Podcasts })
                                    }
                                }
                            }
                        }
                        if (vm.artists.isNotEmpty()) item(key = "artists") {
                            Column(Modifier.padding(top = 22.dp)) {
                                RdH2("Your artists")
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(vm.artists, key = { it.id }) { a -> RdTile(a.cover, a.name, null, { onArtist(a.id) }, 104.dp, 104.dp, circle = true, placeholder = Icons.Rounded.Person) }
                                }
                            }
                        }
                        if (vm.genres.isNotEmpty()) item(key = "genres") {
                            Column(Modifier.padding(top = 22.dp)) {
                                RdH2("Genres")
                                val tones = listOf(c.primaryContainer to c.onPrimaryContainer, c.secondaryContainer to c.onSecondaryContainer, c.tertiaryContainer to c.onTertiaryContainer, c.s3 to c.onSurface)
                                val per = if (wideSearch) 4 else 2
                                vm.genres.chunked(per).forEachIndexed { row, pair ->
                                    Row(Modifier.padding(horizontal = 20.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        pair.forEachIndexed { col, g ->
                                            val (bg, fg) = tones[(row * per + col + row) % tones.size]
                                            Surface(onClick = { onGenre(g) }, shape = RoundedCornerShape(18.dp), color = bg, contentColor = fg, modifier = Modifier.weight(1f).height(56.dp).rdEnter(row * per + col)) {
                                                Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) { Text(g, style = rd(16, 650), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            }
                                        }
                                        repeat(per - pair.size) { Box(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                        return@LazyColumn
                    }
                    if (r.isEmpty && r.failed.isEmpty()) {
                        item(key = "none") { Text("Nothing found for “${vm.query.text}”.", style = rd(16), color = c.onv, modifier = Modifier.padding(24.dp)) }
                        return@LazyColumn
                    }
                    if (r.failed.isNotEmpty()) item(key = "failed") { Text("Couldn't search ${r.failed.joinToString(" or ")}.", style = rd(14), color = c.error, modifier = Modifier.padding(20.dp)) }
                    if (r.music.artists.isNotEmpty()) item(key = "rartists") {
                        Column(Modifier.padding(top = 16.dp)) {
                            RdH2("Artists")
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                                items(r.music.artists, key = { it.id }) { a -> RdTile(a.cover, a.name, null, { remember { onArtist(a.id) } }, 104.dp, 104.dp, circle = true, placeholder = Icons.Rounded.Person) }
                            }
                        }
                    }
                    if (r.music.albums.isNotEmpty()) item(key = "ralbums") {
                        Column(Modifier.padding(top = 20.dp)) {
                            RdH2("Albums")
                            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                items(r.music.albums, key = { it.id }) { a -> RdTile(a.cover, a.title, a.artist, { remember { onAlbum(a.id) } }, 132.dp, placeholder = Icons.Rounded.Album) }
                            }
                        }
                    }
                    if (r.music.tracks.isNotEmpty()) {
                        item(key = "rsongs") { RdH2("Songs", Modifier.padding(top = 20.dp)) }
                        itemsIndexed(r.music.tracks, key = { _, t -> "t" + t.id }) { i, t ->
                            RdRow(t.cover, t.title, t.artist, { vm.recent?.add(vm.query.text.toString()); player.play(r.music.tracks, i) },
                                accent = player.current?.id == t.id, placeholder = Icons.Rounded.Album)
                        }
                    }
                    if (r.books.isNotEmpty()) {
                        item(key = "rbooks") { RdH2("Audiobooks", Modifier.padding(top = 20.dp)) }
                        items(r.books, key = { "b" + it.id }) { b ->
                            RdRow(b.cover, b.title, listOf(b.author, remaining(b.durationSec, b.progress)).joinToString(" · "), { remember { onBook(b.id) } },
                                placeholder = Icons.Rounded.AutoStories, coverSize = 56.dp)
                        }
                    }
                    if (r.podcasts.isNotEmpty()) {
                        item(key = "rpods") { RdH2("Podcasts", Modifier.padding(top = 20.dp)) }
                        items(r.podcasts, key = { "p" + it.id }) { p ->
                            RdRow(p.cover, p.title, "${p.author} · ${p.episodeCount} episodes", { remember { onPodcast(p.id) } }, placeholder = Icons.Rounded.Podcasts)
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { bar() }
            vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
        }
    }
    LaunchedEffect(Unit) { if (vm.query.text.isEmpty()) runCatching { focus.requestFocus() } }
}
