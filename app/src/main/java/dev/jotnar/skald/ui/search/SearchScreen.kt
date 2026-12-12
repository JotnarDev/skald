package dev.jotnar.skald.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.Artist
import dev.jotnar.skald.ui.books.ErrorSnack
import dev.jotnar.skald.ui.books.ProgressLine
import dev.jotnar.skald.ui.books.remaining
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.AlbumTile
import dev.jotnar.skald.ui.music.TrackRow
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.SpokenTheme

/** Búsqueda en música (servidor y teléfono), audiolibros y podcasts a la vez. */
@Composable
fun SearchScreen(
    vm: SearchViewModel,
    onBack: () -> Unit,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
    onBook: (String) -> Unit,
    onPodcast: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val player = LocalPlayer.current
    Scaffold(
        topBar = {
            Column {
                TextField(
                    state = vm.query,
                    placeholder = { Text("Songs, albums, artists, books, podcasts") },
                    leadingIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                    trailingIcon = {
                        if (vm.query.text.isNotEmpty()) IconButton(onClick = { vm.query.clearText() }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                        else Icon(Icons.Rounded.Search, null)
                    },
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).focusRequester(focus),
                )
                if (vm.searching) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            }
        },
        bottomBar = bottomBar,
    ) { padding ->
        val r = vm.results
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                r == null -> Hint("Search everything at once: your music server, this phone and Audiobookshelf.")
                r.isEmpty && r.failed.isEmpty() -> Hint("Nothing found for “${vm.query.text}”.")
                else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (r.failed.isNotEmpty()) item { Text("Couldn't search ${r.failed.joinToString(" or ")}.", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
                    if (r.music.artists.isNotEmpty()) {
                        item { Header("Artists") }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(r.music.artists, key = { it.id }) { a -> ArtistChip(a) { onArtist(a.id) } }
                            }
                        }
                    }
                    if (r.music.albums.isNotEmpty()) {
                        item { Header("Albums") }
                        item {
                            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(r.music.albums, key = { it.id }) { a -> AlbumTile(a, width = 132.dp) { onAlbum(a.id) } }
                            }
                        }
                    }
                    if (r.music.tracks.isNotEmpty()) {
                        item { Header("Songs") }
                        itemsIndexed(r.music.tracks, key = { _, t -> "t" + t.id }) { i, t ->
                            TrackRow(t, player.current?.id == t.id, player.isPlaying, showCover = true,
                                onClick = { player.play(r.music.tracks, i) }, onAlbum = onAlbum, onArtist = onArtist)
                        }
                    }
                    if (r.books.isNotEmpty()) {
                        item { Header("Audiobooks") }
                        items(r.books, key = { "b" + it.id }) { b ->
                            SpokenTheme(podcast = false) {
                                ListItem(
                                    modifier = Modifier.clickable { onBook(b.id) },
                                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                    leadingContent = { Cover(b.cover, Modifier.size(56.dp), RoundedCornerShape(12.dp), Icons.Rounded.AutoStories) },
                                    supportingContent = {
                                        Column {
                                            Text(listOfNotNull(b.author, b.series).joinToString(" · ") + " · " + remaining(b.durationSec, b.progress), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            ProgressLine(b.progress?.takeIf { !it.finished }, Modifier.padding(top = 4.dp).width(120.dp))
                                        }
                                    },
                                ) { Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                    if (r.podcasts.isNotEmpty()) {
                        item { Header("Podcasts") }
                        items(r.podcasts, key = { "p" + it.id }) { p ->
                            ListItem(
                                modifier = Modifier.clickable { onPodcast(p.id) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { Cover(p.cover, Modifier.size(56.dp), RoundedCornerShape(12.dp), Icons.Rounded.Podcasts) },
                                supportingContent = { Text("${p.author} · ${p.episodeCount} episodes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            ) { Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
            vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
        }
    }
}

@Composable
private fun Header(text: String) = Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp))

@Composable
private fun Hint(text: String) = Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun ArtistChip(a: Artist, onClick: () -> Unit) = Column(Modifier.width(96.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
    Cover(a.cover, Modifier.size(88.dp), CircleShape, Icons.Rounded.Person)
    Text(a.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
}
