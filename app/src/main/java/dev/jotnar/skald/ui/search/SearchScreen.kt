package dev.jotnar.skald.ui.search

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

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
    val tv = dev.jotnar.skald.ui.components.LocalLayout.current.tv
    if (tv) { TvSearch(vm, onAlbum, onArtist, onBook, onPodcast); return }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Scaffold(
        topBar = {
            Column {
                TextField(
                    state = vm.query,
                    placeholder = { Text(str(R.string.songs_albums_artists_books_podcasts)) },
                    leadingIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) } },
                    trailingIcon = {
                        if (vm.query.text.isNotEmpty()) IconButton(onClick = { vm.query.clearText() }) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.clear)) }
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
        Box(Modifier.fillMaxSize().padding(padding)) {
            SearchResults(vm, onAlbum, onArtist, onBook, onPodcast)
            vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
        }
    }
}

/** Resultados: artistas y álbumes en filas, canciones, audiolibros y podcasts. */
@Composable
private fun SearchResults(vm: SearchViewModel, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val player = LocalPlayer.current
    val r = vm.results
    when {
        r == null -> Hint(str(R.string.search_everything_at_once_your_music))
        r.isEmpty && r.failed.isEmpty() -> Hint(str(R.string.nothing_found_for, vm.query.text))
        else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (r.failed.isNotEmpty()) item { Text(str(R.string.couldnt_search, r.failed.joinToString(str(R.string.or))), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(20.dp)) }
            if (r.music.artists.isNotEmpty()) {
                item { Header(str(R.string.artists)) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(r.music.artists, key = { it.id }) { a -> ArtistChip(a) { onArtist(a.id) } }
                    }
                }
            }
            if (r.music.albums.isNotEmpty()) {
                item { Header(str(R.string.albums)) }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(r.music.albums, key = { it.id }) { a -> AlbumTile(a, width = 132.dp) { onAlbum(a.id) } }
                    }
                }
            }
            if (r.music.tracks.isNotEmpty()) {
                item { Header(str(R.string.songs)) }
                itemsIndexed(r.music.tracks, key = { _, t -> "t" + t.id }) { i, t ->
                    TrackRow(t, player.current?.id == t.id, player.isPlaying, showCover = true,
                        onClick = { player.play(r.music.tracks, i) }, onAlbum = onAlbum, onArtist = onArtist)
                }
            }
            if (r.books.isNotEmpty()) {
                item { Header(str(R.string.audiobooks)) }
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
                item { Header(str(R.string.podcasts)) }
                items(r.podcasts, key = { "p" + it.id }) { p ->
                    ListItem(
                        modifier = Modifier.clickable { onPodcast(p.id) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Cover(p.cover, Modifier.size(56.dp), RoundedCornerShape(12.dp), Icons.Rounded.Podcasts) },
                        supportingContent = { Text(str(R.string.episodes, p.author, p.episodeCount), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    ) { Text(p.title, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

private const val KEYS = "abcdefghijklmnopqrstuvwxyz1234567890"

/**
 * Búsqueda en la tele (tablero TV · Search): a la izquierda lo escrito y un teclado propio de 6
 * columnas (más rápido con el mando que el de la tele), espacio, borrar y voz; los resultados a la
 * derecha se actualizan al escribir. El foco empieza en la "a".
 */
@Composable
private fun TvSearch(vm: SearchViewModel, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { suspendRunCatching { first.requestFocus() } }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.query.setTextAndPlaceCursorAtEnd(it) }
    }
    fun type(t: String) = vm.query.edit { append(t) }
    Row(Modifier.fillMaxSize().padding(start = 24.dp, top = 26.dp)) {
        Column(Modifier.width(270.dp)) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).background(c.surfaceContainerHigh, CircleShape).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = c.onSurfaceVariant)
                Text(vm.query.text.toString().ifEmpty { str(R.string.search) }, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (vm.query.text.isEmpty()) c.onSurfaceVariant else c.onSurface, modifier = Modifier.padding(start = 10.dp))
            }
            if (vm.searching) LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
            Spacer(Modifier.height(16.dp))
            KEYS.chunked(6).forEachIndexed { row, keys ->
                Row(Modifier.padding(bottom = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    keys.forEachIndexed { col, k ->
                        TvKey(Modifier.size(36.dp).then(if (row == 0 && col == 0) Modifier.focusRequester(first) else Modifier), { type(k.toString()) }) {
                            Text(k.toString(), fontSize = 16.sp, fontWeight = FontWeight(600))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TvKey(Modifier.weight(1f).height(36.dp), { type(" ") }) { Text(str(R.string.space), fontSize = 13.sp, fontWeight = FontWeight(600)) }
                TvKey(Modifier.width(60.dp).height(36.dp), { vm.query.edit { if (length > 0) replace(length - 1, length, "") } }) { Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = str(R.string.delete)) }
                TvKey(Modifier.width(60.dp).height(36.dp), { vm.query.clearText() }) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.clear)) }
                TvKey(Modifier.width(60.dp).height(36.dp), {
                    suspendRunCatching { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                }) { Icon(Icons.Rounded.Mic, contentDescription = str(R.string.voice_search)) }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp)) { SearchResults(vm, onAlbum, onArtist, onBook, onPodcast) }
    }
}

/** Tecla del teclado de la tele: gris, y blanca con el foco. */
@Composable
private fun TvKey(modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Surface(onClick = onClick, interactionSource = source, shape = RoundedCornerShape(10.dp),
        color = if (focused) c.onSurface else c.surfaceContainerHigh, contentColor = if (focused) c.surface else c.onSurface, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) { content() }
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
