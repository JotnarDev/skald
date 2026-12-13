package dev.jotnar.skald.ui.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.jotnar.skald.data.music.Album
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.theme.GoogleSans
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

private val CoverSize = 180.dp
private val ReflectionHeight = 56.dp

/**
 * Carrusel de álbumes al estilo Cover Flow del iPod: el del centro de frente y grande; los demás,
 * girados hacia él y apilados a los lados, con su reflejo debajo. Se arrastra con el dedo y se
 * detiene con un resorte en el álbum más cercano (con un "clic" háptico al pasar cada uno).
 * Tocar el del centro lo abre; tocar otro lo trae al centro.
 */
@Composable
fun CoverFlow(albums: List<Album>, onAlbum: (String) -> Unit, modifier: Modifier = Modifier) {
    if (albums.isEmpty()) return
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val pos = remember(albums) { Animatable(0f) }
    val last = (albums.size - 1).toFloat()
    val centerGap = with(density) { 118.dp.toPx() }   // del centro al primer vecino
    val sideStep = with(density) { 40.dp.toPx() }     // entre los apilados
    val current by remember { derivedStateOf { pos.value.roundToInt().coerceIn(0, albums.lastIndex) } }

    LaunchedEffect(albums) {
        snapshotFlow { current }.distinctUntilChanged().drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }
    }

    fun settle(target: Float) = scope.launch { pos.animateTo(target.roundToInt().coerceIn(0, albums.lastIndex).toFloat(), m.defaultSpatialSpec()) }

    val drag = rememberDraggableState { dx ->
        // Cerca del centro un dedo recorre un álbum en centerGap; más allá, avanza más rápido.
        scope.launch { pos.snapTo((pos.value - dx / centerGap * 1.2f).coerceIn(-0.3f, last + 0.3f)) }
    }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(CoverSize + ReflectionHeight + 8.dp).clipToBounds()
                .draggable(drag, Orientation.Horizontal, onDragStopped = { v ->
                    // La velocidad del gesto decide cuántos álbumes avanza.
                    settle(pos.value - v / centerGap * 0.35f)
                }),
            contentAlignment = Alignment.TopCenter,
        ) {
            albums.forEachIndexed { i, a ->
                val d = i - pos.value
                if (abs(d) > 7f) return@forEachIndexed // fuera de la pantalla
                val near = d.coerceIn(-1f, 1f)
                val x = if (abs(d) <= 1f) d * centerGap else sign(d) * (centerGap + (abs(d) - 1f) * sideStep)
                val scale = 1f - 0.18f * abs(near)
                Box(
                    Modifier.zIndex(-abs(d)).offset { IntOffset(x.roundToInt(), 0) }
                        .graphicsLayer {
                            rotationY = -near * 58f
                            scaleX = scale; scaleY = scale
                            cameraDistance = 10f * density.density
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.38f)
                        }
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (i == current && abs(d) < 0.1f) onAlbum(a.id) else settle(i.toFloat())
                        },
                ) {
                    Column {
                        Cover(a.cover, Modifier.size(CoverSize), RoundedCornerShape(12.dp))
                        // Reflejo: la portada invertida que se funde con el fondo.
                        Box(Modifier.padding(top = 4.dp).size(CoverSize, ReflectionHeight).clipToBounds()) {
                            Cover(a.cover, Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).size(CoverSize).graphicsLayer { scaleY = -1f }, RoundedCornerShape(12.dp))
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to c.surface.copy(alpha = 0.55f), 1f to c.surface)))
                        }
                    }
                    // Los de los lados se oscurecen un poco, como en el iPod.
                    Box(Modifier.size(CoverSize).background(c.surface.copy(alpha = 0.35f * abs(near) + 0.1f * (abs(d) - 1f).coerceIn(0f, 1f)), RoundedCornerShape(12.dp)))
                }
            }
        }
        val album = albums[current]
        AnimatedContent(album, transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "flowTitle") { al ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(al.title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight(600),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(
                    listOfNotNull(al.year?.toString(), al.songCount.takeIf { it > 0 }?.let { if (it == 1) "1 song" else "$it songs" }, "${current + 1} of ${albums.size}").joinToString(" · "),
                    fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, textAlign = TextAlign.Center,
                )
            }
        }
    }
}
