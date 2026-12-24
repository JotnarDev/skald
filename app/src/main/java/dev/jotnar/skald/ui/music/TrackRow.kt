package dev.jotnar.skald.ui.music

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.material.icons.rounded.StarBorder
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.jotnar.skald.ui.player.LocalPlayer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.ui.components.Cover

/** Fila de canción. [leading] = número de pista o portada. La que suena se resalta con barras animadas. */
@Composable
fun TrackRow(
    track: Track, playing: Boolean, isPlayingNow: Boolean, showCover: Boolean, onClick: () -> Unit, number: Int? = track.trackNo,
    onAlbum: ((String) -> Unit)? = null, onArtist: ((String) -> Unit)? = null,
    /** Playlists guardadas sin conexión: true descargada (✓), false pendiente; null sin marca. */
    offline: Boolean? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            Box(Modifier.size(if (showCover) 48.dp else 32.dp), contentAlignment = Alignment.Center) {
                when {
                    playing -> EqualizerBars(accent, animate = isPlayingNow)
                    showCover -> Cover(track.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp))
                    else -> Text(number?.toString() ?: "–", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        supportingContent = { Text(if (showCover) "${track.artist} · ${track.album}" else track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (offline) {
                    true -> Icon(Icons.Rounded.DownloadDone, contentDescription = str(R.string.downloaded), tint = accent, modifier = Modifier.padding(end = 8.dp).size(20.dp))
                    false -> androidx.compose.material3.CircularProgressIndicator(
                        Modifier.padding(end = 8.dp).size(18.dp).semantics { contentDescription = str(R.string.waiting_to_download) }, strokeWidth = 2.dp,
                    )
                    null -> {}
                }
                Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodySmall)
                TrackMenu(track, onAlbum, onArtist)
            }
        },
    ) {
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (playing) accent else MaterialTheme.colorScheme.onSurface)
    }
}

/** ⋮ de una canción: reproducir después, añadir a la cola, ir al álbum o al artista. */
@Composable
fun TrackMenu(track: Track, onAlbum: ((String) -> Unit)?, onArtist: ((String) -> Unit)?) {
    val player = LocalPlayer.current
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf(false) }
    if (addTo) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(listOf(track.id)) { addTo = false }
    val repo = dev.jotnar.skald.ui.playlists.LocalMusic.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var rateFrom by remember { mutableStateOf<Int?>(null) }
    rateFrom?.let { current ->
        dev.jotnar.skald.ui.smart.RateDialog(track.title, current, { rateFrom = null }) { v ->
            rateFrom = null
            scope.launch {
                suspendRunCatching { repo?.setRating(track.id, v) }
                    .onSuccess { Toast.makeText(context, if (v == 0) str(R.string.rating_cleared) else str(R.string.rated) + dev.jotnar.skald.ui.smart.starsLabel(v), Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, str(R.string.couldnt_save_the_rating), Toast.LENGTH_SHORT).show() }
            }
        }
    }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more_options_for, track.title)) }
        val startMix = rememberStartMix()
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (canMix(track.id)) DropdownMenuItem(
                text = { Text(str(R.string.start_mix), color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Radio, null, tint = MaterialTheme.colorScheme.primary) },
                onClick = { open = false; startMix(MixSeed(track.id, track.title, track.artist, first = track)) },
            )
            DropdownMenuItem(text = { Text(str(R.string.play_next)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) }, onClick = {
                open = false; player.playNext(listOf(track)); Toast.makeText(context, str(R.string.playing_next), Toast.LENGTH_SHORT).show()
            })
            DropdownMenuItem(text = { Text(str(R.string.add_to_queue)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) }, onClick = {
                open = false; player.addToQueue(listOf(track)); Toast.makeText(context, str(R.string.added_to_queue), Toast.LENGTH_SHORT).show()
            })
            if (dev.jotnar.skald.ui.playlists.canAddToPlaylist(listOf(track.id)) && dev.jotnar.skald.ui.playlists.LocalMusic.current != null)
                DropdownMenuItem(text = { Text(str(R.string.add_to_playlist)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = {
                    open = false; addTo = true
                })
            if (repo != null && !track.id.startsWith(dev.jotnar.skald.data.music.LOCAL)) DropdownMenuItem(text = { Text(str(R.string.rate)) }, leadingIcon = { Icon(Icons.Rounded.StarBorder, null) }, onClick = {
                open = false
                scope.launch { rateFrom = repo.songInfo(track.id)?.rating ?: run { Toast.makeText(context, str(R.string.couldnt_reach_your_music_server), Toast.LENGTH_SHORT).show(); null } }
            })
            if (onAlbum != null && track.albumId != null) DropdownMenuItem(text = { Text(str(R.string.go_to_album)) }, leadingIcon = { Icon(Icons.Rounded.Album, null) }, onClick = {
                open = false; onAlbum(track.albumId)
            })
            if (onArtist != null && track.artistId != null) DropdownMenuItem(text = { Text(str(R.string.go_to_artist)) }, leadingIcon = { Icon(Icons.Rounded.Person, null) }, onClick = {
                open = false; onArtist(track.artistId)
            })
        }
    }
}

/** Tres barras que suben y bajan mientras suena. */
@Composable
fun EqualizerBars(color: Color, animate: Boolean) {
    val t = rememberInfiniteTransition(label = "eq")
    val bars = listOf(380, 520, 440).map { d ->
        t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(d), RepeatMode.Reverse), label = "bar")
    }
    Canvas(Modifier.size(18.dp).width(18.dp)) {
        val w = size.width / 5
        bars.forEachIndexed { i, b ->
            val h = size.height * (if (animate) b.value else 0.35f)
            drawRoundRect(color, Offset(i * 2 * w, size.height - h), Size(w, h), CornerRadius(w / 2))
        }
    }
}

/**
 * Fila de canción del lienzo (artista, favoritos): portada 48 con radio 10, título 15/550 (en color
 * si suena), una línea debajo y ⋮. La que suena muestra las barras en lugar de la portada.
 */
@Composable
fun SongRow(track: Track, subtitle: String, playing: Boolean, isPlayingNow: Boolean, onClick: () -> Unit, onAlbum: ((String) -> Unit)? = null, onArtist: ((String) -> Unit)? = null, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Cover(track.cover, Modifier.size(48.dp), RoundedCornerShape(10.dp))
            if (playing) Box(Modifier.size(48.dp).background(c.surface.copy(alpha = 0.6f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                EqualizerBars(c.primary, animate = isPlayingNow)
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(track.title, fontFamily = dev.jotnar.skald.ui.theme.GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550),
                color = if (playing) c.primary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontFamily = dev.jotnar.skald.ui.theme.GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TrackMenu(track, onAlbum, onArtist)
    }
}
