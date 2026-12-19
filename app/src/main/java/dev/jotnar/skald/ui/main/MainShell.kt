package dev.jotnar.skald.ui.main

import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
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

private data class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

private val tabs = listOf(
    Tab("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    Tab("Music", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic),
    Tab("Books", Icons.Outlined.AutoStories, Icons.Rounded.AutoStories),
    Tab("Podcasts", Icons.Outlined.Podcasts, Icons.Rounded.Podcasts),
)

/** Estructura principal: cabecera (saludo, aviso sin conexión, ajustes), pestañas y barra inferior. */
@Composable
fun MainShell(
    /** Pestaña elegida (vive en SkaldRoot: las pantallas de detalle del teléfono la enseñan en su barra). */
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onSearch: () -> Unit,
    /** Inicial de la cuenta para el avatar de Inicio (abre Ajustes); null = icono de ajustes. */
    avatar: String? = null,
    onDownloads: () -> Unit = {},
    /** Botones propios de cada pestaña en la cabecera (ordenar libros, refrescar podcasts). */
    tabActions: @Composable (tab: Int) -> Unit = {},
    offline: Boolean,
    /** Bibliotecas de Audiobookshelf elegidas ("Libraries to show"): sin ellas, la pestaña se oculta. */
    showBooks: Boolean = true,
    showPodcasts: Boolean = true,
    miniPlayer: @Composable () -> Unit,
    /** Tele: lo que suena, en el menú lateral, abre el reproductor (no hay mini reproductor). */
    onOpenPlayer: () -> Unit = {},
    home: @Composable (PaddingValues, selectTab: (Int) -> Unit) -> Unit,
    music: @Composable (PaddingValues) -> Unit,
    books: @Composable (PaddingValues) -> Unit,
    podcasts: @Composable (PaddingValues) -> Unit,
) {
    val visible = tabs.indices.filter { (it != 2 || showBooks) && (it != 3 || showPodcasts) }
    val current = if (selectedTab in visible) selectedTab else 0
    val layout = dev.jotnar.skald.ui.components.LocalLayout.current
    // Teléfono: el rediseño (lienzo §17), con la barra flotante que se pliega al bajar.
    if (!layout.wide && !layout.tv) {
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
    val wide = layout.wide
    val tv = layout.tv
    // Tablet y tele: columna de navegación a la izquierda; buscar arriba, descargas y ajustes abajo.
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().padding(start = if (tv) TvRailWidth else 0.dp)) {
    if (wide && !tv) NavigationRail(
        header = {
            FloatingActionButton(
                onClick = onSearch, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
            ) { Icon(Icons.Rounded.Search, contentDescription = "Search") }
        },
        modifier = Modifier.fillMaxHeight(),
    ) {
        visible.forEach { i ->
            val t = tabs[i]
            NavigationRailItem(
                selected = selected == i,
                onClick = { selected = i },
                icon = { Icon(if (selected == i) t.selectedIcon else t.icon, contentDescription = null) },
                label = { Text(t.label, fontFamily = GoogleSans, fontSize = 12.sp, fontWeight = FontWeight(if (selected == i) 650 else 500)) },
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDownloads) { Icon(Icons.Rounded.DownloadForOffline, contentDescription = "Downloads") }
        IconButton(onClick = onOpenSettings, modifier = Modifier.padding(bottom = 16.dp)) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
    }
    Scaffold(
        modifier = Modifier.weight(1f),
        bottomBar = {
          Column {
            if (!tv) miniPlayer()
            if (!wide) NavigationBar {
                visible.forEach { i ->
                    val t = tabs[i]
                    NavigationBarItem(
                        selected = selected == i,
                        onClick = { selected = i },
                        icon = { Icon(if (selected == i) t.selectedIcon else t.icon, contentDescription = null) },
                        label = { Text(t.label, fontFamily = GoogleSans, fontSize = 12.sp, fontWeight = FontWeight(if (selected == i) 650 else 500)) },
                    )
                }
            }
          }
        },
    ) { padding ->
        AnimatedContent(
            targetState = selected,
            transitionSpec = { fadeThrough() },
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            label = "tabs",
        ) { i ->
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = if (i == 0) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when (i) { 0 -> greeting(); 2 -> "Audiobooks"; else -> tabs[i].label },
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
                                Text("Offline", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                    if (!wide) IconButton(onClick = onSearch) { Icon(Icons.Rounded.Search, contentDescription = "Search") }
                    tabActions(i)
                    if (wide) Unit
                    else if (i == 0) {
                        IconButton(onClick = onOpenSettings) {
                            if (avatar == null) Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                            else Box(
                                Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(avatar, fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(650), color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    } else Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Downloads") }, leadingIcon = { Icon(Icons.Rounded.DownloadForOffline, null) }, onClick = { menu = false; onDownloads() })
                            DropdownMenuItem(text = { Text("Settings") }, leadingIcon = { Icon(Icons.Rounded.Settings, null) }, onClick = { menu = false; onOpenSettings() })
                        }
                    }
                }
                val inner = PaddingValues(bottom = padding.calculateBottomPadding())
                if (i == 0) home(inner) { if (it in visible) selected = it }
                else if (i == 1) music(inner)
                else if (i == 2) books(inner)
                else if (i == 3) podcasts(inner)
            }
        }
    }
    }
    // Tele: el menú va encima del contenido para poder abrirse sin empujarlo.
    if (tv) TvRail(
        items = visible.map { Triple(tabs[it].label, tabs[it].icon, tabs[it].selectedIcon) },
        selected = visible.indexOf(selected),
        onSelect = { selected = visible[it] },
        onSearch = onSearch, onOpenPlayer = onOpenPlayer, onDownloads = onDownloads, onSettings = onOpenSettings,
    )
    }
}

/** Saludo según la hora del teléfono. */
private fun greeting(): String = when (java.time.LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    in 18..22 -> "Good evening"
    else -> "Good night"
}
