package dev.jotnar.skald.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.theme.GoogleSans
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.theme.CoverTheme

/** Barra flotante con lo que suena; entra desde abajo la primera vez y se tiñe con la portada. */
@Composable
fun MiniPlayer(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val now = player.current
    AnimatedVisibility(
        visible = now != null,
        enter = slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier,
    ) {
        if (now == null) return@AnimatedVisibility
        CoverTheme(now.cover) {
            val position by player.rememberPosition(500)
            val global by player.rememberGlobalSec(1000)
            val c = MaterialTheme.colorScheme
            val source = remember { MutableInteractionSource() }
            val scale by dev.jotnar.skald.ui.setup.pressScale(source)
            Surface(
                onClick = onOpen, interactionSource = source,
                color = c.surfaceContainerHighest, contentColor = c.onSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().height(64.dp)
                    .graphicsLayer { scaleX = scale; scaleY = scale },
            ) {
                Box {
                    Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(now.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp))
                        AnimatedContent(now, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "mini", modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) { n ->
                            Column {
                                Text(n.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(n.artist, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        // Pausa: cuadrado redondeado mientras suena, círculo en pausa (como el botón grande).
                        val corner by animateDpAsState(if (player.isPlaying) 16.dp else 24.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "miniPlay")
                        Surface(
                            onClick = player::toggle, shape = RoundedCornerShape(corner), color = c.primary, contentColor = c.onPrimary,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (player.isPlaying) "Pause" else "Play", modifier = Modifier.size(26.dp))
                            }
                        }
                        if (now.isSpoken) IconButton(onClick = { player.skip(30) }) { Icon(Icons.Rounded.Forward30, contentDescription = "Forward 30 seconds") }
                        else IconButton(onClick = player::next, enabled = player.hasNext) { Icon(Icons.Rounded.SkipNext, contentDescription = "Next") }
                    }
                    val progress = if (now.isSpoken && now.totalSec > 0) (global / now.totalSec).toFloat().coerceIn(0f, 1f)
                        else if (player.durationMs > 0) (position.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
                    val shown by animateFloatAsState(progress, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "miniProgress")
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(shown).height(3.dp).background(c.primary))
                }
            }
        }
    }
}
