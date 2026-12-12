package dev.jotnar.skald.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.ArtistDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.CoverTheme
import kotlinx.coroutines.launch

/**
 * Artista: imagen cuadrada a todo el ancho que se funde con el fondo (sirve igual para grupos que
 * para solistas), nombre encima, canciones populares, álbumes y artistas similares.
 */
@Composable
fun ArtistScreen(vm: ArtistViewModel, onBack: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val detail = (vm.state as? Loadable.Ready)?.value
    CoverTheme(detail?.image, dark = true) {
        Scaffold(containerColor = MaterialTheme.colorScheme.surface, bottomBar = bottomBar) { padding ->
            Box(Modifier.fillMaxSize()) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> ArtistContent(vm, s.value, padding, onAlbum, onArtist)
                }
                FilledTonalIconButton(
                    onClick = onBack,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                    modifier = Modifier.statusBarsPadding().padding(8.dp),
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            }
        }
    }
}

@Composable
private fun ArtistContent(vm: ArtistViewModel, d: ArtistDetail, padding: PaddingValues, onAlbum: (String) -> Unit, onArtist: (String) -> Unit) {
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    val bg = MaterialTheme.colorScheme.surface
    LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                Cover(d.image, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), Icons.Rounded.Person)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to bg)))
                Text(
                    d.artist.name, style = MaterialTheme.typography.displayMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            Text(
                listOfNotNull(
                    if (d.albums.size == 1) "1 album" else "${d.albums.size} albums",
                    d.topTracks.takeIf { it.isNotEmpty() }?.let { "popular songs" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Row(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { player.play(d.topTracks) }, enabled = d.topTracks.isNotEmpty(), modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Play")
                }
                FilledTonalButton(onClick = { scope.launch { player.play(vm.allTracks(d), shuffled = true) } }, modifier = Modifier.height(52.dp)) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Shuffle")
                }
            }
        }
        if (d.topTracks.isNotEmpty()) {
            item { SectionTitle("Popular") }
            itemsIndexed(d.topTracks.take(5), key = { _, t -> "top" + t.id }) { i, t ->
                TrackRow(t, player.current?.id == t.id, player.isPlaying, showCover = true, onClick = { player.play(d.topTracks, i) }, onAlbum = onAlbum)
            }
        }
        if (d.albums.isNotEmpty()) {
            item {
                SectionTitle("Albums")
                LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(d.albums, key = { it.id }) { a -> AlbumTile(a, width = 150.dp) { onAlbum(a.id) } }
                }
            }
        }
        if (d.similar.isNotEmpty()) {
            item {
                SectionTitle("Similar artists")
                LazyRow(contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(d.similar, key = { "sim" + it.id }) { a ->
                        Column(Modifier.width(96.dp).clickable { onArtist(a.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Cover(a.cover, Modifier.size(96.dp), CircleShape, Icons.Rounded.Person)
                            Text(a.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleLarge,
    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp).graphicsLayer { },
)
