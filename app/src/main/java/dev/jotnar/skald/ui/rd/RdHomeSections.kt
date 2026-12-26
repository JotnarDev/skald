package dev.jotnar.skald.ui.rd

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.R
import dev.jotnar.skald.data.settings.HomeLayout
import dev.jotnar.skald.data.settings.HomeSection
import dev.jotnar.skald.data.settings.SettingsStore
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.ui.components.a11yReorder
import kotlinx.coroutines.launch

private fun label(s: HomeSection) = str(
    when (s) {
        HomeSection.MostPlayed -> R.string.most_played
        HomeSection.Continue -> R.string.continue_label
        HomeSection.Replay -> R.string.home_section_replay
        HomeSection.Mixes -> R.string.made_for_you
        HomeSection.Discover -> R.string.albums_to_discover
        HomeSection.Because -> R.string.home_section_because
        HomeSection.Added -> R.string.recently_added
        HomeSection.Books -> R.string.your_books
        HomeSection.Episodes -> R.string.new_episodes
    },
)

/** Ajustes: ordenar (arrastrando) y ocultar las secciones de Inicio. */
@Composable
fun RdHomeSections(settings: SettingsStore, onBack: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val saved by settings.homeLayout.collectAsStateWithLifecycle(initialValue = null)
    var layout by remember { mutableStateOf(HomeLayout()) }
    LaunchedEffect(saved) { saved?.let { layout = it } }
    var dragging by remember { mutableStateOf<HomeSection?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { 64.dp.toPx() }
    val current by rememberUpdatedState(layout)
    fun save(next: HomeLayout) { layout = next; scope.launch { settings.setHomeLayout(next) } }

    // Surface y no solo un fondo: fija el color del texto.
    Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                RdIconButton(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back), onBack, Modifier.padding(start = 12.dp, top = 8.dp), bg = c.s2)
                RdH1(str(R.string.home_sections_title))
                Text(str(R.string.home_sections_hint), style = rd(14), color = c.onv, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp))
                layout.order.forEachIndexed { pos, s ->
                    key(s) {
                        val dragged = dragging == s
                        val name = label(s)
                        val on = s !in layout.hidden
                        Box(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(64.dp).padding(bottom = 4.dp)
                                .zIndex(if (dragged) 1f else 0f).graphicsLayer { translationY = if (dragged) offset else 0f }
                                .a11yReorder(
                                    up = { save(current.move(s, pos - 1)) }.takeIf { pos > 0 },
                                    down = { save(current.move(s, pos + 1)) }.takeIf { pos < layout.order.lastIndex },
                                ),
                        ) {
                            Surface(shape = RoundedCornerShape(16.dp), color = if (dragged) c.s3 else c.s2, modifier = Modifier.fillMaxSize()) {
                                Row(Modifier.padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        Modifier.size(48.dp).semantics { contentDescription = str(R.string.reorder_2, name) }.pointerInput(s) {
                                            detectVerticalDragGestures(
                                                onDragStart = { dragging = s; offset = 0f },
                                                onDragEnd = { dragging = null; offset = 0f; scope.launch { settings.setHomeLayout(current) } },
                                                onDragCancel = { dragging = null; offset = 0f },
                                            ) { change, dy ->
                                                change.consume()
                                                offset += dy
                                                val at = current.order.indexOf(s)
                                                val to = when {
                                                    offset > step / 2 && at < current.order.lastIndex -> at + 1
                                                    offset < -step / 2 && at > 0 -> at - 1
                                                    else -> return@detectVerticalDragGestures
                                                }
                                                offset += (at - to) * step
                                                layout = current.move(s, to)
                                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            }
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.DragHandle, null, tint = c.onv) }
                                    Text(name, style = rd(16, 600), color = if (on) c.onSurface else c.onv, maxLines = 1, modifier = Modifier.weight(1f))
                                    Switch(on, { save(current.show(s, it)) }, Modifier.semantics { contentDescription = name })
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = { save(HomeLayout()) }, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 24.dp)) { Text(str(R.string.reset)) }
            }
        }
    }
}
