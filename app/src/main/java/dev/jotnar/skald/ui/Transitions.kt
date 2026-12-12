package dev.jotnar.skald.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntryDecorator

/**
 * Transiciones entre pantallas: el movimiento de iOS (pantalla que entra entera desde la derecha,
 * la de debajo se aparta un poco y se oscurece; hojas que suben) con muelles sin rebote, para que
 * se sientan físicas pero serias. Los colores, formas y el resto del movimiento siguen siendo Material.
 */
object Motion {
    /** Críticamente amortiguado: sin rebote, ~450 ms. Sirve también para el gesto atrás (se puede "rebobinar"). */
    private const val STIFFNESS = 380f
    val slide = spring(Spring.DampingRatioNoBouncy, STIFFNESS, IntOffset.VisibilityThreshold)
    val slideF = spring(Spring.DampingRatioNoBouncy, STIFFNESS, 0.001f)
    /** Las hojas (reproductor, cola…) suben algo más rápido que lo que se empuja de lado. */
    val sheet = spring(Spring.DampingRatioNoBouncy, 420f, IntOffset.VisibilityThreshold)
    val sheetF = spring(Spring.DampingRatioNoBouncy, 420f, 0.001f)
    /** Cuánto se aparta la pantalla de debajo (fracción del ancho). */
    const val PARALLAX = 0.28f
    const val BEHIND_SCALE = 0.94f
}

fun AnimatedContentTransitionScope<*>.push(): ContentTransform =
    (slideInHorizontally(Motion.slide) { it } togetherWith slideOutHorizontally(Motion.slide) { -(it * Motion.PARALLAX).toInt() })
        .apply { targetContentZIndex = 1f }

fun AnimatedContentTransitionScope<*>.pop(): ContentTransform =
    (slideInHorizontally(Motion.slide) { -(it * Motion.PARALLAX).toInt() } togetherWith slideOutHorizontally(Motion.slide) { it })
        .apply { targetContentZIndex = -1f }

fun AnimatedContentTransitionScope<*>.sheetUp(): ContentTransform =
    (slideInVertically(Motion.sheet) { it } togetherWith scaleOut(Motion.sheetF, targetScale = Motion.BEHIND_SCALE))
        .apply { targetContentZIndex = 1f }

fun AnimatedContentTransitionScope<*>.sheetDown(): ContentTransform =
    (scaleIn(Motion.sheetF, initialScale = Motion.BEHIND_SCALE) togetherWith slideOutVertically(Motion.sheet) { it })
        .apply { targetContentZIndex = -1f }

/** Pestañas de abajo: "fade through" de Material (sale rápido, entra con un leve zoom), sin solaparse. */
fun AnimatedContentTransitionScope<*>.fadeThrough(): ContentTransform =
    (fadeIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing)) +
        scaleIn(tween(210, delayMillis = 90, easing = LinearOutSlowInEasing), initialScale = 0.94f)) togetherWith
        fadeOut(tween(90, easing = FastOutLinearInEasing))

/**
 * Profundidad: cada pantalla mira dónde está colocada. Si está desplazada a la derecha (entrando o
 * saliendo de lado) oscurece lo que tiene a su izquierda y dibuja una sombra en el borde; si está
 * desplazada hacia abajo (una hoja) oscurece lo de arriba y redondea sus esquinas superiores.
 * Depende solo de la posición, así que funciona igual al abrir, al volver y con el gesto atrás.
 */
fun <T : Any> depthDecorator(): NavEntryDecorator<T> = NavEntryDecorator(decorate = { entry -> Depth { entry.Content() } })

@Composable
private fun Depth(content: @Composable () -> Unit) {
    var pos by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .onPlaced { pos = it.positionInRoot() }
            .drawBehind {
                val w = size.width; val h = size.height
                if (pos.x > 0.5f && pos.x < w) {
                    val f = 1f - pos.x / w
                    drawRect(Color.Black.copy(alpha = 0.22f * f), topLeft = Offset(-w, 0f), size = size)
                    val edge = 18.dp.toPx()
                    drawRect(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.16f)), startX = -edge, endX = 0f),
                        topLeft = Offset(-edge, 0f), size = Size(edge, h),
                    )
                }
                if (pos.y > 0.5f && pos.y < h) {
                    val f = 1f - pos.y / h
                    drawRect(Color.Black.copy(alpha = 0.38f * f), topLeft = Offset(0f, -h), size = size)
                }
            }
            .graphicsLayer {
                val moving = pos.y > 0.5f
                clip = moving
                shape = if (moving) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else androidx.compose.ui.graphics.RectangleShape
            },
    ) { content() }
}

