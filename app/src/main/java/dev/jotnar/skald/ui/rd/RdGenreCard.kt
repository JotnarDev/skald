package dev.jotnar.skald.ui.rd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jotnar.skald.data.music.GenreCard
import dev.jotnar.skald.data.music.GenreLook

/**
 * Tarjeta de género, la misma que dibuja Edda: el color del género, su nombre arriba a la izquierda y una
 * portada de la biblioteca inclinada 25° en la esquina, cortada por el borde. Con imagen propia, la imagen.
 */
@Composable
fun RdGenreCard(card: GenreCard, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val bg = remember(card.colour) { Color(GenreLook.argb(card.colour)) }
    val shape = RoundedCornerShape(20.dp)
    val m = modifier.aspectRatio(16f / 10f)
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = bg, contentColor = Color.White, modifier = m) { GenreCardBody(card) }
    else Surface(shape = shape, color = bg, contentColor = Color.White, modifier = m) { GenreCardBody(card) }
}

@Composable
private fun GenreCardBody(card: GenreCard) {
    run {
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val w = maxWidth
            val density = LocalDensity.current
            if (card.imageUrl != null) {
                AsyncImage(card.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .45f), .55f to Color.Transparent)))
            } else if (card.coverUrl != null) {
                val corner = w * 0.06f
                AsyncImage(
                    card.coverUrl, null, contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = w * 0.07f, y = w * 0.06f).size(w * 0.46f)
                        .graphicsLayer {
                            rotationZ = 25f
                            shape = RoundedCornerShape(corner)
                            clip = true
                            shadowElevation = with(density) { 8.dp.toPx() }
                        },
                )
            }
            val size = (w.value * 0.095f).toInt().coerceIn(14, 26)
            Text(
                card.name, style = rd(size, 700, line = (size * 1.05f).sp),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = w * 0.07f, top = w * 0.07f, end = w * 0.36f),
            )
        }
    }
}
