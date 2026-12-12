package dev.jotnar.skald.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.ui.books.spokenDuration
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.SpokenTheme

val SPEEDS = listOf(0.8f, 1f, 1.1f, 1.2f, 1.3f, 1.5f, 1.75f, 2f, 2.5f, 3f)

fun speedLabel(s: Float) = (if (s % 1f == 0f) "%.1f" else "%s").format(if (s % 1f == 0f) s else s.toString().trimEnd('0')) + "×"

/**
 * Reproductor de audio hablado (ámbar para libros, verde azulado para podcasts): la barra ondulada
 * sigue al capítulo actual, debajo el tiempo que queda del libro, saltos de 10/30 s, capítulo
 * anterior/siguiente, velocidad y lista de capítulos.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpokenPlayer(chapters: List<Chapter>, onClose: () -> Unit, onChapters: () -> Unit, onSpeed: (Float) -> Unit) {
    val player = LocalPlayer.current
    val now = player.current ?: run { onClose(); return }
    SpokenTheme(podcast = now.isPodcast) {
        val c = MaterialTheme.colorScheme
        val m = MaterialTheme.motionScheme
        val pos by player.rememberGlobalSec(250)
        val total = now.totalSec.takeIf { it > 0 } ?: (player.durationMs / 1000.0)
        val chapterIndex = chapters.indexOfLast { it.startSec <= pos + 0.5 }
        val chapter = chapters.getOrNull(chapterIndex)
        val segStart = chapter?.startSec ?: 0.0
        val segEnd = chapter?.endSec ?: total
        var showSpeed by remember { mutableStateOf(false) }

        Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close") }
                    Text(if (now.isPodcast) "Podcast" else "Audiobook", style = MaterialTheme.typography.labelLarge, color = c.primary, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    if (chapters.isNotEmpty()) IconButton(onClick = onChapters) { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Chapters") }
                }
                Spacer(Modifier.weight(1f))
                val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.88f, m.slowSpatialSpec(), label = "cover")
                Cover(now.cover, Modifier.fillMaxWidth(0.86f).aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.shadow(28.dp, RoundedCornerShape(32.dp)), RoundedCornerShape(32.dp))
                Spacer(Modifier.weight(1f))
                Text(now.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                Text(now.artist, style = MaterialTheme.typography.titleMedium, color = c.primary, maxLines = 1, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
                AnimatedContent(chapter, transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "ch", modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { ch ->
                    if (ch != null) Text("${ch.title} · ${chapterIndex + 1} of ${chapters.size}", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                // Progreso del capítulo (o del episodio entero si no hay capítulos).
                val fraction = if (segEnd > segStart) ((pos - segStart) / (segEnd - segStart)).toFloat().coerceIn(0f, 1f) else 0f
                val amplitude by animateFloatAsState(if (player.isPlaying) 1f else 0f, m.slowEffectsSpec(), label = "amp")
                Box(
                    Modifier.fillMaxWidth().height(32.dp).padding(top = 8.dp).pointerInput(segStart, segEnd) {
                        detectTapGestures { o -> player.seekGlobal(segStart + (o.x / size.width) * (segEnd - segStart)) }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    // Al pausar se crea de nuevo, plana y quieta (ver NowPlayingScreen).
                    val waving = player.isPlaying
                    androidx.compose.runtime.key(waving) {
                        LinearWavyProgressIndicator(progress = { fraction }, amplitude = { if (waving) amplitude else 0f }, wavelength = 36.dp,
                            waveSpeed = if (waving) 36.dp else 0.dp, modifier = Modifier.fillMaxWidth().height(14.dp))
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(formatDuration(((pos - segStart) * 1000).toLong().coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Text("-" + formatDuration(((segEnd - pos) * 1000).toLong().coerceAtLeast(0)), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
                }
                if (total > 0) Text(
                    "${spokenDuration((total - pos).coerceAtLeast(0.0))} left" + (if (player.speed != 1f) " at ${speedLabel(player.speed)}" else "") + " · ${((pos / total) * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                )

                val corner by animateDpAsState(if (player.isPlaying) 28.dp else 44.dp, m.fastSpatialSpec(), label = "corner")
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { chapters.getOrNull(if (pos - segStart > 3) chapterIndex else chapterIndex - 1)?.let { player.seekGlobal(it.startSec) } ?: player.seekGlobal(0.0) }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous chapter")
                    }
                    FilledTonalIconButton(onClick = { player.skip(-10) }, modifier = Modifier.size(60.dp)) { Icon(Icons.Rounded.Replay10, contentDescription = "Back 10 seconds", Modifier.size(30.dp)) }
                    Surface(onClick = player::toggle, shape = RoundedCornerShape(corner), color = c.primary, contentColor = c.onPrimary, modifier = Modifier.size(width = 104.dp, height = 88.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(player.isPlaying, transitionSpec = { scaleIn(m.fastSpatialSpec()) + fadeIn() togetherWith fadeOut() }, label = "pp") { playing ->
                                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (playing) "Pause" else "Play", Modifier.size(40.dp))
                            }
                        }
                    }
                    FilledTonalIconButton(onClick = { player.skip(30) }, modifier = Modifier.size(60.dp)) { Icon(Icons.Rounded.Forward30, contentDescription = "Forward 30 seconds", Modifier.size(30.dp)) }
                    IconButton(onClick = { chapters.getOrNull(chapterIndex + 1)?.let { player.seekGlobal(it.startSec) } }, enabled = chapterIndex + 1 < chapters.size) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next chapter")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = { showSpeed = true }) {
                        Icon(Icons.Rounded.Speed, contentDescription = null); Spacer(Modifier.size(8.dp)); Text("Speed ${speedLabel(player.speed)}")
                    }
                    SleepTimerButton(chapterEnd = chapter?.endSec, spoken = true)
                }
                player.error?.let { Text("Playback error: $it", color = c.error, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (showSpeed) ModalBottomSheet(onDismissRequest = { showSpeed = false }) {
            Text("Playback speed", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            FlowRow(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SPEEDS.forEach { s ->
                    FilterChip(selected = player.speed == s, onClick = { onSpeed(s); showSpeed = false }, label = { Text(speedLabel(s)) })
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
