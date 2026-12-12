package dev.jotnar.skald.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.components.SkaldLogo

private data class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val milestone: String)

private val tabs = listOf(
    Tab("Home", Icons.Outlined.Home, Icons.Rounded.Home, "Continue listening arrives in M5"),
    Tab("Music", Icons.Outlined.LibraryMusic, Icons.Rounded.LibraryMusic, "Your music library arrives in M3"),
    Tab("Books", Icons.Outlined.AutoStories, Icons.Rounded.AutoStories, "Audiobooks arrive in M4"),
    Tab("Podcasts", Icons.Outlined.Podcasts, Icons.Rounded.Podcasts, "Podcasts arrive in M4"),
)

/** Estructura principal con la barra de navegación inferior. Las pestañas se rellenan en M3–M5. */
@Composable
fun MainShell(
    onOpenSettings: () -> Unit,
    miniPlayer: @Composable () -> Unit,
    music: @Composable (PaddingValues) -> Unit,
    books: @Composable (PaddingValues) -> Unit,
    podcasts: @Composable (PaddingValues) -> Unit,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        bottomBar = {
          Column {
            miniPlayer()
            NavigationBar {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = selected == i,
                        onClick = { selected = i },
                        icon = { Icon(if (selected == i) t.selectedIcon else t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                    )
                }
            }
          }
        },
    ) { padding ->
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) +
                    scaleIn(motion.defaultSpatialSpec(), initialScale = 0.96f)) togetherWith
                    fadeOut(motion.fastEffectsSpec())
            },
            modifier = Modifier.padding(top = padding.calculateTopPadding()),
            label = "tabs",
        ) { i ->
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (i == 0) "Good evening" else tabs[i].label,
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
                }
                val inner = PaddingValues(bottom = padding.calculateBottomPadding())
                if (i == 1) music(inner)
                else if (i == 2) books(inner)
                else if (i == 3) podcasts(inner)
                else Placeholder(tabs[i].milestone, Modifier.padding(bottom = padding.calculateBottomPadding()))
            }
        }
    }
}

@Composable
private fun Placeholder(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SkaldLogo(Modifier.size(96.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}
