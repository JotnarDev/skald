package dev.jotnar.skald.ui.main

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.theme.GoogleSans

/** Ancho del menú de la tele cerrado: el contenido empieza después. */
val TvRailWidth = 72.dp

/**
 * Menú de la tele (tablero "16 · TV"): una columna de iconos que, cuando el mando entra en ella (◀),
 * se abre encima del contenido con los nombres. Arriba buscar, en medio las pestañas, abajo lo que
 * suena (abre el reproductor), descargas y ajustes. La opción con el foco se pinta en blanco.
 */
@Composable
fun TvRail(
    items: List<Triple<String, ImageVector, ImageVector>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    onOpenPlayer: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (open) 236.dp else TvRailWidth, MaterialTheme.motionScheme.fastSpatialSpec(), label = "rail")
    val c = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxHeight().width(width)
            .then(if (open) Modifier.shadow(24.dp).background(c.surfaceContainerLow) else Modifier)
            .onFocusChanged { open = it.hasFocus }
            .padding(horizontal = 12.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RailItem(str(R.string.search), Icons.Rounded.Search, open, false, onClick = onSearch)
        Spacer(Modifier.height(8.dp))
        items.forEachIndexed { i, (label, icon, selIcon) ->
            RailItem(label, if (i == selected) selIcon else icon, open, i == selected) { onSelect(i) }
        }
        Spacer(Modifier.weight(1f))
        val now = LocalPlayer.current.current
        if (now != null) RailItem(now.title, Icons.Rounded.GraphicEq, open, false, onClick = onOpenPlayer, cover = now.cover ?: "")
        RailItem(str(R.string.downloads), Icons.Rounded.DownloadForOffline, open, false, onClick = onDownloads)
        RailItem(str(R.string.settings), Icons.Rounded.Settings, open, false, onClick = onSettings)
    }
}

@Composable
private fun RailItem(label: String, icon: ImageVector, open: Boolean, selected: Boolean, cover: String? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val bg = when { focused -> c.inverseSurface; selected -> c.secondaryContainer; else -> Color.Transparent }
    val fg = when { focused -> c.inverseOnSurface; selected -> c.onSecondaryContainer; else -> c.onSurfaceVariant }
    Surface(onClick = onClick, shape = CircleShape, color = bg, contentColor = fg, interactionSource = source, modifier = Modifier.fillMaxWidth().height(44.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (cover != null) Box(contentAlignment = Alignment.Center) {
                Cover(cover.ifEmpty { null }, Modifier.size(24.dp), RoundedCornerShape(6.dp))
                if (!open) Icon(icon, null, Modifier.size(16.dp), tint = Color.White)
            } else Icon(icon, contentDescription = if (open) null else label, modifier = Modifier.size(24.dp))
            AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
                Text(label, fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}
