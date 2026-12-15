package dev.jotnar.skald.ui.player

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import kotlin.math.PI
import kotlin.math.sin

// Piezas del reproductor según el lienzo "4 · Player" (aprobado) y el tablero Motion.

/** Rojo del corazón de favorita (igual en todas las paletas de portada). */
val FavoriteRed = Color(0xFFFFB4A9)

/** Cabecera: cerrar (flecha abajo), dos líneas centradas y acciones a la derecha. */
@Composable
fun PlayerHeader(
    caption: String, title: String, onClose: () -> Unit, modifier: Modifier = Modifier,
    /** En lugar del texto: el cambio Music | Book (fase 4). */
    center: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close player") }
        if (center != null) androidx.compose.foundation.layout.Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { center() }
        else Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(caption, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, maxLines = 1)
            Text(title, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Row(Modifier.width(48.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End, content = actions)
    }
}

/**
 * Barra de progreso ondulada: la onda (a la izquierda del cursor) fluye mientras suena y se aplana en
 * pausa; a la derecha, una línea recta. Al arrastrar, el cursor crece y la onda se aplana (Motion: Seek).
 * [onSeek] recibe la fracción 0..1 al soltar o tocar.
 */
@Composable
fun WaveSeek(
    progress: Float,
    playing: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.outlineVariant,
    onDrag: (Float?) -> Unit = {},
) {
    val m = MaterialTheme.motionScheme
    var drag by remember { mutableStateOf<Float?>(null) }
    val shown = (drag ?: progress).coerceIn(0f, 1f)
    val waving = playing && drag == null
    val amp by animateFloatAsState(if (waving) 1f else 0f, m.defaultSpatialSpec(), label = "amp")
    // Con el mando: la barra recibe el foco (marca más alta) y ◀ ▶ mueven un 2 %.
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val thumb by animateDpAsState(if (drag != null || focused) 28.dp else 20.dp, m.fastSpatialSpec(), label = "thumb")
    val phase = remember { Animatable(0f) }
    // La onda avanza una longitud cada 1,2 s solo mientras suena (en pausa no se redibuja).
    LaunchedEffect(waving) {
        while (waving) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(1200, easing = LinearEasing))
        }
    }
    Canvas(
        modifier.fillMaxWidth().height(32.dp)
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { onSeek((shown - 0.02f).coerceAtLeast(0f)); true }
                    Key.DirectionRight -> { onSeek((shown + 0.02f).coerceAtMost(1f)); true }
                    else -> false
                }
            }
            .focusable(interactionSource = source)
            .pointerInput(Unit) { detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f); onDrag(drag) },
                    onDragEnd = { drag?.let(onSeek); drag = null; onDrag(null) },
                    onDragCancel = { drag = null; onDrag(null) },
                ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f); onDrag(drag) }
            },
    ) {
        val mid = size.height / 2
        val stroke = 4.dp.toPx()
        val wave = 24.dp.toPx()          // longitud de onda
        val a = 3.5.dp.toPx() * amp       // amplitud
        val x = shown * size.width
        val waveEnd = (x - 4.dp.toPx()).coerceAtLeast(0f)
        if (waveEnd > 0f) {
            val path = Path()
            var px = 0f
            val shift = phase.value * 2 * wave
            path.moveTo(0f, mid + a * sin(2 * PI * shift / wave).toFloat())
            while (px < waveEnd) {
                px = (px + 2f).coerceAtMost(waveEnd)
                path.lineTo(px, mid + a * sin(2 * PI * (px + shift) / wave).toFloat())
            }
            drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        val lineStart = x + 8.dp.toPx()
        if (lineStart < size.width - stroke / 2) drawLine(track, Offset(lineStart, mid), Offset(size.width - stroke / 2, mid), stroke, StrokeCap.Round)
        val h = thumb.toPx()
        if (focused) drawCircle(color.copy(alpha = 0.25f), 18.dp.toPx(), Offset(x, mid))
        drawRoundRect(color, Offset(x - 2.dp.toPx(), mid - h / 2), Size(4.dp.toPx(), h), CornerRadius(2.dp.toPx()))
    }
}

/** Tiempos bajo la barra (12 sp). */
@Composable
fun SeekTimes(left: String, right: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(left, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = color)
        Spacer(Modifier.weight(1f))
        Text(right, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = color)
    }
}

/** Play/pausa grande: círculo en pausa y cuadrado redondeado mientras suena (Motion, resorte rápido). */
@Composable
fun PlayButton(playing: Boolean, onClick: () -> Unit, size: Dp = 100.dp, icon: Dp = 60.dp, container: Color = MaterialTheme.colorScheme.primary, content: Color = MaterialTheme.colorScheme.onPrimary) {
    val m = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    val corner by animateDpAsState(if (playing) size * 0.3f else size / 2, m.fastSpatialSpec(), label = "corner")
    Surface(
        onClick = onClick, shape = RoundedCornerShape(corner), color = container, contentColor = content, interactionSource = source,
        modifier = Modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(playing, transitionSpec = { (scaleIn(m.fastSpatialSpec(), 0.6f) + fadeIn(m.fastEffectsSpec())) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "pp") { p ->
                Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (p) "Pause" else "Play", Modifier.size(icon))
            }
        }
    }
}

/** Botón de salto sin fondo (anterior, siguiente, ±10/30 s), que se encoge al pulsar. */
@Composable
fun SkipButton(icon: ImageVector, description: String, onClick: () -> Unit, tint: Color, box: Dp = 64.dp, iconSize: Dp = 50.dp, enabled: Boolean = true) =
    SkipButton(description, onClick, tint, box, enabled) { Icon(icon, contentDescription = null, Modifier.size(iconSize)) }

/** Igual, con el icono que se quiera dentro (saltos con número, [SkipIcon]). */
@Composable
fun SkipButton(description: String, onClick: () -> Unit, tint: Color, box: Dp = 64.dp, enabled: Boolean = true, icon: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(box * 0.34f), color = Color.Transparent,
        contentColor = if (enabled) tint else tint.copy(alpha = 0.38f), interactionSource = source,
        modifier = Modifier.size(box).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(Modifier.semantics { contentDescription = description }, contentAlignment = Alignment.Center) { icon() }
    }
}

/** Acción de la fila inferior: píldora de 56 × 40 con icono (o texto) y su nombre debajo. */
@Composable
fun ActionPill(label: String, onClick: () -> Unit, color: Color, container: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        modifier.width(72.dp).clickable(interactionSource = source, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            onClick = onClick, shape = RoundedCornerShape(20.dp), color = container, contentColor = color, interactionSource = source,
            modifier = Modifier.size(56.dp, 40.dp).graphicsLayer { scaleX = scale; scaleY = scale },
        ) { Box(contentAlignment = Alignment.Center) { content() } }
        AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "pill") {
            Text(it, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = color, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
