package dev.jotnar.skald.ui.player

import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.layout.Column
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.CoverTheme

/**
 * Cola de reproducción: la actual resaltada; tocar salta, deslizar quita, y el asa ☰ reordena
 * arrastrando (con el modo aleatorio el orden lo decide el reproductor, así que no se arrastra).
 */
@Composable
fun QueueScreen(onClose: () -> Unit, settings: dev.jotnar.skald.data.settings.SettingsStore? = null) {
    val player = LocalPlayer.current
    CoverTheme(player.current?.cover) {
        val list = rememberLazyListState()
        // Copia local para mover filas mientras se arrastra; se sincroniza con el reproductor al soltar.
        var items by remember { mutableStateOf(player.queue) }
        var dragging by remember { mutableStateOf<Int?>(null) } // posición en [items]
        var dragFrom by remember { mutableStateOf<Int?>(null) }
        var offset by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(player.queue) { if (dragging == null) items = player.queue }
        LaunchedEffect(Unit) { player.queue.indexOfFirst { it.current }.takeIf { it > 1 }?.let { list.scrollToItem(it - 1) } }
        val canDrag = !player.shuffle
        var saveAs by remember { mutableStateOf(false) }
        if (saveAs) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(items.map { it.id }) { saveAs = false }

        Scaffold(topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Queue · ${items.size} song${if (items.size == 1) "" else "s"}",
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close") } },
                actions = {
                    val ids = items.map { it.id }
                    if (dev.jotnar.skald.ui.playlists.canAddToPlaylist(ids) && dev.jotnar.skald.ui.playlists.LocalMusic.current != null)
                        IconButton(onClick = { saveAs = true }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "Save queue as playlist") }
                    IconButton(onClick = player::toggleShuffle) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (player.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
            )
        }) { padding ->
            if (items.isEmpty()) { Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { Text("Nothing in the queue") }; return@Scaffold }
            Column(Modifier.fillMaxSize().padding(padding)) {
            // Lienzo "Queue · mix that keeps going" (aprobado): fuera de la lista para no mover las filas al arrastrar.
            val seed = player.current?.mixSeed
            if (seed != null && settings != null) {
                val music by settings.music.collectAsStateWithLifecycle(initialValue = dev.jotnar.skald.data.settings.MusicPrefs())
                val scope = rememberCoroutineScope()
                MixCard(seed, music.mixKeepGoing) { on -> scope.launch { settings.setMusic { it.copy(mixKeepGoing = on) } } }
            }
            LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f)) {
                itemsIndexed(items, key = { _, q -> "${q.index}:${q.id}" }) { pos, q ->
                    val isDragged = dragging == pos
                    val elevation by animateDpAsState(if (isDragged) 8.dp else 0.dp, label = "lift")
                    // La clave no puede ser la posición: cambia al arrastrar y cortaría el gesto.
                    val handle = Modifier.pointerInput(q.index, canDrag) {
                        if (!canDrag) return@pointerInput
                        detectVerticalDragGestures(
                            onDragStart = { val p = items.indexOfFirst { it.index == q.index }; dragging = p; dragFrom = p; offset = 0f },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                offset += dy
                                val cur = dragging ?: return@detectVerticalDragGestures
                                val info = list.layoutInfo.visibleItemsInfo
                                val me = info.firstOrNull { it.index == cur } ?: return@detectVerticalDragGestures
                                val center = me.offset + me.size / 2 + offset
                                val target = info.firstOrNull { it.index != cur && center.toInt() in it.offset..(it.offset + it.size) } ?: return@detectVerticalDragGestures
                                // Intercambia en la copia local y compensa el desplazamiento.
                                items = items.toMutableList().apply { add(target.index, removeAt(cur)) }
                                offset += (me.offset - target.offset)
                                dragging = target.index
                            },
                            onDragEnd = {
                                val from = dragFrom; val to = dragging
                                if (from != null && to != null && from != to) player.move(player.queue[from].index, player.queue[to].index)
                                dragging = null; dragFrom = null; offset = 0f
                            },
                            onDragCancel = { dragging = null; dragFrom = null; offset = 0f; items = player.queue },
                        )
                    }
                    val row: @Composable () -> Unit = {
                        QueueRow(q, handle.takeIf { canDrag }) { player.jumpTo(q.index) }
                    }
                    Box(
                        Modifier.zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragged) offset else 0f }
                            .then(if (isDragged) Modifier else Modifier.animateItem()),
                    ) {
                        Surface(shadowElevation = elevation, color = Color.Transparent) {
                            if (q.current) row() else SwipeToRemove(onRemove = { player.removeAt(q.index) }, content = row)
                        }
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        onDismiss = { onRemove() },
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 24.dp),
                horizontalArrangement = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) { Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) { content() }
}

@Composable
private fun QueueRow(q: QueueItem, handle: Modifier?, onClick: () -> Unit) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = if (q.current) c.primaryContainer.copy(alpha = 0.5f) else c.surface),
        leadingContent = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Cover(q.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp))
                if (q.current) Box(Modifier.size(48.dp).background(c.scrim.copy(alpha = 0.45f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    EqualizerBars(Color.White, player.isPlaying)
                }
            }
        },
        supportingContent = { Text(q.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration(q.durationMs), style = MaterialTheme.typography.bodySmall)
                if (handle != null) Icon(Icons.Rounded.DragHandle, contentDescription = "Reorder", modifier = handle.padding(start = 12.dp).size(28.dp))
            }
        },
    ) { Text(q.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (q.current) c.primary else c.onSurface) }
}



/** Tarjeta del mix: de qué salió y "Keep it going". */
@Composable
private fun MixCard(seed: String, keepGoing: Boolean, onKeepGoing: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp).fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(c.primaryContainer.copy(alpha = 0.35f))
            .clickable { onKeepGoing(!keepGoing) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Radio, null, tint = c.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("Mix from $seed", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (keepGoing) "Similar songs from your library\nAdds more when 3 are left" else "Similar songs from your library\nKeep it going is off",
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = keepGoing, onCheckedChange = onKeepGoing)
    }
}
