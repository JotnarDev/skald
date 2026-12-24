package dev.jotnar.skald.ui.setup

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.theme.GoogleSans
import kotlinx.coroutines.delay

// Piezas comunes de la configuración inicial (lienzo "Setup & accounts"): cabecera con pasos, icono
// del paso, textos y botones-píldora que se encogen al pulsar (Motion: "Press", resorte rápido).

/** Texto de apoyo de los pasos: 15/22. */
val SetupBody = TextStyle(fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 22.sp)

/** Escala al pulsar (0.96) con el resorte rápido espacial. */
@Composable
fun pressScale(source: InteractionSource): State<Float> {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    // Con el mando de la tele, lo enfocado crece un poco.
    return animateFloatAsState(if (pressed) 0.96f else if (focused) 1.05f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
}

/** Botón-píldora de 56 dp: relleno ([outlined] = false) o con borde. */
@Composable
fun PillButton(
    onClick: () -> Unit,
    accent: Color,
    onAccent: Color,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    hPadding: Dp = 24.dp,
    content: @Composable RowScope.(Color) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    val container by animateColorAsState(
        when { outlined -> Color.Transparent; enabled -> accent; else -> c.onSurface.copy(alpha = 0.12f) },
        m.defaultEffectsSpec(), label = "pill",
    )
    val text by animateColorAsState(
        when { !enabled -> c.onSurface.copy(alpha = 0.38f); outlined -> accent; else -> onAccent },
        m.defaultEffectsSpec(), label = "pillText",
    )
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = text,
        border = if (outlined) BorderStroke(1.dp, if (enabled) c.outline else c.onSurface.copy(alpha = 0.12f)) else null,
        interactionSource = source,
        modifier = modifier.height(height).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Row(Modifier.padding(horizontal = hPadding), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            content(text)
        }
    }
}

/** Texto de los botones-píldora: 16 sp, 600 (relleno) o 550 (con borde). */
fun pillLabel(size: Int = 16, weight: Int = 600) = TextStyle(fontFamily = GoogleSans, fontSize = size.sp, fontWeight = FontWeight(weight))

/**
 * Cabecera de un paso: atrás, "Step x of y" y barras de progreso. La barra del paso actual se llena
 * desde 0 al entrar; las anteriores ya están llenas.
 */
@Composable
fun SetupHeader(onBack: (() -> Unit)?, step: Int, total: Int, accent: Color, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp).size(48.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back))
        }
        Spacer(Modifier.weight(1f))
        if (total > 0) Text(str(R.string.step_of, step, total), fontSize = 13.sp, fontFamily = GoogleSans, color = c.onSurfaceVariant)
    }
    if (total > 0) {
        val m = MaterialTheme.motionScheme
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 28.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(total) { i ->
                val fill = remember { Animatable(if (i < step - 1) 1f else 0f) }
                LaunchedEffect(Unit) { if (i == step - 1) { delay(180); fill.animateTo(1f, m.slowSpatialSpec()) } }
                Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.outlineVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fill.value.coerceIn(0f, 1f)).background(accent, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

/** Icono del paso (64 dp, esquinas de 22): entra creciendo con el resorte lento. */
@Composable
fun StepIcon(icon: ImageVector, container: Color, content: Color, modifier: Modifier = Modifier) {
    val p = entrance(0, MaterialTheme.motionScheme.slowSpatialSpec())
    Box(
        modifier.size(64.dp).graphicsLayer {
            val s = 0.4f + 0.6f * p.value
            scaleX = s; scaleY = s; alpha = p.value.coerceIn(0f, 1f)
        }.background(container, RoundedCornerShape(22.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(32.dp)) }
}

/** "Encrypted on this phone with Android Keystore". */
@Composable
fun KeystoreNote(modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(str(R.string.encrypted_on_this_phone_with_android), fontFamily = GoogleSans, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Esquinas que se redondean al pulsar (Motion: "Press · shape morph"). */
@Composable
fun morphCorner(base: Dp, pressed: Boolean): Dp =
    animateDpAsState(if (pressed) maxOf(base, 20.dp) else base, MaterialTheme.motionScheme.fastSpatialSpec(), label = "corner").value
