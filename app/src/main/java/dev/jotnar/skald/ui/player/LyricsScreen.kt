package dev.jotnar.skald.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.Lyrics
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.theme.CoverTheme

/**
 * Letra sobre la portada desenfocada y oscurecida. Si está sincronizada, la línea actual se ilumina,
 * crece un poco y se mantiene centrada; tocar una línea salta a ese momento.
 */
@Composable
fun LyricsScreen(repo: MusicRepository, onClose: () -> Unit) {
    val player = LocalPlayer.current
    val now = player.current ?: run { onClose(); return }
    val lyrics by produceState<Result<Lyrics?>?>(null, now.id) { value = runCatching { repo.lyrics(now.id) } }
    CoverTheme(now.cover) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Cover(now.cover, Modifier.fillMaxSize().blur(80.dp).graphicsLayer { alpha = 0.55f; scaleX = 1.3f; scaleY = 1.3f })
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.padding(8.dp)) {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close", tint = Color.White) }
                    Column(Modifier.padding(start = 4.dp, top = 2.dp)) {
                        Text(now.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(now.artist, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1)
                    }
                }
                when (val r = lyrics) {
                    null -> CenteredLoading()
                    else -> {
                        val l = r.getOrNull()
                        if (l == null) ErrorMessage(if (r.isFailure) "Couldn't load the lyrics." else "No lyrics for this song.", onRetry = null)
                        else LyricLines(l)
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricLines(l: Lyrics) {
    val player = LocalPlayer.current
    val position by player.rememberPosition(150)
    val current by remember(l) { derivedStateOf { if (!l.synced) -1 else l.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= position + 250 } } }
    val list = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val half = with(LocalDensity.current) { (maxHeight / 2.6f).roundToPx() }
        LaunchedEffect(current) { if (current >= 0) list.animateScrollToItem(current, -half) }
        LazyColumn(state = list, contentPadding = PaddingValues(horizontal = 28.dp, vertical = maxHeight / 3), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(l.lines) { i, line ->
                val active = !l.synced || i == current
                val color by animateColorAsState(if (active) Color.White else Color.White.copy(alpha = 0.38f), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "c")
                val scale by animateFloatAsState(if (l.synced && i == current) 1.04f else 1f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "s")
                Text(
                    line.text.ifBlank { "♪" },
                    style = if (l.synced) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                    color = color,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                        .clickable(enabled = line.startMs != null) { line.startMs?.let(player::seekTo) },
                )
            }
        }
    }
}
