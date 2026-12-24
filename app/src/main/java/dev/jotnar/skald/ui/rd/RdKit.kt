package dev.jotnar.skald.ui.rd

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.LocalLayout
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans

/*
 * Piezas del rediseño del teléfono (lienzo "17 · Rediseño · flujo tipo Voxtrona, en Material 3
 * Expressive", aprobado el 18-12-2026). Los nombres de color siguen los del lienzo:
 * bg, s1, s2, s3, on, onv, outline, dim, p, onp, pc, onpc, sc, onsc, t, tc, ontc.
 */

/**
 * Teléfono y tablet (no la tele): aquí se usa el rediseño; en la tele, las pantallas de siempre.
 * (Antes solo el teléfono; la tablet sigue a Voxtrona en horizontal desde 2026-12-19.)
 */
@Composable
fun isPhone(): Boolean = !LocalLayout.current.tv

/** Tablet: margen a cada lado para que listas de lectura (Ajustes, Replay) queden en una columna centrada de [max]. */
@Composable
fun rdCenterPad(available: Dp, max: Dp = 760.dp): Dp = if (rdWide()) ((available - max) / 2).coerceAtLeast(0.dp) else 0.dp

/** Tablet (≥ 600 dp de ancho): barra centrada, cabeceras en dos columnas, reproductor en panel lateral. */
@Composable
fun rdWide(): Boolean = LocalLayout.current.let { it.wide && !it.tv }

/** Tablet: el reproductor está abierto en el panel lateral (la barra no repite el mini reproductor). */
val LocalSidePlayerOpen = androidx.compose.runtime.staticCompositionLocalOf { false }

val ColorScheme.bg get() = background
val ColorScheme.s1 get() = surfaceContainerLow
val ColorScheme.s2 get() = surfaceContainerHigh
val ColorScheme.s3 get() = surfaceContainerHighest
val ColorScheme.onv get() = onSurfaceVariant
val ColorScheme.dim get() = outlineVariant

/** Texto en Google Sans Flex con el tamaño y el peso del lienzo. */
fun rd(size: Int, weight: Int = 400, line: TextUnit = TextUnit.Unspecified, spacing: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = GoogleSans, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = line, letterSpacing = spacing)

/** Altura de la barra flotante de abajo (para dejar sitio al final de las listas). */
val LocalBarSpace = staticCompositionLocalOf { 0.dp }

/**
 * La portada desenfocada detrás de cada pantalla (blur 80, saturación 1,3). [scroll] la sube un poco
 * al bajar, como en los tableros "scrolled".
 */
@Composable
fun RdBackdrop(url: String?, alpha: Float = 0.4f, top: Dp = (-80).dp, scroll: Float = 0f) {
    if (url == null) return
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Tablet: un cuadrado del ancho de la pantalla basta (y desenfocar menos píxeles va más fluido).
        val side = if (maxWidth >= 600.dp) maxWidth else maxWidth * (592f / 412f)
        val shift = with(LocalDensity.current) { scroll.coerceIn(0f, 900f).toDp() } * 0.25f
        val saturate = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.3f) }) }
        AsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = saturate,
            modifier = Modifier.requiredSize(side).align(Alignment.TopCenter)
                .offset(y = top - shift)
                // Desenfoque por fuera; dentro, la imagen ya se desvanece hacia abajo (y lleva la
                // transparencia). Antes la transparencia iba en una capa que recortaba el desenfoque en
                // el borde inferior de la imagen y se veía una línea horizontal a media pantalla.
                .blur(80.dp, BlurredEdgeTreatment.Unbounded)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val a = if (Build.VERSION.SDK_INT >= 31) alpha else alpha * 0.6f
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = a), 0.45f to Color.Black.copy(alpha = a), 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                },
        )
    }
}

/** Botón redondo del lienzo: [size] de diámetro, fondo opcional, icono de [iconSize]. */
@Composable
fun RdIconButton(
    icon: ImageVector, description: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
    size: Dp = 48.dp, bg: Color = Color.Transparent, fg: Color = LocalContentColor.current, iconSize: Dp = 24.dp,
    shape: Shape = CircleShape, enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onClick, enabled = enabled, shape = shape, color = bg, contentColor = fg, interactionSource = source,
        modifier = modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, description, Modifier.size(iconSize), tint = if (enabled) fg else fg.copy(alpha = 0.38f)) }
    }
}

/** Fila superior de 48 dp (a 40 dp del borde en el lienzo: debajo de la barra de estado). */
@Composable
fun RdTopRow(modifier: Modifier = Modifier, offline: Boolean = false, start: Dp = 20.dp, leading: @Composable RowScope.() -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = start, end = 12.dp, top = 8.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        leading()
        Spacer(Modifier.weight(1f))
        if (offline) OfflinePill()
        actions()
    }
}

@Composable
private fun OfflinePill() {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.padding(end = 4.dp).height(32.dp).clip(CircleShape).background(c.s2).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Rounded.CloudOff, null, Modifier.size(16.dp), tint = c.onv)
        Text(str(R.string.offline), style = rd(13, 600), color = c.onv)
    }
}

/** Titular de pestaña: 40 sp / 750. */
@Composable
fun RdH1(text: String, modifier: Modifier = Modifier) = Text(
    text, style = rd(40, 750, 48.sp, (-0.5).sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
    modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp).semantics { heading() },
)

/** Cabecera de sección: 22 sp / 650, con acción en el color primario a la derecha. */
@Composable
fun RdH2(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = rd(22, 650, 28.sp), modifier = Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (action != null) Text(
            action, style = rd(14, 600), color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = onAction != null, role = Role.Button) { onAction?.invoke() }.padding(horizontal = 4.dp, vertical = 6.dp),
        )
        trailing()
    }
}

/** Chip del lienzo: 36 dp, elegido en primario, los demás en s2. */
@Composable
fun RdChip(label: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null, modifier: Modifier = Modifier, height: Dp = 36.dp, selectedSecondary: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val bg = when { !selected -> c.s2; selectedSecondary -> c.secondaryContainer; else -> c.primary }
    val fg = when { !selected -> c.onv; selectedSecondary -> c.onSecondaryContainer; else -> c.onPrimary }
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(onClick = onClick, shape = CircleShape, color = bg, contentColor = fg, interactionSource = source, modifier = modifier.height(height).graphicsLayer { scaleX = scale; scaleY = scale }.semantics { this.selected = selected }) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(18.dp))
            Text(label, style = rd(14, 600), maxLines = 1)
        }
    }
}

/** Barra fina de progreso (pista en "dim", relleno en primario). */
@Composable
fun RdProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, color: Color = MaterialTheme.colorScheme.primary, track: Color = MaterialTheme.colorScheme.dim) {
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), MaterialTheme.motionScheme.slowEffectsSpec(), label = "rdProgress")
    Box(modifier.height(height).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown).clip(CircleShape).background(color))
    }
}

/**
 * Fila de lista del lienzo: portada de [coverSize], título 16/600 (en primario si [accent]),
 * subtítulo 13 en onv, contenido extra debajo y un botón a la derecha.
 */
@Composable
fun RdRow(
    cover: String?, title: String, subtitle: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    accent: Boolean = false, coverSize: Dp = 56.dp, radius: Dp = 12.dp, placeholder: ImageVector? = null,
    extra: @Composable ColumnScope.() -> Unit = {}, leading: @Composable RowScope.() -> Unit = {}, trailing: @Composable RowScope.() -> Unit = {},
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Row(
        modifier.fillMaxWidth().clickable(interactionSource = source, indication = null, onClick = onClick).padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Row(Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale }, verticalAlignment = Alignment.CenterVertically) {
            if (placeholder != null) Cover(cover, Modifier.size(coverSize), RoundedCornerShape(radius), placeholder) else Cover(cover, Modifier.size(coverSize), RoundedCornerShape(radius))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, style = rd(16, 600), color = if (accent) c.primary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) Text(subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                extra()
            }
        }
        trailing()
    }
}

/** Tarjeta agrupada (s2, esquinas de [radius]) con separadores de 1 dp en s1 entre filas. */
@Composable
fun RdGroup(modifier: Modifier = Modifier, radius: Dp = 24.dp, color: Color = MaterialTheme.colorScheme.s2, content: @Composable RdGroupScope.() -> Unit) {
    Surface(color = color, shape = RoundedCornerShape(radius), modifier = modifier.fillMaxWidth()) {
        Column { RdGroupScope(MaterialTheme.colorScheme.s1).content() }
    }
}

class RdGroupScope(private val line: Color) {
    private var count = 0
    /** Separador antes de cada fila menos la primera. */
    @Composable
    fun Item(content: @Composable () -> Unit) {
        if (count++ > 0) HorizontalDivider(thickness = 1.dp, color = line)
        content()
    }
}

/** Fila de ajustes o de menú: icono, título, valor y chevron (o lo que se pase en [trailing]). */
@Composable
fun RdLinkRow(
    icon: ImageVector, title: String, onClick: () -> Unit, subtitle: String? = null, value: String? = null,
    height: Dp = 58.dp, iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant, chevron: Boolean = true, titleStyle: TextStyle = rd(16, 600),
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().heightIn(min = height).clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = iconTint)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(title, style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) Text(value, style = rd(13), color = c.onv, maxLines = 1)
        when {
            trailing != null -> trailing()
            chevron -> Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.outline)
        }
    }
}

/** Entrada escalonada de 40 ms por fila la primera vez que aparece (nota de movimiento 6). */
@Composable
fun Modifier.rdEnter(index: Int): Modifier {
    val p = entrance(40L * index.coerceAtMost(12), MaterialTheme.motionScheme.defaultSpatialSpec())
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    return this.rise(p.value, px)
}

/** Portada cuadrada con título y subtítulo debajo (estanterías horizontales). */
@Composable
fun RdTile(cover: String?, title: String, subtitle: String?, onClick: () -> Unit, width: Dp, height: Dp = width, radius: Dp = 20.dp, placeholder: ImageVector? = null, circle: Boolean = false, below: @Composable ColumnScope.() -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        Modifier.width(width).graphicsLayer { scaleX = scale; scaleY = scale }.clickable(interactionSource = source, indication = null, onClick = onClick),
        horizontalAlignment = if (circle) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        val shape = if (circle) CircleShape else RoundedCornerShape(radius)
        if (placeholder != null) Cover(cover, Modifier.width(if (circle) height else width).height(height), shape, placeholder) else Cover(cover, Modifier.width(if (circle) height else width).height(height), shape)
        below()
        Text(title, style = rd(if (width >= 150.dp) 15 else if (circle) 13 else 14, 600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = if (width >= 150.dp) 10.dp else 8.dp))
        if (subtitle != null) Text(subtitle, style = rd(if (width >= 150.dp) 13 else 12), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Portada a sangre (álbum, artista, reproductor) que se funde con el fondo por abajo. */
@Composable
fun RdHeroImage(url: String?, height: Dp, fadeFrom: Dp, modifier: Modifier = Modifier, placeholder: ImageVector? = null) {
    val bg = MaterialTheme.colorScheme.background
    Box(modifier.fillMaxWidth().height(height)) {
        if (url != null) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else if (placeholder != null) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.s2), contentAlignment = Alignment.Center) {
            Icon(placeholder, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.onv)
        }
        Box(
            Modifier.fillMaxWidth().height(height - fadeFrom + 2.dp).align(Alignment.BottomCenter)
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(bg.copy(alpha = 0f), bg))),
        )
    }
}

/**
 * Fondo bajo la barra de estado (hora, batería) que aparece al desplazar una página con foto arriba:
 * así los títulos y las filas no pasan por debajo de los iconos del sistema. [after] = cuánto hay que
 * desplazar la primera fila antes de que su texto llegue arriba.
 */
@Composable
fun BoxScope.RdStatusScrim(state: LazyListState, after: Dp = 0.dp) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { after.roundToPx() }
    val shown by remember(state, px) { androidx.compose.runtime.derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > px } }
    RdStatusScrim(shown)
}

/** Lo mismo para una columna con desplazamiento (Ajustes). */
@Composable
fun BoxScope.RdStatusScrim(state: androidx.compose.foundation.ScrollState) {
    val shown by remember(state) { androidx.compose.runtime.derivedStateOf { state.value > 0 } }
    RdStatusScrim(shown)
}

/** Se dibuja encima de sus hermanos (zIndex) aunque se declare antes que la lista. */
@Composable
fun BoxScope.RdStatusScrim(shown: Boolean) {
    val a by animateFloatAsState(if (shown) 1f else 0f, label = "statusScrim")
    if (a > 0f) {
        val bg = MaterialTheme.colorScheme.background
        Column(Modifier.align(Alignment.TopCenter).zIndex(1f).fillMaxWidth().graphicsLayer { alpha = a }) {
            Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(bg))
            Box(Modifier.fillMaxWidth().height(12.dp).background(Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0f)))))
        }
    }
}

/** Botón sobre una foto: círculo negro translúcido con icono blanco. */
@Composable
fun RdScrimButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    RdIconButton(icon, description, onClick, modifier, 48.dp, Color.Black.copy(alpha = 0.35f), Color.White)

/** Contenido con el color del texto principal (para pantallas que no usan Surface). */
@Composable
fun OnSurface(content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
