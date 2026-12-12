package dev.jotnar.skald.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Valor 0→1 que arranca tras [delayMs] con el resorte [spec]. Para entradas escalonadas. */
@Composable
fun entrance(delayMs: Long, spec: FiniteAnimationSpec<Float>): Animatable<Float, *> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(delayMs); a.animateTo(1f, spec) }
    return a
}

/** Aparece subiendo [px] y con fundido, siguiendo [p] (0→1; puede pasarse de 1 por el rebote). */
fun Modifier.rise(p: Float, px: Float) = graphicsLayer {
    alpha = p.coerceIn(0f, 1f)
    translationY = (1f - p) * px
}
