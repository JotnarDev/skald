package dev.jotnar.skald.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.ktx.themeColorOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Color dominante de una portada (cuantización de Material Color Utilities), o null. */
@Composable
fun rememberCoverSeed(url: String?): Color? {
    val context = LocalContext.current
    val seed by produceState<Color?>(null, url) {
        value = if (url == null) null else withContext(Dispatchers.Default) {
            val request = ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@withContext null
            result.image.toBitmap().asImageBitmap().themeColorOrNull()
        }
    }
    return seed
}

/**
 * Tema derivado de la portada (estilo "Vibrant" para que el reproductor tenga carácter). Los colores
 * se animan al cambiar de canción. Sin portada usa el tema de la app.
 */
@Composable
fun CoverTheme(url: String?, dark: Boolean = true, style: PaletteStyle = PaletteStyle.Vibrant, content: @Composable () -> Unit) {
    val seed = rememberCoverSeed(url.takeIf { LocalCoverColors.current })
    val base = MaterialTheme.colorScheme
    val target = seed?.let { dynamicColorScheme(seedColor = it, isDark = dark, style = style) }
        ?.let { if (dark && LocalPureBlack.current) it.pureBlack() else it } ?: base
    MaterialTheme(colorScheme = target.animated(MaterialTheme.motionScheme.slowEffectsSpec()), content = content)
}

@Composable
private fun ColorScheme.animated(spec: AnimationSpec<Color>): ColorScheme {
    @Composable fun a(c: Color) = animateColorAsState(c, spec, label = "cover").value
    return copy(
        primary = a(primary), onPrimary = a(onPrimary),
        primaryContainer = a(primaryContainer), onPrimaryContainer = a(onPrimaryContainer),
        secondaryContainer = a(secondaryContainer), onSecondaryContainer = a(onSecondaryContainer),
        secondary = a(secondary), onSecondary = a(onSecondary),
        tertiary = a(tertiary), tertiaryContainer = a(tertiaryContainer), onTertiaryContainer = a(onTertiaryContainer),
        onBackground = a(onBackground), surfaceDim = a(surfaceDim), surfaceBright = a(surfaceBright),
        surfaceContainerLowest = a(surfaceContainerLowest), outline = a(outline), surfaceVariant = a(surfaceVariant),
        background = a(background), surface = a(surface), onSurface = a(onSurface), onSurfaceVariant = a(onSurfaceVariant),
        surfaceContainerLow = a(surfaceContainerLow), surfaceContainer = a(surfaceContainer),
        surfaceContainerHigh = a(surfaceContainerHigh), surfaceContainerHighest = a(surfaceContainerHighest),
        outlineVariant = a(outlineVariant),
    )
}
