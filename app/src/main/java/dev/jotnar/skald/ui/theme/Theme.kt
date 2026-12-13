package dev.jotnar.skald.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ColorScheme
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

/** Ajuste "Pure black": fondos negros (pantallas OLED) en tema oscuro. */
val LocalPureBlack = staticCompositionLocalOf { false }

/**
 * Fondos en negro puro y contenedores casi negros; los acentos (primario, contenedores de color)
 * no cambian, así que los colores de la portada siguen viéndose.
 */
fun ColorScheme.pureBlack(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black, surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0A0A0C),
    surfaceContainer = Color(0xFF121214), surfaceContainerHigh = Color(0xFF1A1A1E),
    surfaceContainerHighest = Color(0xFF232327), surfaceBright = Color(0xFF2A2A2F),
)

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
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // Los colores del fondo de pantalla solo existen desde Android 12; antes (teles) se usan los de Skald.
    val canWallpaper = wallpaper && android.os.Build.VERSION.SDK_INT >= 31
    val scheme = when {
        canWallpaper && dark -> dynamicDarkColorScheme(context)
        canWallpaper -> dynamicLightColorScheme(context)
        dark -> SkaldDark
        else -> SkaldLight
    }.let { if (dark && pureBlack) it.pureBlack() else it }
    CompositionLocalProvider(
        LocalSkaldColors provides if (dark) SkaldExtraDark else SkaldExtraLight,
        LocalCoverColors provides coverColors,
        LocalPureBlack provides (dark && pureBlack),
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = SkaldTypography,
            content = content,
        )
    }
}
