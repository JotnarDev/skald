package dev.jotnar.skald.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset

// Geometría del logo "Página y play" en un lienzo de 256 × 256 (generada por brand/tools/kit.py).
private const val PAGE = "M84.33,52.53 A170,170 0 0 1 84.33,203.47 L67.62,213.05 Q52.00,222.00 52.00,204.00 " +
    "L52.00,52.00 Q52.00,34.00 67.62,42.95 Z"
private const val PLAY = "M107.24,65.66 L191.71,114.08 Q216.00,128.00 191.71,141.92 L107.24,190.34 " +
    "A186,186 0 0 0 107.24,65.66 Z"

/**
 * Logo de Skald. [pageShift] desplaza la página hacia el play (unidades del lienzo de 256; 10 = pegada)
 * y [pageTilt] la inclina, para animar el gesto de "pasar la página".
 */
@Composable
fun SkaldLogo(
    modifier: Modifier = Modifier,
    pageColor: Color = MaterialTheme.colorScheme.tertiary, // ámbar = audiolibros
    playColor: Color = MaterialTheme.colorScheme.primary,  // índigo = música
    pageShift: Float = 0f,
    pageTilt: Float = 0f,
) {
    val page = remember { PathParser().parsePathString(PAGE).toPath() }
    val play = remember { PathParser().parsePathString(PLAY).toPath() }
    Canvas(modifier) {
        val s = size.minDimension / 256f
        scale(s, s, pivot = Offset.Zero) {
            drawPath(play, playColor)
            translate(left = pageShift) {
                rotate(pageTilt, pivot = Offset(68f, 128f)) { drawPath(page, pageColor) }
            }
        }
    }
}
