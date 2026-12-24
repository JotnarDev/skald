@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import dev.jotnar.skald.core.suspendRunCatching
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jotnar.skald.data.downloads.Downloads
import dev.jotnar.skald.data.music.AlbumDetail
import dev.jotnar.skald.data.music.ArtistDetail
import dev.jotnar.skald.data.music.SRV
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.ui.components.LocalDownloads
import dev.jotnar.skald.ui.components.rememberDownload
import dev.jotnar.skald.ui.music.AlbumViewModel
import dev.jotnar.skald.ui.music.ArtistViewModel
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.music.MixSeed
import dev.jotnar.skald.ui.music.canMix
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.music.formatLong
import dev.jotnar.skald.ui.music.rememberStartMix
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.playlists.LocalMusic
import dev.jotnar.skald.ui.setup.pressScale
import kotlinx.coroutines.launch

private fun songs(n: Int) = plural(R.plurals.songs, n)

/**
 * Artista (tablero RDArtist): foto a sangre que se funde, el logo de la banda (o el nombre), lo que
 * hay, Mix · Aleatorio (cuadrado grande) · Favorito, y los álbumes.
 */
@Composable
fun RdArtist(vm: ArtistViewModel, onBack: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, bar: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    val startMix = rememberStartMix()
    val context = LocalContext.current
    var infoOpen by remember { mutableStateOf(false) }
    var release by remember { mutableStateOf<dev.jotnar.skald.data.music.ReleaseGroup?>(null) }
    val artistList = rememberLazyListState()
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when (val s = vm.state) {
                Loadable.Loading -> CenteredLoading()
                is Loadable.Failed -> ErrorMessage(s.message, onRetry = { vm.load() })
                is Loadable.Ready -> {
                    val d = s.value
                    val tracks = d.albums.sumOf { it.songCount }
                    val secs = d.albums.sumOf { it.durationSec }
                    fun withAll(block: (List<Track>) -> Unit) = scope.launch { vm.allTracks(d).takeIf { it.isNotEmpty() }?.let(block) }
                    // Tablet: foto a lo ancho, nombre y botones abajo a la izquierda (Voxtrona en horizontal).
                    val wide = rdWide()
                    val side = if (wide) 32.dp else 20.dp
                    val heroH = if (wide) 400.dp else 460.dp
                    LazyColumn(state = artistList, contentPadding = PaddingValues(bottom = rdBottomPadding()), modifier = Modifier.fillMaxSize()) {
                        item(key = "hero") {
                            Box(Modifier.fillMaxWidth().height(heroH)) {
                                RdHeroImage(d.image ?: d.artist.cover, heroH, if (wide) 200.dp else 240.dp, placeholder = Icons.Rounded.Person)
                                Column(
                                    Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter).fillMaxWidth().padding(start = if (wide) side else 0.dp),
                                    horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
                                ) {
                                    val logo = vm.logo
                                    var logoFailed by remember(logo) { mutableStateOf(false) }
                                    if (logo != null && !logoFailed) AsyncImage(logo, d.artist.name, contentScale = ContentScale.Fit, onError = { logoFailed = true }, modifier = Modifier.width(if (wide) 360.dp else 280.dp).height(if (wide) 80.dp else 64.dp),
                                        alignment = if (wide) Alignment.CenterStart else Alignment.Center)
                                    else Text(d.artist.name, style = if (wide) rd(52, 800, 58.sp, (-1).sp) else rd(36, 800, 42.sp, (-0.5).sp), textAlign = if (wide) TextAlign.Start else TextAlign.Center,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = if (wide) 0.dp else 24.dp))
                                    Text(
                                        listOfNotNull(plural(R.plurals.albums, d.albums.size), songs(tracks).takeIf { tracks > 0 }, formatLong(secs).takeIf { secs > 0 }).joinToString(" · "),
                                        style = rd(14), color = c.onv, modifier = Modifier.padding(top = 8.dp, bottom = 0.dp),
                                    )
                                    vm.discography?.takeIf { discographyLabel(it) != null }?.let { disco ->
                                        DiscographyBadge(disco, { infoOpen = true }, Modifier.padding(top = 10.dp))
                                    }
                                }
                            }
                        }
                        vm.info?.takeIf { it.hasFacts }?.let { info ->
                            item(key = "info") {
                                Box(Modifier.fillMaxWidth().padding(top = 12.dp, start = side, end = side), contentAlignment = if (wide) Alignment.CenterStart else Alignment.Center) {
                                    ArtistInfoPill(info, { infoOpen = true })
                                }
                            }
                        }
                        item(key = "actions") {
                            Row(Modifier.fillMaxWidth().padding(top = 18.dp, start = if (wide) side else 0.dp), horizontalArrangement = Arrangement.spacedBy(20.dp, if (wide) Alignment.Start else Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                                RdIconButton(Icons.Rounded.AllInclusive, str(R.string.start_mix), {
                                    if (canMix(d.artist.id)) startMix(MixSeed(d.artist.id, d.artist.name, d.artist.name)) else withAll { player.play(it, shuffled = true) }
                                }, size = 56.dp, bg = c.s2)
                                RdIconButton(Icons.Rounded.Shuffle, str(R.string.shuffle), { withAll { player.play(it, shuffled = true) } }, size = 84.dp, bg = c.primary, fg = c.onPrimary, iconSize = 36.dp, shape = RoundedCornerShape(30.dp))
                                if (vm.canStar) RdIconButton(if (vm.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (vm.starred) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites),
                                    vm::toggleStar, size = 56.dp, bg = c.s2, fg = if (vm.starred) c.primary else c.onSurface)
                                else RdIconButton(Icons.Rounded.PlayArrow, str(R.string.play), { withAll { player.play(it) } }, size = 56.dp, bg = c.s2)
                            }
                        }
                        if (d.albums.isNotEmpty()) item(key = "albums") {
                            Column(Modifier.padding(top = 26.dp)) {
                                RdH2(str(R.string.albums), action = "${d.albums.size}")
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(d.albums.sortedByDescending { it.year ?: 0 }, key = { it.id }) { a -> RdTile(a.cover, a.title, a.year?.toString() ?: "", { onAlbum(a.id) }, 156.dp, placeholder = Icons.Rounded.Album) }
                                }
                            }
                        }
                        vm.discography?.let { disco ->
                            if (disco.missing.isNotEmpty()) item(key = "missing") { MissingSection(str(R.string.not_in_your_library), disco.missing, d.artist.name) { release = it } }
                            if (disco.upcoming.isNotEmpty()) item(key = "upcoming") { MissingSection(str(R.string.upcoming_2), disco.upcoming, d.artist.name) { release = it } }
                        }
                        if (d.similar.isNotEmpty()) item(key = "similar") {
                            Column(Modifier.padding(top = 26.dp)) {
                                RdH2(str(R.string.fans_also_like))
                                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    items(d.similar, key = { it.id }) { a -> RdTile(a.cover, a.name, null, { onArtist(a.id) }, 112.dp, 104.dp, circle = true, placeholder = Icons.Rounded.Person) }
                                }
                            }
                        }
                    }
                    RdStatusScrim(artistList, heroH - 140.dp)
                    if (infoOpen) ArtistInfoSheet(d.artist.name, vm.logo, d.albums.size, vm.info ?: dev.jotnar.skald.data.music.ArtistInfo(), vm.discography) { infoOpen = false }
                    release?.let { ReleaseSheet(it) { release = null } }
                    if (vm.starError) LaunchedEffect(Unit) { Toast.makeText(context, str(R.string.couldnt_update_favourites), Toast.LENGTH_SHORT).show(); vm.starError = false }
                }
            }
            Row(Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth()) {
                RdScrimButton(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back), onBack)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                val d = (vm.state as? Loadable.Ready)?.value
                Box {
                    var menu by remember { mutableStateOf(false) }
                    RdScrimButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true })
                    DropdownMenu(menu, { menu = false }) {
                        if (d != null) {
                            fun all(block: (List<Track>) -> Unit) = scope.launch { vm.allTracks(d).takeIf { it.isNotEmpty() }?.let(block) }
                            DropdownMenuItem({ Text(str(R.string.play_all)) }, { menu = false; all { player.play(it) } }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) })
                            DropdownMenuItem({ Text(str(R.string.play_next)) }, { menu = false; all { player.playNext(it) } }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) })
                            DropdownMenuItem({ Text(str(R.string.add_to_queue)) }, { menu = false; all { player.addToQueue(it) } }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) })
                            if (canMix(d.artist.id)) DropdownMenuItem({ Text(str(R.string.start_mix)) }, { menu = false; startMix(MixSeed(d.artist.id, d.artist.name, d.artist.name)) }, leadingIcon = { Icon(Icons.Rounded.AllInclusive, null) })
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { bar() }
        }
    }
}

/**
 * Álbum (tablero RDAlbum): portada a sangre, título centrado, artista en primario, año · tipo ·
 * formato, Aleatorio · Play (píldora) · Mix · Descargar, y las canciones con la que suena marcada.
 */
@Composable
fun RdAlbum(vm: AlbumViewModel, onBack: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String) -> Unit, bar: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val repo = LocalMusic.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val startMix = rememberStartMix()
    var sheet by remember { mutableStateOf<Track?>(null) }
    val d = (vm.state as? Loadable.Ready)?.value
    val albumList = rememberLazyListState()
    var starred by remember(d?.album?.id) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(d?.album?.id) {
        val id = d?.album?.id ?: return@LaunchedEffect
        if (id.startsWith(SRV)) starred = suspendRunCatching { repo?.starred()?.albums?.any { it.id == id } }.getOrNull()
    }
    sheet?.let { t -> RdSongSheet(t, onDismiss = { sheet = null }, onArtist = onArtist, onAlbum = { if (it != d?.album?.id) onAlbum(it) }) }
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            when (val s = vm.state) {
                Loadable.Loading -> CenteredLoading()
                is Loadable.Failed -> ErrorMessage(s.message, onRetry = { vm.load() })
                is Loadable.Ready -> {
                    val a = s.value.album
                    val tracks = s.value.tracks
                    val fromServer = a.id.startsWith(SRV)
                    val wide = rdWide()
                    val playPill: @Composable () -> Unit = {
                        val source = remember { MutableInteractionSource() }
                        val scale by pressScale(source)
                        Surface(
                            onClick = { player.play(tracks) }, enabled = tracks.isNotEmpty(), interactionSource = source, shape = CircleShape, color = c.primary, contentColor = c.onPrimary,
                            modifier = Modifier.height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                        ) {
                            Row(Modifier.padding(horizontal = 30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(28.dp))
                                Text(str(R.string.play), style = rd(17, 700))
                            }
                        }
                    }
                    if (wide) RdBackdrop(a.cover, alpha = 0.35f)
                    LazyColumn(state = albumList, contentPadding = PaddingValues(bottom = rdBottomPadding()), modifier = Modifier.fillMaxSize()) {
                        // Tablet: portada a la izquierda y todo lo demás a su lado (Voxtrona en horizontal).
                        if (wide) item(key = "heroWide") {
                            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 32.dp, end = 32.dp, top = 72.dp, bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                                dev.jotnar.skald.ui.components.Cover(a.cover, Modifier.size(220.dp), RoundedCornerShape(20.dp), Icons.Rounded.Album)
                                Column(Modifier.padding(start = 28.dp).weight(1f)) {
                                    Text(a.title, style = rd(36, 750, 42.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(a.artist, style = rd(18, 600), color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = a.artistId != null) { a.artistId?.let(onArtist) })
                                    val format = tracks.firstNotNullOfOrNull { it.format }?.uppercase()
                                    Text(
                                        listOfNotNull(a.year?.toString(), songs(tracks.size), formatLong((tracks.sumOf { it.durationMs } / 1000).toInt()), format).joinToString(" · "),
                                        style = rd(14), color = c.onv, modifier = Modifier.padding(top = 6.dp),
                                    )
                                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        playPill()
                                        RdIconButton(Icons.Rounded.Shuffle, str(R.string.shuffle), { player.play(tracks, shuffled = true) }, size = 56.dp, bg = c.s2, enabled = tracks.isNotEmpty())
                                        if (fromServer) RdIconButton(Icons.Rounded.AllInclusive, str(R.string.start_mix), { startMix(MixSeed(a.id, a.title, a.artist)) }, size = 56.dp, bg = c.s2)
                                        if (fromServer) AlbumDownload(s.value)
                                    }
                                }
                            }
                        }
                        if (!wide) item(key = "hero") {
                            Box(Modifier.fillMaxWidth()) {
                                RdHeroImage(a.cover, 412.dp, 230.dp, Modifier.aspectRatio(1f), placeholder = Icons.Rounded.Album)
                                Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).offset(y = 46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(a.title, style = rd(30, 750, 36.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                    Text(a.artist, style = rd(16, 600), color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = a.artistId != null) { a.artistId?.let(onArtist) })
                                    val format = tracks.firstNotNullOfOrNull { it.format }?.uppercase()
                                    Text(listOfNotNull(a.year?.toString(), str(R.string.album), format).joinToString(" · "), style = rd(14), color = c.onv, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                        }
                        if (!wide) item(key = "actions") {
                            Row(Modifier.fillMaxWidth().padding(top = 66.dp), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                                RdIconButton(Icons.Rounded.Shuffle, str(R.string.shuffle), { player.play(tracks, shuffled = true) }, size = 56.dp, bg = c.s2, enabled = tracks.isNotEmpty())
                                playPill()
                                if (fromServer) RdIconButton(Icons.Rounded.AllInclusive, str(R.string.start_mix), { startMix(MixSeed(a.id, a.title, a.artist)) }, size = 56.dp, bg = c.s2)
                                if (fromServer) AlbumDownload(s.value)
                            }
                        }
                        vm.facts?.let { f -> item(key = "about") { RdAlbumAbout(f, wide) } }
                        if (!wide) item(key = "count") {
                            Text(
                                listOf(songs(tracks.size), formatLong((tracks.sumOf { it.durationMs } / 1000).toInt())).joinToString(" · "),
                                style = rd(14, 600), color = c.onv, modifier = Modifier.padding(start = 24.dp, top = 24.dp, bottom = 6.dp),
                            )
                        }
                        val discs = tracks.mapNotNull { it.disc }.distinct().size > 1
                        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
                            if (discs && (i == 0 || tracks[i - 1].disc != t.disc)) Text(str(R.string.disc, t.disc), style = rd(13, 650), color = c.primary, modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp))
                            AlbumTrackRow(t, i, player.current?.id == t.id, player.isPlaying, Modifier.rdEnter(i), onClick = { player.play(tracks, i) }, onMore = { sheet = t })
                        }
                    }
                    // El texto llega arriba enseguida en tablet (portada al lado) y tras casi toda la foto en el teléfono.
                    RdStatusScrim(albumList, if (wide) 48.dp else 300.dp)
                }
            }
            Row(Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RdScrimButton(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back), onBack)
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                val on = starred
                if (d != null && d.album.id.startsWith(SRV)) RdScrimButton(if (on == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on == true) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites), {
                    val next = on != true
                    starred = next
                    scope.launch { suspendRunCatching { repo?.setAlbumStarred(d.album.id, next) }.onFailure { starred = !next; Toast.makeText(context, str(R.string.couldnt_update_favourites), Toast.LENGTH_SHORT).show() } }
                })
                Box {
                    var menu by remember { mutableStateOf(false) }
                    RdScrimButton(Icons.Rounded.MoreVert, str(R.string.more), { menu = true })
                    DropdownMenu(menu, { menu = false }) {
                        if (d != null) {
                            DropdownMenuItem({ Text(str(R.string.play_next)) }, { menu = false; player.playNext(d.tracks); Toast.makeText(context, str(R.string.playing_next), Toast.LENGTH_SHORT).show() }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) })
                            DropdownMenuItem({ Text(str(R.string.add_to_queue)) }, { menu = false; player.addToQueue(d.tracks); Toast.makeText(context, str(R.string.added_to_queue), Toast.LENGTH_SHORT).show() }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) })
                            d.album.artistId?.let { id -> DropdownMenuItem({ Text(str(R.string.go_to_artist)) }, { menu = false; onArtist(id) }, leadingIcon = { Icon(Icons.Rounded.Person, null) }) }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { bar() }
        }
    }
}

@Composable
private fun AlbumDownload(d: AlbumDetail) {
    val c = MaterialTheme.colorScheme
    val downloads = LocalDownloads.current ?: return
    val group = Downloads.albumGroup(d.album.id)
    val state = rememberDownload(group)
    when {
        state == null -> RdIconButton(Icons.Rounded.Download, str(R.string.download_this_album), { downloads.downloadAlbum(d) }, size = 56.dp, bg = c.s2)
        state.complete -> RdIconButton(Icons.Rounded.DownloadDone, str(R.string.downloaded_remove_download), { downloads.remove(group) }, size = 56.dp, bg = c.secondaryContainer, fg = c.onSecondaryContainer)
        else -> Box(contentAlignment = Alignment.Center) {
            RdIconButton(Icons.Rounded.Download, str(R.string.cancel_download), { downloads.remove(group) }, size = 56.dp, bg = c.s2, fg = c.primary)
            androidx.compose.material3.CircularWavyProgressIndicator(progress = { state.progress }, modifier = Modifier.size(52.dp))
        }
    }
}

@Composable
private fun AlbumTrackRow(t: Track, i: Int, now: Boolean, playing: Boolean, modifier: Modifier, onClick: () -> Unit, onMore: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.padding(horizontal = 12.dp, vertical = 2.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
            .background(if (now) c.s2 else Color.Transparent).clickable(onClick = onClick).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            if (now) Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { EqualizerBars(c.primary, playing) }
            else Text("${t.trackNo ?: (i + 1)}", style = rd(15), color = c.onv)
        }
        Column(Modifier.weight(1f)) {
            Text(t.title, style = rd(16, 600), color = if (now) c.primary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${t.artist} · ${formatDuration(t.durationMs)}", style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RdIconButton(Icons.Rounded.MoreVert, str(R.string.more_options_for_2, t.title), onMore, size = 40.dp, fg = c.onv)
    }
}

/**
 * Menú de una canción (tablero RDSongSheet): hoja con la canción y su corazón, cuatro acciones
 * grandes y dos grupos (ir al artista / álbum / mix; temporizador, velocidad y detalles).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RdSongSheet(
    track: Track, onDismiss: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String) -> Unit,
    onSleep: (() -> Unit)? = null, onSpeed: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val repo = LocalMusic.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startMix = rememberStartMix()
    val fromServer = track.id.startsWith(SRV)
    var starred by remember(track.id) { mutableStateOf<Boolean?>(null) }
    var info by remember(track.id) { mutableStateOf<dev.jotnar.skald.data.music.SongInfo?>(null) }
    LaunchedEffect(track.id) { if (fromServer) { info = suspendRunCatching { repo?.songInfo(track.id) }.getOrNull(); starred = info?.starred } }
    var addTo by remember { mutableStateOf(false) }
    var rate by remember { mutableStateOf(false) }
    if (addTo) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(listOf(track.id)) { addTo = false; onDismiss() }
    info?.let { i ->
        if (rate) dev.jotnar.skald.ui.smart.RateDialog(track.title, i.rating, { rate = false }) { v ->
            rate = false
            scope.launch { suspendRunCatching { repo?.setRating(track.id, v) }.onFailure { Toast.makeText(context, str(R.string.couldnt_save_the_rating), Toast.LENGTH_SHORT).show() } }
        }
    }
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state, containerColor = c.s1, contentColor = c.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 18.dp).size(32.dp, 4.dp).clip(CircleShape).background(c.outline)) },
    ) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                dev.jotnar.skald.ui.components.Cover(track.cover, Modifier.size(56.dp), RoundedCornerShape(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = rd(17, 650), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artist, style = rd(14), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (fromServer) RdIconButton(if (starred == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (starred == true) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites), {
                    val next = starred != true
                    starred = next
                    scope.launch { suspendRunCatching { repo?.setStarred(track.id, next) }.onFailure { starred = !next; Toast.makeText(context, str(R.string.couldnt_update_favourites), Toast.LENGTH_SHORT).show() } }
                }, size = 48.dp, bg = c.s3, fg = c.primary, enabled = starred != null)
            }
            // Las cuatro acciones grandes entran primero (nota de movimiento 5).
            Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction(Icons.AutoMirrored.Rounded.PlaylistPlay, str(R.string.play_next), Modifier.weight(1f).rdEnter(0)) {
                    player.playNext(listOf(track)); Toast.makeText(context, str(R.string.playing_next), Toast.LENGTH_SHORT).show(); onDismiss()
                }
                BigAction(Icons.AutoMirrored.Rounded.QueueMusic, str(R.string.add_to_queue), Modifier.weight(1f).rdEnter(1)) {
                    player.addToQueue(listOf(track)); Toast.makeText(context, str(R.string.added_to_queue), Toast.LENGTH_SHORT).show(); onDismiss()
                }
                BigAction(Icons.AutoMirrored.Rounded.PlaylistAdd, str(R.string.add_to_playlist_2), Modifier.weight(1f).rdEnter(2), enabled = fromServer && repo != null) { addTo = true }
                val downloads = LocalDownloads.current
                BigAction(Icons.Rounded.Download, str(R.string.download_album), Modifier.weight(1f).rdEnter(3), enabled = fromServer && track.albumId != null && downloads != null) {
                    scope.launch {
                        val albumId = track.albumId ?: return@launch
                        val d = suspendRunCatching { repo?.album(albumId) }.getOrNull()
                        if (d != null && downloads != null) { downloads.downloadAlbum(d); Toast.makeText(context, str(R.string.downloading_the_album), Toast.LENGTH_SHORT).show() }
                        else Toast.makeText(context, str(R.string.couldnt_reach_your_music_server), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                }
            }
            RdGroup(Modifier.padding(top = 12.dp), radius = 20.dp) {
                track.artistId?.let { id -> Item { SheetRow(Icons.Rounded.Person, str(R.string.go_to_artist)) { onDismiss(); onArtist(id) } } }
                track.albumId?.let { id -> Item { SheetRow(Icons.Rounded.Album, str(R.string.go_to_album)) { onDismiss(); onAlbum(id) } } }
                if (canMix(track.id)) Item { SheetRow(Icons.Rounded.AllInclusive, str(R.string.start_mix_from_this_song)) { onDismiss(); startMix(MixSeed(track.id, track.title, track.artist, first = track)) } }
            }
            RdGroup(Modifier.padding(top = 12.dp), radius = 20.dp) {
                if (onSleep != null) Item { SheetRow(Icons.Rounded.Bedtime, str(R.string.sleep_timer_2)) { onDismiss(); onSleep() } }
                if (onSpeed != null) Item { SheetRow(Icons.Rounded.Speed, str(R.string.speed_pitch)) { onDismiss(); onSpeed() } }
                if (fromServer && repo != null) Item { SheetRow(Icons.Rounded.StarBorder, str(R.string.rate_3) + (info?.rating?.takeIf { it > 0 }?.let { " · " + dev.jotnar.skald.ui.smart.starsLabel(it) } ?: "")) { rate = true } }
                val details = listOfNotNull(
                    (info?.format ?: track.format)?.uppercase()?.let { f ->
                        val depth = info?.bitDepth; val rate2 = info?.sampleRate
                        if (depth != null && rate2 != null) "$f $depth/${rate2 / 1000}" else f
                    },
                    info?.bitRate?.let { "$it kbps" },
                )
                Item { SheetRow(Icons.Rounded.Info, (listOf(str(R.string.details)) + details).joinToString(" · ")) {} }
            }
        }
    }
}

@Composable
private fun BigAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onClick, enabled = enabled, interactionSource = source, shape = RoundedCornerShape(20.dp), color = c.s3,
        contentColor = if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.38f),
        modifier = modifier.height(84.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Column(Modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
            Icon(icon, null, Modifier.size(24.dp))
            Text(label, style = rd(12, 600, 14.sp), textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClick = onClick).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = c.onv)
        Text(label, style = rd(16, 550), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


/** "About this album", como en las apps de streaming: el dato curioso arriba y la introducción de Wikipedia, que se abre al tocar. */
@Composable
private fun RdAlbumAbout(f: dev.jotnar.skald.data.music.AlbumFacts, wide: Boolean) {
    val c = MaterialTheme.colorScheme
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    var open by remember(f) { mutableStateOf(false) }
    val canOpen = f.about.isNotBlank()
    Surface(
        onClick = { open = !open }, enabled = canOpen, shape = RoundedCornerShape(24.dp), color = c.s2, contentColor = c.onSurface,
        modifier = Modifier.padding(horizontal = if (wide) 32.dp else 20.dp).padding(top = if (wide) 0.dp else 22.dp, bottom = 4.dp)
            .widthIn(max = 760.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lightbulb, null, Modifier.size(18.dp), tint = c.primary)
                Text(if (f.fact.isNotBlank()) str(R.string.did_you_know) else str(R.string.about_this_album), style = rd(13, 650), color = c.primary)
            }
            if (f.fact.isNotBlank()) Text(f.fact, style = rd(16, 600, 22.sp), modifier = Modifier.padding(top = 8.dp))
            if (canOpen) Text(
                f.about, style = rd(14, line = 20.sp), color = c.onv,
                maxLines = if (open) Int.MAX_VALUE else if (f.fact.isBlank()) 4 else 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = if (f.fact.isNotBlank()) 10.dp else 8.dp),
            )
            if (open && f.url.isNotBlank()) Text(
                str(R.string.read_more_on_wikipedia), style = rd(14, 650), color = c.primary,
                modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp)).clickable { suspendRunCatching { uri.openUri(f.url) } }.padding(vertical = 4.dp),
            )
        }
    }
}
