package dev.jotnar.skald.ui.sound

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.eq.DeviceProfile
import dev.jotnar.skald.data.eq.EqState
import dev.jotnar.skald.data.settings.Levelling

fun kindIcon(kind: String): ImageVector = when (kind) {
    "USB" -> Icons.Rounded.Usb
    "Wired" -> Icons.Rounded.Headset
    "Bluetooth" -> Icons.Rounded.Bluetooth
    "Built-in" -> Icons.Rounded.Speaker
    else -> Icons.Rounded.Headphones
}

/** Lo que cambia una salida, en pocas palabras ("Bass boost · Track · 4 s"), o "General settings". */
fun EqState.summary(d: DeviceProfile): String = listOfNotNull(
    d.eq?.let { if (it == DeviceProfile.OFF) "No EQ" else preset(it)?.name },
    d.levelling?.let { if (it == Levelling.Off) "No levelling" else "Levelling ${it.name.lowercase()}" },
    d.crossfade?.let { if (it == 0) "No crossfade" else "Crossfade $it s" },
).joinToString(" · ").ifEmpty { "General settings" }

/** "Sound by device" (lienzo aprobado): cada salida guarda su ecualizador, nivelado y crossfade. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(graph: AppGraph, onBack: () -> Unit) {
    val state by graph.eq.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf<String?>(null) }
    val now = state.currentDevice
    val others = state.devices.filter { it.key != state.current }.sortedByDescending { it.lastSeen }
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Sound by device") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text("Each output keeps its own equalizer, levelling and crossfade. Skald switches when you connect.",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            }
            if (now != null) {
                item { Label("Playing on") }
                item { DeviceRow(now, state.summary(now), true) { open = now.key } }
            }
            if (others.isNotEmpty()) {
                item { Label("Seen before") }
                items(others, key = { it.key }) { d -> DeviceRow(d, state.summary(d), false) { open = d.key } }
            }
            item {
                Text("New outputs start with your general settings.", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
            }
        }
    }
    open?.let { key -> state.devices.firstOrNull { it.key == key }?.let { d -> DeviceSheet(graph, state, d) { open = null } } }
}

@Composable
private fun Label(t: String) = Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp))

@Composable
private fun DeviceRow(d: DeviceProfile, summary: String, now: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = if (now) c.primaryContainer.copy(alpha = 0.4f) else c.surface),
        leadingContent = { Icon(kindIcon(d.kind), null, tint = if (now) c.primary else c.onSurfaceVariant) },
        headlineContent = { Text(d.name) },
        supportingContent = { Text("${d.kind} · $summary") },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DeviceSheet(graph: AppGraph, state: EqState, d: DeviceProfile, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(d.name, style = MaterialTheme.typography.titleLarge)
            Text(d.kind, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            @Composable fun group(title: String, content: @Composable () -> Unit) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            }
            @Composable fun chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
            group("Equalizer") {
                chip("General", d.eq == null) { graph.eq.updateDevice(d.key) { it.copy(eq = null) } }
                chip("Off", d.eq == DeviceProfile.OFF) { graph.eq.updateDevice(d.key) { it.copy(eq = DeviceProfile.OFF) } }
                state.presets.forEach { p -> chip(p.name, d.eq == p.id) { graph.eq.updateDevice(d.key) { it.copy(eq = p.id) } } }
            }
            group("Volume levelling") {
                chip("General", d.levelling == null) { graph.eq.updateDevice(d.key) { it.copy(levelling = null) } }
                Levelling.entries.forEach { l -> chip(l.name, d.levelling == l) { graph.eq.updateDevice(d.key) { it.copy(levelling = l) } } }
            }
            group("Crossfade") {
                chip("General", d.crossfade == null) { graph.eq.updateDevice(d.key) { it.copy(crossfade = null) } }
                listOf(0, 2, 4, 6, 8, 12).forEach { s -> chip(if (s == 0) "Off" else "$s s", d.crossfade == s) { graph.eq.updateDevice(d.key) { it.copy(crossfade = s) } } }
            }
            if (d.key != state.current) TextButton(onClick = { graph.eq.forget(d.key); onDismiss() }, modifier = Modifier.padding(top = 12.dp)) { Text("Forget this output") }
            Text(" ", Modifier.padding(bottom = 16.dp))
        }
    }
}
