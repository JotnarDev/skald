package dev.jotnar.skald.ui.sound

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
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
    d.eq?.let { if (it == DeviceProfile.OFF) str(R.string.no_eq) else preset(it)?.name },
    d.levelling?.let { if (it == Levelling.Off) str(R.string.no_levelling_2) else str(R.string.levelling_device, it.label.lowercase()) },
    d.crossfade?.let { if (it == 0) str(R.string.no_crossfade) else str(R.string.crossfade_s, it) },
).joinToString(" · ").ifEmpty { str(R.string.general_settings_2) }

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
            title = { Text(str(R.string.sound_by_device)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) } },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Text(str(R.string.each_output_keeps_its_own_equalizer),
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp))
            }
            if (now != null) {
                item { Label(str(R.string.playing_on)) }
                item { DeviceRow(now, state.summary(now), true) { open = now.key } }
            }
            if (others.isNotEmpty()) {
                item { Label(str(R.string.seen_before)) }
                items(others, key = { it.key }) { d -> DeviceRow(d, state.summary(d), false) { open = d.key } }
            }
            item {
                Text(str(R.string.new_outputs_start_with_your_general), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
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
        headlineContent = { Text(deviceText(d.name)) },
        supportingContent = { Text("${deviceText(d.kind)} · $summary") },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DeviceSheet(graph: AppGraph, state: EqState, d: DeviceProfile, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text(deviceText(d.name), style = MaterialTheme.typography.titleLarge)
            Text(deviceText(d.kind), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            @Composable fun group(title: String, content: @Composable () -> Unit) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            }
            @Composable fun chip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
            group(str(R.string.equalizer)) {
                chip(str(R.string.general), d.eq == null) { graph.eq.updateDevice(d.key) { it.copy(eq = null) } }
                chip(str(R.string.off), d.eq == DeviceProfile.OFF) { graph.eq.updateDevice(d.key) { it.copy(eq = DeviceProfile.OFF) } }
                state.presets.forEach { p -> chip(p.name, d.eq == p.id) { graph.eq.updateDevice(d.key) { it.copy(eq = p.id) } } }
            }
            group(str(R.string.volume_levelling)) {
                chip(str(R.string.general), d.levelling == null) { graph.eq.updateDevice(d.key) { it.copy(levelling = null) } }
                Levelling.entries.forEach { l -> chip(l.label, d.levelling == l) { graph.eq.updateDevice(d.key) { it.copy(levelling = l) } } }
            }
            group(str(R.string.crossfade)) {
                chip(str(R.string.general), d.crossfade == null) { graph.eq.updateDevice(d.key) { it.copy(crossfade = null) } }
                listOf(0, 2, 4, 6, 8, 12).forEach { s -> chip(if (s == 0) str(R.string.off) else "$s s", d.crossfade == s) { graph.eq.updateDevice(d.key) { it.copy(crossfade = s) } } }
            }
            if (d.key != state.current) TextButton(onClick = { graph.eq.forget(d.key); onDismiss() }, modifier = Modifier.padding(top = 12.dp)) { Text(str(R.string.forget_this_output)) }
            Text(" ", Modifier.padding(bottom = 16.dp))
        }
    }
}
