package dev.jotnar.skald.ui.main

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.fadeThrough
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.Surface
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.player.LocalPlayer

private data class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs get() = listOf(
    Tab(str(R.string.home_2), Icons.Outlined.Home, Icons.Rounded.Home),
    Tab(str(R.string.music), Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    Tab(str(R.string.books), Icons.Outlined.AutoStories, Icons.Rounded.AutoStories),
    Tab(str(R.string.podcasts), Icons.Outlined.Podcasts, Icons.Rounded.Podcasts),
)

/** Estructura principal: cabecera (saludo, aviso sin conexión, ajustes), pestañas y barra inferior. */
@Composable
fun MainShell(
    /** Pestaña elegida (vive en SkaldRoot: las pantallas de detalle del teléfono la enseñan en su barra). */
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    onDownloads: () -> Unit = {},
    /** Botones propios de cada pestaña en la cabecera (ordenar libros, refrescar podcasts). */
    tabActions: @Composable (tab: Int) -> Unit = {},
    offline: Boolean,
    /** Bibliotecas de Audiobookshelf elegidas ("Libraries to show"): sin ellas, la pestaña se oculta. */
    showBooks: Boolean = true,
    showPodcasts: Boolean = true,
    /** Lo que suena abre el reproductor (en la tele desde el menú lateral). */
    onOpenPlayer: () -> Unit = {},
    home: @Composable (PaddingValues, selectTab: (Int) -> Unit) -> Unit,
    music: @Composable (PaddingValues) -> Unit,
    books: @Composable (PaddingValues) -> Unit,
    podcasts: @Composable (PaddingValues) -> Unit,
) {
    val visible = tabs.indices.filter { (it != 2 || showBooks) && (it != 3 || showPodcasts) }
    val current = if (selectedTab in visible) selectedTab else 0
    val layout = dev.jotnar.skald.ui.components.LocalLayout.current
    // Teléfono y tablet: el rediseño (lienzo §17), con la barra flotante que se pliega al bajar.
    if (!layout.tv) {
        dev.jotnar.skald.ui.rd.RdMainShell(
            tabs = visible.map { dev.jotnar.skald.ui.rd.RdTab(tabs[it].label, tabs[it].icon, tabs[it].selectedIcon) },
            selected = visible.indexOf(current),
            onSelect = { onSelectTab(visible[it]) },
            onSearch = onSearch, onOpenPlayer = onOpenPlayer,
        ) { tab, padding ->
            when (visible.getOrElse(tab) { 0 }) {
                0 -> home(padding) { if (it in visible) onSelectTab(it) }
                1 -> music(padding)
                2 -> books(padding)
                else -> podcasts(padding)
            }
        }
        return
    }
    var selected by androidx.compose.runtime.remember(current) { androidx.compose.runtime.mutableIntStateOf(current) }
    androidx.compose.runtime.LaunchedEffect(selected) { if (selected != selectedTab) onSelectTab(selected) }
    // Tele: menú lateral que se abre encima del contenido (teléfono y tablet ya salieron arriba).
    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = { fadeThrough() },
            modifier = Modifier.fillMaxSize().padding(start = TvRailWidth),
            label = "tabs",
        ) { i ->
            Column(Modifier.fillMaxSize()) {
                // En Inicio, con algo sonando, la tarjeta de "Sonando ahora" ocupa el sitio del saludo.
                if (i != 0 || LocalPlayer.current.current == null) Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = if (i == 0) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (i) { 0 -> greeting(); 2 -> str(R.string.audiobooks); else -> tabs[i].label },
                        style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight(600)),
                        maxLines = 1,
                        // Con el aviso "Offline" y los botones, el saludo se encoge en vez de partirse en dos líneas.
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 34.sp),
                        modifier = Modifier.weight(1f),
                    )
                    AnimatedVisibility(offline, enter = fadeIn() + scaleIn(), exit = fadeOut()) {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CloudOff, null, Modifier.size(16.dp))
                                Text(str(R.string.offline), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                    tabActions(i)
                }
                val inner = PaddingValues()
                if (i == 0) home(inner) { if (it in visible) selected = it }
                else if (i == 1) music(inner)
                else if (i == 2) books(inner)
                else if (i == 3) podcasts(inner)
            }
        }
        // El menú va encima del contenido para poder abrirse sin empujarlo.
        TvRail(
            items = visible.map { Triple(tabs[it].label, tabs[it].icon, tabs[it].selectedIcon) },
            selected = visible.indexOf(selected),
            onSelect = { selected = visible[it] },
            onSearch = onSearch, onOpenPlayer = onOpenPlayer, onDownloads = onDownloads, onSettings = onOpenSettings,
        )
    }
    }
}

/** Saludo según la hora del teléfono. */
private fun greeting(): String = when (java.time.LocalTime.now().hour) {
    in 5..11 -> str(R.string.good_morning)
    in 12..17 -> str(R.string.good_afternoon)
    in 18..22 -> str(R.string.good_evening)
    else -> str(R.string.good_night)
}
