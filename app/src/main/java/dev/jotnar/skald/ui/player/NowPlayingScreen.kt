package dev.jotnar.skald.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.CoverTheme

/**
 * Pantalla completa del reproductor de música: colores sacados de la portada, la portada "respira"
 * (se encoge al pausar), barra de progreso ondulada que se aplana en pausa, botón de play que cambia
 * de forma y acceso a la letra.
 */
@Composable
fun NowPlayingScreen(onClose: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String) -> Unit) {
    val player = LocalPlayer.current
    val now = player.current
    CoverTheme(now?.cover) {
        val c = MaterialTheme.colorScheme
        val m = MaterialTheme.motionScheme
        Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
            if (now == null) { onClose(); return@Surface }
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close") }
                    Text(
                        now.album, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp).clickable(enabled = now.albumId != null) { now.albumId?.let(onAlbum) },
                    )
                    Spacer(Modifier.size(48.dp))
                }
                Spacer(Modifier.weight(1f))
                val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.86f, m.slowSpatialSpec(), label = "cover")
                AnimatedContent(now.cover, transitionSpec = { (fadeIn(m.defaultEffectsSpec()) + scaleIn(m.defaultSpatialSpec(), 0.92f)) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "art") { url ->
                    Cover(
                        url,
                        Modifier.fillMaxWidth().aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.shadow(32.dp, RoundedCornerShape(36.dp)),
                        RoundedCornerShape(36.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                AnimatedContent(now, transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "meta", modifier = Modifier.fillMaxWidth()) { n ->
                    Column {
                        Text(n.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            n.artist, style = MaterialTheme.typography.titleMedium, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp).clickable(enabled = n.artistId != null) { n.artistId?.let(onArtist) },
                        )
                    }
                }
                SeekBar(Modifier.padding(top = 20.dp))
                Controls(Modifier.padding(vertical = 16.dp))
                Row(Modifier.fillMaxWidth().height(48.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    // Solo el servidor da letras por ahora (las .lrc del teléfono llegarán más adelante).
                    if (now.id.startsWith(dev.jotnar.skald.data.music.SRV)) TextButton(onClick = onLyrics) {
                        Icon(Icons.Rounded.Lyrics, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Lyrics")
                    }
                    SleepTimerButton(chapterEnd = null, spoken = false)
                    TextButton(onClick = onQueue) {
                        Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Queue")
                    }
                }
                player.error?.let { Text("Playback error: $it", color = c.error, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SeekBar(modifier: Modifier) {
    val player = LocalPlayer.current
    val position by player.rememberPosition(200)
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = player.durationMs
    val progress = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val amplitude by animateFloatAsState(if (player.isPlaying && dragging == null) 1f else 0f, MaterialTheme.motionScheme.slowEffectsSpec(), label = "amp")
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(32.dp)
                .pointerInput(duration) {
                    detectTapGestures { o -> if (duration > 0) player.seekTo((o.x / size.width * duration).toLong()) }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> dragging = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { dragging?.let { player.seekTo((it * duration).toLong()) }; dragging = null },
                        onDragCancel = { dragging = null },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
                },
            contentAlignment = Alignment.Center,
        ) {
            // La barra de Material solo vuelve a leer la amplitud cuando cambia el progreso: en pausa el
            // progreso no cambia y la onda seguía moviéndose. Al pausar se crea de nuevo (ya plana y quieta).
            val waving = player.isPlaying && dragging == null
            androidx.compose.runtime.key(waving) {
                LinearWavyProgressIndicator(
                    progress = { progress },
                    amplitude = { if (waving) amplitude else 0f },
                    wavelength = 36.dp,
                    waveSpeed = if (waving) 36.dp else 0.dp,
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(formatDuration(((dragging?.times(duration))?.toLong()) ?: position), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Controls(modifier: Modifier) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    // Expresivo: el botón grande es un círculo en pausa y un cuadrado redondeado mientras suena.
    val corner by animateDpAsState(if (player.isPlaying) 28.dp else 44.dp, m.fastSpatialSpec(), label = "corner")
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = player::toggleShuffle) {
            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (player.shuffle) c.primary else c.onSurfaceVariant)
        }
        FilledTonalIconButton(onClick = player::previous, modifier = Modifier.size(60.dp)) { Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", Modifier.size(30.dp)) }
        Surface(onClick = player::toggle, shape = RoundedCornerShape(corner), color = c.primary, contentColor = c.onPrimary, modifier = Modifier.size(width = 104.dp, height = 88.dp)) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(player.isPlaying, transitionSpec = { scaleIn(m.fastSpatialSpec()) + fadeIn() togetherWith fadeOut() }, label = "pp") { playing ->
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playing) "Pause" else "Play", Modifier.size(40.dp))
                }
            }
        }
        FilledTonalIconButton(onClick = player::next, enabled = player.hasNext, modifier = Modifier.size(60.dp)) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next", Modifier.size(30.dp)) }
        IconButton(onClick = player::cycleRepeat, colors = IconButtonDefaults.iconButtonColors()) {
            Icon(
                if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat",
                tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) c.primary else c.onSurfaceVariant,
            )
        }
    }
}
