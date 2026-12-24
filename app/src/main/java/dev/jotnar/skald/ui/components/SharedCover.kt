@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package dev.jotnar.skald.ui.components

import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.navigation3.ui.LocalNavAnimatedContentScope

/** Solo dentro de la navegación y donde el reproductor se abre a pantalla completa; si no, null. */
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** La carátula de lo que suena: al abrir el reproductor crece desde el mini hasta la portada, y vuelve. */
@Composable
fun Modifier.sharedPlayerCover(): Modifier {
    val scope = LocalSharedScope.current ?: return this
    val visibility = LocalNavAnimatedContentScope.current
    return with(scope) {
        this@sharedPlayerCover.sharedBounds(
            rememberSharedContentState("player-cover"), visibility,
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
            // En tamaño pequeño queda redonda, como la del mini.
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
        )
    }
}
