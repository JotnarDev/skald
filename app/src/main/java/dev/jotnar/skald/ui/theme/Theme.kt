package dev.jotnar.skald.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext

/** Ajuste "colores de la portada en el reproductor". */
val LocalCoverColors = staticCompositionLocalOf { true }

/**
 * Tema de Skald: Material 3 Expressive con los colores de la marca y movimiento "expressive"
 * (resortes con rebote: fast 0.6/800, default 0.8/380, slow 0.8/200).
 * Con [wallpaper] usa los colores del fondo de pantalla (Material You). El reproductor toma los de la
 * portada salvo que [coverColors] esté apagado.
 */
@Composable
fun SkaldTheme(
    dark: Boolean = isSystemInDarkTheme(),
    wallpaper: Boolean = false,
    coverColors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = when {
        wallpaper && dark -> dynamicDarkColorScheme(context)
        wallpaper -> dynamicLightColorScheme(context)
        dark -> SkaldDark
        else -> SkaldLight
    }
    CompositionLocalProvider(
        LocalSkaldColors provides if (dark) SkaldExtraDark else SkaldExtraLight,
        LocalCoverColors provides coverColors,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = SkaldTypography,
            content = content,
        )
    }
}
