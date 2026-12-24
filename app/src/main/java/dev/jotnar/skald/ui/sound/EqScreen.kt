package dev.jotnar.skald.ui.sound

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.eq.AutoEqEntry
import dev.jotnar.skald.data.eq.DeviceProfile
import dev.jotnar.skald.data.eq.EqFilter
import dev.jotnar.skald.data.eq.EqPreset
import dev.jotnar.skald.data.eq.FilterType
import dev.jotnar.skald.data.eq.Presets
import dev.jotnar.skald.data.eq.parseParametricEq
import dev.jotnar.skald.data.eq.responseDb
import dev.jotnar.skald.data.eq.safePreamp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private const val F_MIN = 20.0
private const val F_MAX = 20_000.0
private const val DB = 15.0

fun hzText(f: Double) = if (f >= 1000) "${"%.1f".format(f / 1000).removeSuffix(".0")} kHz" else str(R.string.hz, f.roundToInt())
fun dbText(v: Double) = (if (v > 0) "+" else if (v < 0) "−" else "") + "%.1f dB".format(abs(v))

/** Ecualizador paramétrico (lienzo "Equalizer", aprobado). Al tocar un ajuste que no es "Custom" se crea "Custom" a partir de él. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqScreen(graph: AppGraph, onBack: () -> Unit, onDevices: () -> Unit) {
    val state by graph.eq.state.collectAsStateWithLifecycle()
    val c = MaterialTheme.colorScheme
    val preset = state.selectedPreset
    var search by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) } // índice del filtro; -1 = nuevo
    var preamp by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<EqPreset?>(null) }
    fun edit(p: EqPreset) {
        graph.eq.save(if (p.id == Presets.CUSTOM) p else p.copy(id = Presets.CUSTOM, name = str(R.string.custom), source = null))
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(str(R.string.equalizer)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) } },
            actions = { Switch(checked = state.enabled, onCheckedChange = graph.eq::setEnabled, modifier = Modifier.padding(end = 16.dp)) },
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "card") {
                val device = state.currentDevice
                Surface(onClick = { search = true }, shape = RoundedCornerShape(16.dp), color = c.surfaceContainerHigh, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Headphones, null, tint = c.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(preset.source ?: str(R.string.preset), device?.let { str(R.string.on_device, deviceText(it.name)) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Rounded.Search, contentDescription = str(R.string.find_your_headphones), tint = c.onSurfaceVariant)
                    }
                }
                // La salida actual tiene su propio ajuste: lo de aquí no suena ahora.
                if (device?.eq != null) Text(
                    str(R.string.device_uses, deviceText(device.name), if (device.eq == DeviceProfile.OFF) str(R.string.no_equalizer) else state.preset(device.eq)?.name ?: str(R.string.its_own_setting)),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).clickable(onClick = onDevices),
                )
            }
            item(key = "curve") {
                EqCurve(preset, state.enabled, Modifier.padding(start = 12.dp, end = 20.dp, top = 12.dp).fillMaxWidth().height(220.dp)) { i, f ->
                    edit(preset.copy(filters = preset.filters.mapIndexed { j, old -> if (j == i) f else old }))
                }
            }
            item(key = "chips") {
                val chips = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(state.selected) { state.presets.indexOfFirst { it.id == state.selected }.takeIf { it >= 0 }?.let { chips.animateScrollToItem(it) } }
                LazyRow(state = chips, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.presets, key = { it.id }) { p ->
                        FilterChip(
                            selected = state.selected == p.id, onClick = { graph.eq.select(p.id) },
                            label = { Text(p.name, maxLines = 1) },
                            leadingIcon = if (p.source != null) ({ Icon(Icons.Rounded.Headphones, null, Modifier.size(18.dp)) }) else null,
                        )
                    }
                    item(key = "find") {
                        FilterChip(selected = false, onClick = { search = true }, label = { Text(str(R.string.find_headphones)) }, leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) })
                    }
                }
            }
            item(key = "preamp") {
                ListItem(
                    modifier = Modifier.clickable { preamp = true },
                    leadingContent = { Icon(Icons.Rounded.Tune, null) },
                    headlineContent = { Text(str(R.string.preamp)) },
                    supportingContent = { Text(str(R.string.keeps_the_boosts_from_clipping)) },
                    trailingContent = { Text(dbText(preset.preamp), style = MaterialTheme.typography.bodyMedium) },
                )
            }
            item(key = "filters-h") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(str(R.string.filters), style = MaterialTheme.typography.titleSmall, color = c.primary, modifier = Modifier.weight(1f))
                    // Los del usuario (Custom, AutoEq, archivos) se pueden borrar.
                    if (Presets.builtIn.none { it.id == preset.id }) TextButton(onClick = { deleting = preset }) { Text(str(R.string.delete_4, preset.name), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            // Ordenados por frecuencia (los índices siguen siendo los del ajuste).
            items(preset.filters.withIndex().sortedBy { it.value.freq }, key = { "f${it.index}" }) { (i, f) ->
                Row(Modifier.fillMaxWidth().clickable { editing = i }.padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.type.label, Modifier.width(92.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    Text(hzText(f.freq), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(dbText(f.gain), color = if (f.gain > 0) c.primary else c.onSurface, style = MaterialTheme.typography.bodyMedium)
                    Text("Q ${"%.2f".format(f.q)}", Modifier.width(72.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            if (preset.filters.size < 10) item(key = "add") {
                TextButton(onClick = { editing = -1 }, modifier = Modifier.padding(start = 12.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(str(R.string.add_filter), Modifier.padding(start = 6.dp))
                }
            }
            item(key = "note") {
                Text(str(R.string.drag_a_point_to_change_it), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
        }
    }

    if (search) AutoEqSheet(graph) { search = false }
    editing?.let { i ->
        val f = preset.filters.getOrNull(i) ?: EqFilter(FilterType.Peak, 1000.0, 0.0, 1.0)
        FilterDialog(f, canDelete = i >= 0, onDismiss = { editing = null }, onDelete = {
            edit(preset.copy(filters = preset.filters.filterIndexed { j, _ -> j != i })); editing = null
        }) { nf ->
            edit(preset.copy(filters = if (i >= 0) preset.filters.mapIndexed { j, old -> if (j == i) nf else old } else preset.filters + nf)); editing = null
        }
    }
    if (preamp) PreampDialog(preset, onDismiss = { preamp = false }) { v -> edit(preset.copy(preamp = v)); preamp = false }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(str(R.string.delete_5, p.name)) },
            confirmButton = { TextButton(onClick = { graph.eq.delete(p.id); deleting = null }) { Text(str(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(str(R.string.cancel)) } },
        )
    }
}

/** Curva (escala logarítmica 20 Hz–20 kHz, ±15 dB) con un punto por filtro que se arrastra (frecuencia y ganancia). */
@Composable
private fun EqCurve(preset: EqPreset, enabled: Boolean, modifier: Modifier, onFilter: (Int, EqFilter) -> Unit) {
    val c = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = c.outline)
    val touch = with(LocalDensity.current) { 28.dp.toPx() }
    // Mientras se arrastra, se ve en local; se guarda al soltar.
    var live by remember(preset) { mutableStateOf(preset) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    val left = 34f
    val pad = with(LocalDensity.current) { 22.dp.toPx() }
    Canvas(modifier.pointerInput(preset) {
        fun xOf(f: Double) = left + ((log10(f) - log10(F_MIN)) / (log10(F_MAX) - log10(F_MIN))).toFloat() * (size.width - left)
        fun yOf(db: Double) = (size.height - pad) / 2f - (db / DB).toFloat() * (size.height - pad) / 2f
        fun fOf(x: Float) = 10.0.pow(log10(F_MIN) + ((x - left) / (size.width - left)).coerceIn(0f, 1f) * (log10(F_MAX) - log10(F_MIN)))
        fun dbOf(y: Float) = (((size.height - pad) / 2f - y) / ((size.height - pad) / 2f) * DB).coerceIn(-DB, DB)
        detectDragGestures(
            onDragStart = { o ->
                dragging = live.filters.withIndex().minByOrNull { (_, f) -> (Offset(xOf(f.freq), yOf(f.gain)) - o).getDistance() }
                    ?.takeIf { (_, f) -> (Offset(xOf(f.freq), yOf(f.gain)) - o).getDistance() < touch * 1.5f }?.index
            },
            onDrag = { change, _ ->
                val i = dragging ?: return@detectDragGestures
                change.consume()
                val f = live.filters[i]
                val nf = f.copy(freq = (fOf(change.position.x)).let { (it * 10).roundToInt() / 10.0 }, gain = (dbOf(change.position.y) * 10).roundToInt() / 10.0)
                live = live.copy(filters = live.filters.mapIndexed { j, o -> if (j == i) nf else o })
            },
            onDragEnd = { dragging?.let { onFilter(it, live.filters[it]) }; dragging = null },
            onDragCancel = { dragging = null; live = preset },
        )
    }) {
        val h = size.height - pad
        fun xOf(f: Double) = left + ((log10(f) - log10(F_MIN)) / (log10(F_MAX) - log10(F_MIN))).toFloat() * (size.width - left)
        fun yOf(db: Double) = h / 2f - (db / DB).toFloat() * h / 2f
        for (db in listOf(12.0, 6.0, 0.0, -6.0, -12.0)) {
            drawLine(if (db == 0.0) c.outlineVariant else c.surfaceContainerHighest, Offset(left, yOf(db)), Offset(size.width, yOf(db)), 1.5f)
            drawText(measurer, (if (db > 0) "+" else "") + db.toInt(), Offset(0f, yOf(db) - 7.sp.toPx()), labelStyle)
        }
        for ((f, l) in listOf(50.0 to "50", 100.0 to "100", 500.0 to "500", 1000.0 to "1k", 5000.0 to "5k", 10000.0 to "10k")) {
            drawLine(c.surfaceContainerHighest, Offset(xOf(f), 0f), Offset(xOf(f), h), 1.5f)
            drawText(measurer, l, Offset(xOf(f) - 8f, h + 4f), labelStyle)
        }
        val path = Path()
        for (i in 0..160) {
            val f = F_MIN * (F_MAX / F_MIN).pow(i / 160.0)
            // La forma de los filtros (el preamp va aparte, en su fila).
            val y = yOf(live.copy(preamp = 0.0).responseDb(f).coerceIn(-DB, DB))
            if (i == 0) path.moveTo(xOf(f), y) else path.lineTo(xOf(f), y)
        }
        val line = if (enabled) c.primary else c.outline
        drawPath(path, line, style = Stroke(3.dp.toPx()))
        live.filters.forEachIndexed { i, f ->
            val o = Offset(xOf(f.freq), yOf(f.gain.coerceIn(-DB, DB)))
            drawCircle(c.primaryContainer, if (dragging == i) 11.dp.toPx() else 8.dp.toPx(), o)
            drawCircle(line, if (dragging == i) 11.dp.toPx() else 8.dp.toPx(), o, style = Stroke(2.5.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDialog(f: EqFilter, canDelete: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (EqFilter) -> Unit) {
    var type by remember { mutableStateOf(f.type) }
    var logF by remember { mutableStateOf(log10(f.freq).toFloat()) }
    var gain by remember { mutableStateOf(f.gain.toFloat()) }
    var q by remember { mutableStateOf(f.q.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.filter)) },
        text = {
            Column {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    FilterType.entries.forEachIndexed { i, t ->
                        SegmentedButton(selected = type == t, onClick = { type = t }, shape = SegmentedButtonDefaults.itemShape(i, FilterType.entries.size)) {
                            Text(t.label.replace(" shelf", ""), maxLines = 1)
                        }
                    }
                }
                Text(str(R.string.frequency, hzText(10.0.pow(logF.toDouble()))), Modifier.padding(top = 16.dp))
                Slider(logF, { logF = it }, valueRange = log10(F_MIN).toFloat()..log10(F_MAX).toFloat())
                Text(str(R.string.gain, dbText((gain * 10).roundToInt() / 10.0)))
                Slider(gain, { gain = it }, valueRange = -15f..15f)
                Text("Q · ${"%.2f".format(q)}")
                Slider(q, { q = it }, valueRange = 0.1f..10f)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(EqFilter(type, (10.0.pow(logF.toDouble()) * 10).roundToInt() / 10.0, (gain * 10).roundToInt() / 10.0, (q * 100).roundToInt() / 100.0)) }) { Text(str(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (canDelete) TextButton(onClick = onDelete) { Text(str(R.string.delete)) }
                TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun PreampDialog(p: EqPreset, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var v by remember { mutableStateOf(p.preamp.toFloat()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.preamp)) },
        text = {
            Column {
                Text(str(R.string.lowers_everything_a_little_so_the, dbText((v * 10).roundToInt() / 10.0)))
                Slider(v, { v = it }, valueRange = -15f..0f)
                TextButton(onClick = { v = p.safePreamp().toFloat() }) { Text(str(R.string.set_automatically)) }
            }
        },
        confirmButton = { TextButton(onClick = { onSave((v * 10).roundToInt() / 10.0) }) { Text(str(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/** "Find your headphones" (lienzo "AutoEQ search", aprobado): AutoEq solo al buscar, o un archivo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoEqSheet(graph: AppGraph, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AutoEqEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(300)
        loading = true; error = null
        suspendRunCatching { graph.autoEq.search(query) }.onSuccess { results = it }.onFailure { error = str(R.string.couldnt_reach_autoeq, it.message ?: it.javaClass.simpleName) }
        loading = false
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = suspendRunCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.removeSuffix(" ParametricEQ")?.takeIf { it.isNotBlank() } ?: str(R.string.imported)
        val p = text?.let { parseParametricEq(it, "file:$name", name, str(R.string.file)) }
        if (p == null) Toast.makeText(context, str(R.string.that_file_has_no_filters), Toast.LENGTH_SHORT).show()
        else { graph.eq.save(p); Toast.makeText(context, str(R.string.using, name), Toast.LENGTH_SHORT).show(); onDismiss() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Text(str(R.string.find_your_headphones), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, placeholder = { Text(str(R.string.brand_and_model)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = if (loading) ({ CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }) else null,
                shape = RoundedCornerShape(28.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            )
            error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 24.dp)) }
            LazyColumn(Modifier.fillMaxWidth().height(320.dp)) {
                items(results, key = { it.path }) { e ->
                    ListItem(
                        modifier = Modifier.clickable(enabled = picking == null) {
                            picking = e.path
                            scope.launch {
                                suspendRunCatching { graph.autoEq.profile(e) }
                                    .onSuccess { graph.eq.save(it); Toast.makeText(context, str(R.string.using_2, e.name), Toast.LENGTH_SHORT).show(); onDismiss() }
                                    .onFailure { error = str(R.string.couldnt_get_that_profile, it.message ?: it.javaClass.simpleName) }
                                picking = null
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        leadingContent = { if (picking == e.path) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else Icon(Icons.Rounded.Headphones, null) },
                        headlineContent = { Text(e.name) },
                        supportingContent = { Text(e.source) },
                    )
                }
            }
            ListItem(
                modifier = Modifier.clickable { importer.launch(arrayOf("text/plain", "application/octet-stream", "*/*")) },
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                leadingContent = { Icon(Icons.Rounded.UploadFile, null) },
                headlineContent = { Text(str(R.string.import_a_file)) },
                supportingContent = { Text(str(R.string.parametriceq_txt_from_autoeq_or_equalizer)) },
            )
            Row(
                Modifier.padding(16.dp).fillMaxWidth().background(c.surfaceContainerHighest, RoundedCornerShape(16.dp)).padding(14.dp),
            ) {
                Icon(Icons.Rounded.Public, null, tint = c.primary, modifier = Modifier.size(20.dp))
                Text(
                    str(R.string.profiles_come_from_the_autoeq_project),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}
