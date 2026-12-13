@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.music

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

/** Álbum: portada grande, datos, Play / Shuffle y lista de canciones, con los colores de la portada. */
@Composable
fun AlbumScreen(vm: AlbumViewModel, onBack: () -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val detail = (vm.state as? Loadable.Ready)?.value
    CoverTheme(detail?.album?.cover, dark = true) {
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
private fun AlbumContent(d: AlbumDetail, padding: PaddingValues, onArtist: (String) -> Unit) {
    val player = LocalPlayer.current
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val head = entrance(0, m.slowSpatialSpec())
    val rest = entrance(120, m.defaultSpatialSpec())
    val multiDisc = d.tracks.mapNotNull { it.disc }.distinct().size > 1
    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(d.album.cover, Modifier.size(260.dp).rise(head.value, px).shadow(24.dp, RoundedCornerShape(32.dp)), RoundedCornerShape(32.dp))
                Spacer(Modifier.height(20.dp))
                Text(d.album.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.rise(rest.value, px))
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
                Row(Modifier.padding(vertical = 20.dp).rise(rest.value, px), horizontalArrangement = Arrangement.spacedBy(if (fromServer) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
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
