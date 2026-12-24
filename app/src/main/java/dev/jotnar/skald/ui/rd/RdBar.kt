package dev.jotnar.skald.ui.rd

import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.components.sharedPlayerCover
import androidx.compose.foundation.selection.selectable
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.rememberGlobalSec
import dev.jotnar.skald.ui.player.rememberPosition
import dev.jotnar.skald.ui.setup.pressScale

/** Una pestaña de la barra: icono sin rellenar y relleno (elegida). */
data class RdTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** Lo que ocupa la barra (para el relleno de abajo de las listas), sin contar la barra de navegación del sistema. */
fun rdBarHeight(collapsed: Boolean, mini: Boolean): Dp = if (mini && !collapsed) 140.dp else 64.dp

/**
 * Barra flotante de abajo (tableros RDHome y RDHomeScrolled). Desplegada: mini reproductor encima y,
 * debajo, la píldora de pestañas y el círculo de buscar. Plegada al bajar: círculo con la pestaña
 * actual, mini reproductor en medio y buscar. El cambio va con el resorte de M3 Expressive.
 */
@Composable
fun RdFloatingBar(
    tabs: List<RdTab>,
    selected: Int,
    collapsed: Boolean,
    onSelect: (Int) -> Unit,
    onExpand: () -> Unit,
    onSearch: () -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val player = LocalPlayer.current
    val hasMini = player.current != null && !LocalSidePlayerOpen.current
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Dp>()
    BoxWithConstraints(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
        // Tablet: grupo de ~400 dp centrado (como Voxtrona en horizontal), no de borde a borde.
        // Plegada y sin nada sonando, el grupo se estrecha para que inicio y buscar queden juntos.
        val wide = maxWidth >= 600.dp
        val full = (if (wide) 400.dp else maxWidth) - 100.dp
        val group by animateDpAsState(if (!wide) maxWidth else if (collapsed && !hasMini) 164.dp else 400.dp, spring, label = "barGroup")
        val navW by animateDpAsState(if (collapsed) 64.dp else full, spring, label = "navW")
        val miniSide by animateDpAsState(if (collapsed) 84.dp else 12.dp, spring, label = "miniSide")
        val miniY by animateDpAsState(if (collapsed) 0.dp else (-76).dp, spring, label = "miniY")
        val height by animateDpAsState(rdBarHeight(collapsed, hasMini), spring, label = "barH")
        // Tablet en vertical: el mini reproductor desplegado ocupa casi todo el ancho; las pestañas, centradas.
        val broad = wide && maxWidth < 840.dp && hasMini && !collapsed
        val outer by animateDpAsState(if (broad) maxWidth - 56.dp else group, spring, label = "barOuter")
        val side = ((outer - group) / 2).coerceAtLeast(0.dp)
        Box(Modifier.align(Alignment.BottomCenter).width(if (wide) outer else group).height(height)) {
            val inset = if (wide) side else 0.dp
            NavPill(tabs, selected, navW, full, onSelect, onExpand, Modifier.align(Alignment.BottomStart).padding(start = 12.dp + inset))
            SearchCircle(onSearch, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp + inset))
            AnimatedVisibility(
                hasMini, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomStart).offset(y = miniY).padding(start = miniSide, end = miniSide),
            ) { RdMiniPill(onOpenPlayer, showNext = !collapsed, showPrevious = broad) }
        }
    }
}

/** Solo la barra plegada, para las pantallas de detalle (álbum, artista, buscar, Replay). */
@Composable
fun RdDetailBar(tab: RdTab, onNavigation: () -> Unit, onSearch: (() -> Unit)?, onOpenPlayer: () -> Unit, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    BoxWithConstraints(modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp).height(64.dp)) {
    Box(Modifier.align(Alignment.BottomCenter).width(if (maxWidth < 600.dp) maxWidth else if (player.current == null) 164.dp else 400.dp).height(64.dp)) {
        Surface(
            onClick = onNavigation, shape = CircleShape, color = MaterialTheme.colorScheme.s3, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shadowElevation = 6.dp, modifier = Modifier.padding(start = 12.dp).size(64.dp),
        ) { Box(contentAlignment = Alignment.Center) { Icon(tab.selectedIcon, str(R.string.show_navigation, tab.label), Modifier.size(26.dp)) } }
        if (onSearch != null) SearchCircle(onSearch, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
        AnimatedVisibility(
            player.current != null && !LocalSidePlayerOpen.current, enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier.padding(start = 84.dp, end = if (onSearch != null) 84.dp else 12.dp),
        ) { RdMiniPill(onOpenPlayer, showNext = onSearch == null) }
    }
    }
}

@Composable
private fun NavPill(tabs: List<RdTab>, selected: Int, width: Dp, full: Dp, onSelect: (Int) -> Unit, onExpand: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    // 0 = plegada (solo el icono de la pestaña), 1 = desplegada.
    val open = ((width - 64.dp) / (full - 64.dp)).coerceIn(0f, 1f)
    Surface(shape = CircleShape, color = c.s3, shadowElevation = 6.dp, modifier = modifier.width(width).height(64.dp)) {
        Box(Modifier.fillMaxSize().clip(CircleShape), contentAlignment = Alignment.CenterStart) {
            if (open > 0.02f) Row(
                Modifier.requiredWidth(full).fillMaxHeight().padding(horizontal = 4.dp).graphicsLayer { alpha = ((open - 0.35f) / 0.65f).coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, t -> TabItem(t, i == selected) { onSelect(i) } }
            }
            if (open < 0.98f) Box(
                Modifier.size(64.dp).clip(CircleShape).clickable(onClick = onExpand).graphicsLayer { alpha = (1f - open * 2.5f).coerceIn(0f, 1f) },
                contentAlignment = Alignment.Center,
            ) {
                tabs.getOrNull(selected)?.let { Icon(it.selectedIcon, str(R.string.show_navigation_2, it.label), Modifier.size(26.dp), tint = c.onSecondaryContainer) }
            }
        }
    }
}

@Composable
private fun TabItem(t: RdTab, on: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) c.secondaryContainer else c.secondaryContainer.copy(alpha = 0f), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "tabBg")
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Column(
        Modifier.width(72.dp).height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(28.dp)).background(bg)
            .selectable(selected = on, interactionSource = source, indication = null, role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        val fg = if (on) c.onSecondaryContainer else c.onv
        Icon(if (on) t.selectedIcon else t.icon, null, Modifier.size(24.dp), tint = fg)
        // La pestaña mide 72 dp fijos: la etiqueta crece con la letra del sistema solo hasta donde cabe.
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        Text(t.label, style = rd(12, if (on) 700 else 500), fontSize = (12f * minOf(fontScale, 1.15f) / fontScale).sp, color = fg, maxLines = 1)
    }
}

@Composable
private fun SearchCircle(onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.s3, contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 6.dp, modifier = modifier.size(64.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Search, str(R.string.search), Modifier.size(26.dp)) }
    }
}

/**
 * Mini reproductor en píldora (64 dp, s3): portada redonda de 48, título y artista, pausa en un
 * círculo primario de 44, siguiente, y la línea de progreso de 3 dp dentro, abajo.
 */
@Composable
fun RdMiniPill(onOpen: () -> Unit, showNext: Boolean, modifier: Modifier = Modifier, showPrevious: Boolean = false) {
    val player = LocalPlayer.current
    val now = player.current ?: return
    val c = MaterialTheme.colorScheme
    val position by player.rememberPosition(500)
    val global by player.rememberGlobalSec(1000)
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    Surface(
        onClick = onOpen, interactionSource = source, shape = CircleShape, color = c.s3, contentColor = c.onSurface, shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth().height(64.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box {
            Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Cover(now.cover, Modifier.sharedPlayerCover().size(48.dp), CircleShape)
                Column(Modifier.weight(1f)) {
                    Text(now.title, style = rd(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(now.artist, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (showPrevious && !now.isSpoken) RdIconButton(Icons.Rounded.SkipPrevious, str(R.string.previous), player::previous, size = 44.dp)
                RdIconButton(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.isPlaying) str(R.string.pause) else str(R.string.play),
                    player::toggle, size = 44.dp, bg = c.primary, fg = c.onPrimary,
                )
                AnimatedVisibility(showNext, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
                    if (now.isSpoken) RdIconButton(Icons.Rounded.Forward30, str(R.string.forward_30_seconds), { player.skip(30) }, size = 44.dp)
                    else RdIconButton(Icons.Rounded.SkipNext, str(R.string.next), player::next, size = 44.dp, enabled = player.hasNext)
                }
            }
            val progress = if (now.isSpoken && now.totalSec > 0) (global / now.totalSec).toFloat()
                else if (player.durationMs > 0) position.toFloat() / player.durationMs else 0f
            RdProgress(progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp).fillMaxWidth(), height = 3.dp)
        }
    }
}

/** Las cuatro pestañas del inicio, por número (0 Home, 1 Music, 2 Books, 3 Podcasts). */
fun rdTab(i: Int): RdTab = when (i) {
    1 -> RdTab(str(R.string.music), Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic)
    2 -> RdTab(str(R.string.books), Icons.Outlined.AutoStories, Icons.Rounded.AutoStories)
    3 -> RdTab(str(R.string.podcasts), Icons.Outlined.Podcasts, Icons.Rounded.Podcasts)
    else -> RdTab(str(R.string.home_2), Icons.Outlined.Home, Icons.Rounded.Home)
}
