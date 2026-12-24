package dev.jotnar.skald.ui.player

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import dev.jotnar.skald.ui.components.a11yReorder
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.ui.text.withStyle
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
 * Colas (fase 4, lienzo "Queues", aprobado): dos pestañas, música y libros/podcasts. Cada una guarda lo
 * suyo aunque suene la otra.
 */
@Composable
fun QueueScreen(onClose: () -> Unit, settings: dev.jotnar.skald.data.settings.SettingsStore? = null) {
    val player = LocalPlayer.current
    val graph = androidx.compose.ui.platform.LocalContext.current.graph
    val spoken by graph.spoken.state.collectAsStateWithLifecycle()
    val last by graph.history.last.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { graph.history.load() }
    val musicLive = player.current?.isSpoken == false
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (player.current?.isSpoken == true) 1 else 0) }
    CoverTheme(player.current?.cover) {
        var saveAs by remember { mutableStateOf(false) }
        if (saveAs) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(player.queue.map { it.id }) { saveAs = false }
        Scaffold(topBar = {
            TopAppBar(
                title = { Text(str(R.string.queues)) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = str(R.string.close)) } },
                actions = {
                    if (tab == 0 && musicLive) {
                        val ids = player.queue.map { it.id }
                        if (dev.jotnar.skald.ui.playlists.canAddToPlaylist(ids) && dev.jotnar.skald.ui.playlists.LocalMusic.current != null)
                            IconButton(onClick = { saveAs = true }) { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = str(R.string.save_queue_as_playlist)) }
                        IconButton(onClick = player::toggleShuffle) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = str(R.string.shuffle), tint = if (player.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
            )
        }) { padding ->
            QueueTabs(tab, { tab = it }, settings, Modifier.fillMaxSize().padding(padding))
        }
    }
}

/** Las dos colas con sus pestañas; también en el panel del reproductor en tablet y tele. */
@Composable
fun QueueTabs(tab: Int, onTab: (Int) -> Unit, settings: dev.jotnar.skald.data.settings.SettingsStore?, modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val graph = androidx.compose.ui.platform.LocalContext.current.graph
    val spoken by graph.spoken.state.collectAsStateWithLifecycle()
    val last by graph.history.last.collectAsStateWithLifecycle()
    val musicLive = player.current?.isSpoken == false
    Column(modifier) {
        val musicCount = if (musicLive) player.queue.size else last?.tracks?.size ?: 0
        val spokenCount = (if (spoken.now != null) 1 else 0) + spoken.upNext.size
        androidx.compose.material3.SecondaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            QueueTab(str(R.string.music), musicCount, tab == 0) { onTab(0) }
            QueueTab(str(R.string.books_podcasts), spokenCount, tab == 1) { onTab(1) }
        }
        if (tab == 0) {
            if (musicLive) MusicQueueList(settings)
            else PausedMusic(last, spoken.now?.title ?: player.current?.title)
        } else SpokenQueueTab(spoken)
    }
}

@Composable
private fun QueueTab(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Tab(selected = selected, onClick = onClick, text = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, maxLines = 1)
            if (count > 0) Text("  $count", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    })
}

/** La cola de música que suena: tocar salta, deslizar quita, ☰ reordena (no con aleatorio). */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.MusicQueueList(settings: dev.jotnar.skald.data.settings.SettingsStore?) {
    val haptics = LocalHapticFeedback.current
    val player = LocalPlayer.current
        val list = rememberLazyListState()
        // Copia local para mover filas mientras se arrastra; se sincroniza con el reproductor al soltar.
        var items by remember { mutableStateOf(player.queue) }
        var dragging by remember { mutableStateOf<Int?>(null) } // posición en [items]
        var dragFrom by remember { mutableStateOf<Int?>(null) }
        var offset by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(player.queue) { if (dragging == null) items = player.queue }
        LaunchedEffect(Unit) { player.queue.indexOfFirst { it.current }.takeIf { it > 1 }?.let { list.scrollToItem(it - 1) } }
        val canDrag = !player.shuffle
        run {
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
                            onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); val p = items.indexOfFirst { it.index == q.index }; dragging = p; dragFrom = p; offset = 0f },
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
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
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
                        Modifier.a11yReorder(
                            up = { player.move(player.queue[pos].index, player.queue[pos - 1].index) }.takeIf { canDrag && pos > 0 && pos < player.queue.size },
                            down = { player.move(player.queue[pos].index, player.queue[pos + 1].index) }.takeIf { canDrag && pos < player.queue.lastIndex },
                        ).zIndex(if (isDragged) 1f else 0f)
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

@Composable
private fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val swipe = LocalHapticFeedback.current
    LaunchedEffect(state.targetValue) { if (state.targetValue != SwipeToDismissBoxValue.Settled) swipe.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    SwipeToDismissBox(
        state = state,
        onDismiss = { onRemove() },
        backgroundContent = {
            Row(
                // Solo mientras se desliza: si no, el rojo asoma por las esquinas redondeadas de la fila.
                Modifier.fillMaxSize()
                    .background(if (state.dismissDirection == SwipeToDismissBoxValue.Settled) Color.Transparent else MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
                horizontalArrangement = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) { Icon(Icons.Rounded.Delete, contentDescription = str(R.string.remove), tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) { content() }
}

@Composable
private fun QueueRow(q: QueueItem, handle: Modifier?, live: Boolean = true, onClick: () -> Unit) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = if (q.current) c.primaryContainer.copy(alpha = 0.5f) else c.surface),
        leadingContent = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Cover(q.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp))
                if (q.current) Box(Modifier.size(48.dp).background(c.scrim.copy(alpha = 0.45f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    EqualizerBars(Color.White, live && player.isPlaying)
                }
            }
        },
        supportingContent = { Text(q.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatDuration(q.durationMs), style = MaterialTheme.typography.bodySmall)
                if (handle != null) Icon(Icons.Rounded.DragHandle, contentDescription = str(R.string.reorder), modifier = handle.padding(start = 12.dp).size(28.dp))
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
            Text(str(R.string.mix_from, seed), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (keepGoing) str(R.string.similar_songs_from_your_library_nadds) else str(R.string.similar_songs_from_your_library_nkeep),
                style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = keepGoing, onCheckedChange = onKeepGoing)
    }
}


/** Pestaña Music mientras suena un libro: la cola guardada y "Resume" (lienzo "Queues · music", aprobado). */
@Composable
private fun PausedMusic(last: dev.jotnar.skald.data.history.LastMusic?, listeningTo: String?) {
    val player = LocalPlayer.current
    val switcher = rememberQueueSwitcher()
    val c = MaterialTheme.colorScheme
    if (last == null || last.tracks.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(str(R.string.no_music_yet), color = c.onSurfaceVariant) }
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "paused") {
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp)).background(c.surfaceContainerHigh).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PauseCircle, null, tint = c.onSurfaceVariant)
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(str(R.string.paused_at, formatDuration(last.positionMs)))
                        if (listeningTo != null) {
                            append(str(R.string.while_you_listen_to))
                            withStyle(androidx.compose.ui.text.SpanStyle(color = c.onSurface)) { append(listeningTo) }
                        }
                        append(". ")
                        append(if (last.shuffle || last.repeat != 0) str(R.string.shuffle_and_repeat_are_kept) else str(R.string.it_picks_up_right_there))
                    },
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                androidx.compose.material3.Button(onClick = switcher::toMusic, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp)) {
                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp))
                    Text(str(R.string.resume_2), Modifier.padding(start = 6.dp))
                }
            }
        }
        itemsIndexed(last.tracks, key = { i, t -> "$i:${t.id}" }) { i, t ->
            QueueRow(QueueItem(i, t.id, t.title, t.artist, t.cover, t.durationMs, current = i == last.index), handle = null, live = false) {
                player.resumeMusic(last.copy(index = i, positionMs = 0))
            }
        }
    }
}

/** Pestaña de libros y podcasts: "Now", "Up next" (reordenable) y "Play the next one". */
@Composable
private fun SpokenQueueTab(state: dev.jotnar.skald.data.history.SpokenQueueState) {
    val haptics = LocalHapticFeedback.current
    val player = LocalPlayer.current
    val queue = androidx.compose.ui.platform.LocalContext.current.graph.spoken
    val switcher = rememberQueueSwitcher()
    val c = MaterialTheme.colorScheme
    val list = rememberLazyListState()
    var items by remember { mutableStateOf(state.upNext) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state.upNext) { if (dragging == null) items = state.upNext }
    val base = 3 // "Now", su fila y "Up next" van antes en la lista
    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        item(key = "now-h") { SectionLabel(str(R.string.now)) }
        item(key = "now") {
            val r = state.now
            if (r == null) Text(str(R.string.nothing_yet_play_a_book_or), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            else {
                val live = player.current?.let { it.absItemId == r.itemId && it.absEpisodeId == r.episodeId } == true
                SpokenRow(r, current = true, live = live, starting = switcher.starting == r.key, handle = null) { if (live) player.toggle() else switcher.toSpoken(r) }
            }
        }
        item(key = "next-h") { SectionLabel(str(R.string.up_next)) }
        if (items.isEmpty()) item(key = "next-none") {
            Text(str(R.string.add_episodes_or_books_with_play), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        itemsIndexed(items, key = { _, r -> r.key }) { pos, r ->
            val isDragged = dragging == pos
            val elevation by animateDpAsState(if (isDragged) 8.dp else 0.dp, label = "lift")
            val handle = Modifier.pointerInput(r.key) {
                detectVerticalDragGestures(
                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); val p = items.indexOfFirst { it.key == r.key }; dragging = p; dragFrom = p; offset = 0f },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        offset += dy
                        val cur = dragging ?: return@detectVerticalDragGestures
                        val info = list.layoutInfo.visibleItemsInfo
                        val me = info.firstOrNull { it.index == cur + base } ?: return@detectVerticalDragGestures
                        val center = me.offset + me.size / 2 + offset
                        val target = info.firstOrNull { it.index != cur + base && (it.index - base) in items.indices && center.toInt() in it.offset..(it.offset + it.size) }
                            ?: return@detectVerticalDragGestures
                        items = items.toMutableList().apply { add(target.index - base, removeAt(cur)) }
                        offset += (me.offset - target.offset)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        dragging = target.index - base
                    },
                    onDragEnd = {
                        val from = dragFrom; val to = dragging
                        if (from != null && to != null && from != to) queue.move(from, to)
                        dragging = null; dragFrom = null; offset = 0f
                    },
                    onDragCancel = { dragging = null; dragFrom = null; offset = 0f; items = state.upNext },
                )
            }
            Box(
                Modifier.a11yReorder(
                    up = { queue.move(pos, pos - 1) }.takeIf { pos > 0 },
                    down = { queue.move(pos, pos + 1) }.takeIf { pos < items.lastIndex },
                ).zIndex(if (isDragged) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragged) offset else 0f }
                    .then(if (isDragged) Modifier else Modifier.animateItem()),
            ) {
                Surface(shadowElevation = elevation, color = Color.Transparent) {
                    SwipeToRemove(onRemove = { queue.remove(r.key) }) {
                        SpokenRow(r, current = false, live = false, starting = switcher.starting == r.key, handle = handle) { switcher.toSpoken(r) }
                    }
                }
            }
        }
        item(key = "auto") {
            ListItem(
                modifier = Modifier.padding(top = 6.dp).clickable { queue.setAutoNext(!state.autoNext) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                headlineContent = { Text(str(R.string.play_the_next_one)) },
                supportingContent = { Text(str(R.string.when_a_book_or_episode_ends)) },
                trailingContent = { androidx.compose.material3.Switch(checked = state.autoNext, onCheckedChange = queue::setAutoNext) },
            )
        }
        item(key = "note") {
            Text(str(R.string.each_keeps_its_own_speed_and), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp))
}

@Composable
private fun SpokenRow(r: dev.jotnar.skald.data.history.SpokenRef, current: Boolean, live: Boolean, starting: Boolean, handle: Modifier?, onClick: () -> Unit) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = if (current) c.primaryContainer.copy(alpha = 0.5f) else c.surface),
        leadingContent = {
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Cover(r.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp), if (r.isPodcast) Icons.Rounded.Podcasts else Icons.AutoMirrored.Rounded.MenuBook)
                if (live || starting) Box(Modifier.size(48.dp).background(c.scrim.copy(alpha = 0.45f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    if (starting) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    else EqualizerBars(Color.White, player.isPlaying)
                }
            }
        },
        supportingContent = {
            Text(listOf(r.subtitle, if (r.isPodcast) "episode" else "book").filter { it.isNotBlank() }.joinToString(" · "), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        trailingContent = handle?.let { h -> { Icon(Icons.Rounded.DragHandle, contentDescription = str(R.string.reorder), modifier = h.size(28.dp)) } },
    ) { Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (current) c.primary else c.onSurface) }
}
