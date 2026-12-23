@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.music

import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.theme.GoogleSans

import dev.jotnar.skald.ui.components.focusFrame
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.AlbumDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.CoverTheme

/** Álbum en el panel de la derecha (tablet y tele, al lado de la biblioteca). */
@Composable
fun AlbumPane(vm: AlbumViewModel, onArtist: (String) -> Unit, modifier: Modifier = Modifier) {
    val detail = (vm.state as? Loadable.Ready)?.value
    CoverTheme(detail?.album?.cover, dark = true) {
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = RoundedCornerShape(28.dp), modifier = modifier) {
            when (val s = vm.state) {
                Loadable.Loading -> CenteredLoading()
                is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                is Loadable.Ready -> AlbumContent(s.value, PaddingValues(top = 8.dp), onArtist, pane = true)
            }
        }
    }
}

/** Álbum: portada grande, datos, Play / Shuffle y lista de canciones, con los colores de la portada. */
@Composable
fun AlbumScreen(vm: AlbumViewModel, onBack: () -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val detail = (vm.state as? Loadable.Ready)?.value
    CoverTheme(detail?.album?.cover, dark = true) {
        if (dev.jotnar.skald.ui.components.LocalLayout.current.tv) {
            androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> AlbumTv(s.value, onArtist)
                }
            }
            return@CoverTheme
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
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
                is Loadable.Ready -> AlbumContent(s.value, padding, onArtist)
            }
        }
    }
}

@Composable
private fun AlbumContent(d: AlbumDetail, padding: PaddingValues, onArtist: (String) -> Unit, pane: Boolean = false) {
    val player = LocalPlayer.current
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val head = entrance(0, m.slowSpatialSpec())
    val rest = entrance(120, m.defaultSpatialSpec())
    val multiDisc = d.tracks.mapNotNull { it.disc }.distinct().size > 1
    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            val header: @Composable (@Composable () -> Unit, @Composable () -> Unit) -> Unit = { cover, info ->
                if (pane) Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Bottom) {
                    cover(); Column(Modifier.padding(start = 24.dp)) { info() }
                } else Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) { cover(); Spacer(Modifier.height(20.dp)); info() }
            }
            header({
                Cover(d.album.cover, Modifier.size(if (pane) 168.dp else 260.dp).rise(head.value, px).shadow(24.dp, RoundedCornerShape(if (pane) 24.dp else 32.dp)), RoundedCornerShape(if (pane) 24.dp else 32.dp))
            }) {
                Text(d.album.title, style = MaterialTheme.typography.headlineMedium, textAlign = if (pane) TextAlign.Start else TextAlign.Center, modifier = Modifier.rise(rest.value, px))
                Text(
                    d.album.artist, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp).rise(rest.value, px).clickable(enabled = d.album.artistId != null) { d.album.artistId?.let(onArtist) },
                )
                Text(
                    listOfNotNull(d.album.year?.toString(), "${d.tracks.size} songs", formatLong((d.tracks.sumOf { it.durationMs } / 1000).toInt())).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).rise(rest.value, px),
                )
                val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
                val fromServer = d.album.id.startsWith(dev.jotnar.skald.data.music.SRV)
                val startMix = rememberStartMix()
                val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = if (fromServer) 10.dp else 24.dp)
                // En el panel estrecho (tele) los botones pasan a otra línea en vez de cortarse.
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(Modifier.padding(vertical = 20.dp).rise(rest.value, px), horizontalArrangement = Arrangement.spacedBy(if (fromServer) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { player.play(d.tracks) }, contentPadding = pad, modifier = Modifier.height(52.dp).width(if (fromServer) 96.dp else 150.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Play", maxLines = 1)
                    }
                    FilledTonalButton(onClick = { player.play(d.tracks, shuffled = true) }, contentPadding = pad, modifier = Modifier.height(52.dp).width(if (fromServer) 112.dp else 150.dp)) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Shuffle", maxLines = 1)
                    }
                    if (fromServer) FilledTonalButton(onClick = { startMix(MixSeed(d.album.id, d.album.title, d.album.artist)) }, contentPadding = pad, modifier = Modifier.height(52.dp).width(88.dp)) {
                        Icon(Icons.Rounded.Radio, contentDescription = null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Mix", maxLines = 1)
                    }
                    if (fromServer) dev.jotnar.skald.ui.components.DownloadButton(
                        dev.jotnar.skald.data.downloads.Downloads.albumGroup(d.album.id), "this album",
                    ) { downloads?.downloadAlbum(d) }
                }
            }
        }
        itemsIndexed(d.tracks, key = { _, t -> t.id }) { i, t ->
            if (multiDisc && (i == 0 || d.tracks[i - 1].disc != t.disc)) {
                Text("Disc ${t.disc}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp))
            }
            Box(Modifier.rise(rest.value, px)) {
                TrackRow(t, playing = player.current?.id == t.id, isPlayingNow = player.isPlaying, showCover = false, onClick = { player.play(d.tracks, i) }, onArtist = onArtist)
            }
        }
    }
}

/**
 * Álbum en la tele (tablero TV · Album): portada, datos y botones a la izquierda; las canciones a la
 * derecha, cada una con foco propio (fila blanca). El foco empieza en la que suena, si es de este
 * álbum, o en Play.
 */
@Composable
private fun AlbumTv(d: AlbumDetail, onArtist: (String) -> Unit) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val multiDisc = d.tracks.mapNotNull { it.disc }.distinct().size > 1
    val playIndex = d.tracks.indexOfFirst { it.id == player.current?.id }
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val trackFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (playIndex - 2).coerceAtLeast(0))
    LaunchedEffect(d.album.id) {
        kotlinx.coroutines.delay(50)
        suspendRunCatching { if (playIndex >= 0) trackFocus.requestFocus() else playFocus.requestFocus() }
    }
    Row(Modifier.fillMaxSize().padding(start = 24.dp, top = 30.dp, end = 32.dp)) {
        Column(Modifier.width(300.dp).verticalScroll(rememberScrollState())) {
            Cover(d.album.cover, Modifier.size(220.dp), RoundedCornerShape(24.dp))
            Text(d.album.title, fontFamily = GoogleSans, fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight(700), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 16.dp))
            Text(d.album.artist, fontFamily = GoogleSans, fontSize = 15.sp, color = c.primary, modifier = Modifier.padding(top = 4.dp))
            Text(
                listOfNotNull(d.album.year?.toString(), "${d.tracks.size} songs", formatLong((d.tracks.sumOf { it.durationMs } / 1000).toInt())).joinToString(" · "),
                fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
            val fromServer = d.album.id.startsWith(dev.jotnar.skald.data.music.SRV)
            val startMix = rememberStartMix()
            Row(Modifier.padding(top = 16.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { player.play(d.tracks) }, modifier = Modifier.height(44.dp).focusRequester(playFocus)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text("Play")
                }
                androidx.compose.material3.FilledTonalIconButton(onClick = { player.play(d.tracks, shuffled = true) }, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle") }
                if (fromServer) androidx.compose.material3.FilledTonalIconButton(onClick = { startMix(MixSeed(d.album.id, d.album.title, d.album.artist)) }, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Radio, contentDescription = "Mix") }
                if (d.album.artistId != null) androidx.compose.material3.FilledTonalIconButton(onClick = { onArtist(d.album.artistId) }, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Person, contentDescription = "Artist") }
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
            itemsIndexed(d.tracks, key = { _, t -> t.id }) { i, t ->
                if (multiDisc && (i == 0 || d.tracks[i - 1].disc != t.disc)) {
                    Text("Disc ${t.disc}", fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 6.dp))
                }
                TvTrackRow(t, i + 1, playing = player.current?.id == t.id, isPlaying = player.isPlaying,
                    modifier = if (i == playIndex) Modifier.focusRequester(trackFocus) else Modifier) { player.play(d.tracks, i) }
            }
        }
    }
}

/** Canción en la tele: número (o barras si suena), título y duración; con el foco, fila blanca. */
@Composable
fun TvTrackRow(t: dev.jotnar.skald.data.music.Track, number: Int, playing: Boolean, isPlaying: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val fg = if (focused) c.surface else c.onSurface
    androidx.compose.material3.Surface(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(14.dp), color = if (focused) c.onSurface else Color.Transparent,
        modifier = modifier.fillMaxWidth().height(44.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.CenterEnd) {
                if (playing) Box(Modifier.size(16.dp)) { EqualizerBars(if (focused) c.surface else c.primary, isPlaying) }
                else Text("$number", fontFamily = GoogleSans, fontSize = 14.sp, color = if (focused) c.surface else c.onSurfaceVariant)
            }
            Text(t.title, fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(if (focused || playing) 600 else 500), maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (playing && !focused) c.primary else fg, modifier = Modifier.weight(1f).padding(start = 14.dp))
            Text(formatDuration(t.durationMs), fontFamily = GoogleSans, fontSize = 13.sp, color = if (focused) c.surface.copy(alpha = 0.75f) else c.onSurfaceVariant)
        }
    }
}
