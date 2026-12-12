package dev.jotnar.skald.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * Tema de Skald: Material 3 Expressive con los colores de la marca y movimiento "expressive"
 * (resortes con rebote: fast 0.6/800, default 0.8/380, slow 0.8/200).
 * El reproductor sustituirá estos colores por los de la portada (fase de reproducción).
 */
@Composable
fun SkaldTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSkaldColors provides if (dark) SkaldExtraDark else SkaldExtraLight) {
        MaterialExpressiveTheme(
            colorScheme = if (dark) SkaldDark else SkaldLight,
            motionScheme = MotionScheme.expressive(),
            typography = SkaldTypography,
            content = content,
        )
    }
}
