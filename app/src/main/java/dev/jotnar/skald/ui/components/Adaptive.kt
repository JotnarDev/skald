package dev.jotnar.skald.ui.components

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.getValue

/**
 * Tamaño de la ventana (lienzo "14 · Tablet", aprobado; también para la tele):
 * [wide] ≥ 600 dp → columna de navegación a la izquierda en vez de la barra de abajo;
 * [expanded] ≥ 840 dp → dos paneles (biblioteca + álbum, reproductor + cola/capítulos).
 */
@Immutable
data class WindowLayout(val wide: Boolean = false, val expanded: Boolean = false, val tv: Boolean = false)

val LocalLayout = staticCompositionLocalOf { WindowLayout() }

@Composable
fun ProvideWindowLayout(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val tv = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
    BoxWithConstraints {
        val layout = WindowLayout(wide = maxWidth >= 600.dp, expanded = maxWidth >= 840.dp, tv = tv)
        CompositionLocalProvider(LocalLayout provides layout) { content() }
    }
}

/** Dentro del panel de biblioteca (al lado del álbum): rejilla más estrecha. */
val LocalListPane = staticCompositionLocalOf { false }

/** Álbum abierto en el panel de al lado (se marca en la rejilla). */
val LocalSelectedAlbum = staticCompositionLocalOf<String?> { null }

/**
 * Marco visible cuando el elemento tiene el foco (mando de la tele, teclado): las portadas no
 * llevan ripple, así que sin esto no se sabría dónde está el cursor.
 */
fun Modifier.focusFrame(source: androidx.compose.foundation.interaction.InteractionSource, shape: androidx.compose.ui.graphics.Shape, selected: Boolean = false): Modifier = composed {
    val focused by source.collectIsFocusedAsState()
    val color = androidx.compose.material3.MaterialTheme.colorScheme.primary
    if (focused || selected) this.border(if (focused) 3.dp else 2.dp, if (focused) color else color.copy(alpha = 0.7f), shape) else this
}
