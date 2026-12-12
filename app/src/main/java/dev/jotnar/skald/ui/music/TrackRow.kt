package dev.jotnar.skald.ui.music

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
fun TrackRow(track: Track, playing: Boolean, isPlayingNow: Boolean, showCover: Boolean, onClick: () -> Unit, number: Int? = track.trackNo) {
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
        trailingContent = { Text(formatDuration(track.durationMs), style = MaterialTheme.typography.bodySmall) },
    ) {
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (playing) accent else MaterialTheme.colorScheme.onSurface)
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
