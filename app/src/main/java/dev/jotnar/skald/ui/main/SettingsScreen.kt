package dev.jotnar.skald.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.BuildConfig
import dev.jotnar.skald.data.settings.Sources

/** Ajustes provisionales (M1): fuentes elegidas y versión. Las cuentas llegan en M2. */
@Composable
fun SettingsScreen(sources: Sources, onBack: () -> Unit, onReplayWelcome: () -> Unit) {
    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text("Sources", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp))
            ListItem(supportingContent = { Text(if (sources.server) "On · connect in M2" else "Off") }) { Text("Music server") }
            ListItem(supportingContent = { Text(if (sources.local) "On" else "Off") }) { Text("Music on this phone") }
            ListItem(supportingContent = { Text(if (sources.audiobookshelf) "On · connect in M2" else "Off") }) { Text("Audiobookshelf") }
            ListItem(supportingContent = { Text("Version ${BuildConfig.VERSION_NAME}") }) { Text("Skald") }
            OutlinedButton(onClick = onReplayWelcome, modifier = Modifier.padding(16.dp)) { Text("Show welcome again") }
        }
    }
}
