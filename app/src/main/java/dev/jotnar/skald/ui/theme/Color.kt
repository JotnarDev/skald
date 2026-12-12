package dev.jotnar.skald.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Paleta de la marca (brand/README.md): música = índigo (primary), audiolibros = ámbar (tertiary),
// podcasts = verde azulado (color extra). Sin degradados.

val SkaldDark = darkColorScheme(
    primary = Color(0xFFB9C3FF), onPrimary = Color(0xFF1F2C61),
    primaryContainer = Color(0xFF364379), onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFC2C5DD), onSecondary = Color(0xFF2B2F42),
    secondaryContainer = Color(0xFF414659), onSecondaryContainer = Color(0xFFDEE1F9),
    tertiary = Color(0xFFF5BD6F), onTertiary = Color(0xFF3F2D00),
    tertiaryContainer = Color(0xFF5C4300), onTertiaryContainer = Color(0xFFFFDEA8),
    background = Color(0xFF121318), onBackground = Color(0xFFE3E1E9),
    surface = Color(0xFF121318), onSurface = Color(0xFFE3E1E9),
    surfaceVariant = Color(0xFF45464F), onSurfaceVariant = Color(0xFFC6C5D0),
    surfaceContainerLowest = Color(0xFF0D0E13), surfaceContainerLow = Color(0xFF1A1B21),
    surfaceContainer = Color(0xFF1E1F25), surfaceContainerHigh = Color(0xFF292A2F),
    surfaceContainerHighest = Color(0xFF34343A),
    outline = Color(0xFF90909A), outlineVariant = Color(0xFF45464F),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
)

val SkaldLight = lightColorScheme(
    primary = Color(0xFF4355B9), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEE0FF), onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF5A5D72), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDFE1F9), onSecondaryContainer = Color(0xFF171B2C),
    tertiary = Color(0xFF7C5800), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDEA8), onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFFBF8FF), onBackground = Color(0xFF1B1B21),
    surface = Color(0xFFFBF8FF), onSurface = Color(0xFF1B1B21),
    surfaceVariant = Color(0xFFE3E1EC), onSurfaceVariant = Color(0xFF46464F),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF5F2FA),
    surfaceContainer = Color(0xFFEFEDF4), surfaceContainerHigh = Color(0xFFE9E7EF),
    surfaceContainerHighest = Color(0xFFE4E1E9),
    outline = Color(0xFF767680), outlineVariant = Color(0xFFC6C5D0),
)

/** Colores fuera del esquema M3: podcasts y estados. */
@Immutable
data class SkaldExtraColors(
    val podcast: Color, val onPodcast: Color,
    val podcastContainer: Color, val onPodcastContainer: Color,
    val success: Color,
    /** Música del teléfono (configuración inicial). */
    val phoneContainer: Color, val onPhoneContainer: Color,
)

val SkaldExtraDark = SkaldExtraColors(
    Color(0xFF82D5C8), Color(0xFF00382F), Color(0xFF005048), Color(0xFFA0F2E4), Color(0xFF9ED8A6),
    Color(0xFF3A3F55), Color(0xFFC2C5DD),
)
val SkaldExtraLight = SkaldExtraColors(
    Color(0xFF006A60), Color(0xFFFFFFFF), Color(0xFF9EF2E4), Color(0xFF00201C), Color(0xFF2E6A3A),
    Color(0xFFDDE1F9), Color(0xFF2B3042),
)

val LocalSkaldColors = staticCompositionLocalOf { SkaldExtraDark }
