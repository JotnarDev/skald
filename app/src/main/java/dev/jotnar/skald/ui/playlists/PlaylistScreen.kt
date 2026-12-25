@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.playlists

import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import dev.jotnar.skald.ui.components.a11yReorder
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.PlaylistDetail
import dev.jotnar.skald.data.music.Track
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.music.TrackRow
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.music.formatLong
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.theme.CoverTheme
import kotlinx.coroutines.launch

class PlaylistViewModel(private val repo: MusicRepository, private val id: String, val offline: dev.jotnar.skald.data.downloads.OfflineController? = null) : ViewModel() {
    var state by mutableStateOf<Loadable<PlaylistDetail>>(Loadable.Loading); private set
    var deleted by mutableStateOf(false); private set
    /** Mensaje breve tras una edición ("Saved", "Couldn't save…"). */
    var message by mutableStateOf<String?>(null)

    init {
        load(first = true)
        viewModelScope.launch {
            repo.playlistsChanged.collect {
                if (it == id && !deleted) {
                    load(first = false)
                    // Guardada sin conexión: que el teléfono siga a la lista nueva.
                    offline?.takeIf { o -> id in o.rules.state.value.playlists }?.runNow()
                }
            }
        }
    }

    fun load(first: Boolean = true) = viewModelScope.launch {
        if (first) state = Loadable.Loading
        state = suspendRunCatching { repo.playlist(id)?.let { Loadable.Ready(it) } ?: Loadable.Failed(str(R.string.playlist_not_found)) }
            .getOrElse { if (first) Loadable.Failed(it.message ?: str(R.string.couldnt_load_the_playlist)) else state }
    }

    fun save(tracks: List<Track>) = viewModelScope.launch {
        suspendRunCatching { repo.savePlaylistSongs(id, tracks.map { it.id }) }
            .onSuccess { message = str(R.string.playlist_saved) }.onFailure { message = str(R.string.couldnt_save_the_playlist) }
    }

    fun rename(name: String) = viewModelScope.launch {
        suspendRunCatching { repo.renamePlaylist(id, name) }.onFailure { message = str(R.string.couldnt_rename_the_playlist) }
    }

    fun delete() = viewModelScope.launch {
        suspendRunCatching { repo.deletePlaylist(id) }.onSuccess { deleted = true }.onFailure { message = str(R.string.couldnt_delete_the_playlist) }
    }
}

/**
 * Lista de reproducción: portada, nombre, Play / Shuffle y canciones. Las propias se pueden
 * renombrar, borrar y editar (arrastrar ☰ para ordenar, ⊖ para quitar, y guardar).
 */
@Composable
fun PlaylistScreen(vm: PlaylistViewModel, onBack: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val detail = (vm.state as? Loadable.Ready)?.value
    var editing by remember { mutableStateOf<List<Track>?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.deleted) { if (vm.deleted) onBack() }
    LaunchedEffect(vm.message) { vm.message?.let { snack.showSnackbar(it); vm.message = null } }
    BackHandler(enabled = editing != null) { editing = null }

    CoverTheme(detail?.playlist?.cover, dark = true) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            snackbarHost = { SnackbarHost(snack) },
            topBar = {
                TopAppBar(
                    title = { if (editing != null) Text(str(R.string.edit_playlist)) },
                    navigationIcon = {
                        if (editing != null) IconButton(onClick = { editing = null }) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.cancel_editing)) }
                        else IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) }
                    },
                    actions = {
                        val e = editing
                        if (e != null) TextButton(onClick = {
                            if (e.map { it.id } != detail?.tracks?.map { it.id }) vm.save(e)
                            editing = null
                        }) { Text(str(R.string.save)) }
                        else if (detail?.playlist?.editable == true) Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.playlist_options)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(str(R.string.edit_songs)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                    enabled = detail.tracks.isNotEmpty(), onClick = { menu = false; editing = detail.tracks })
                                DropdownMenuItem(text = { Text(str(R.string.rename)) }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; renaming = true })
                                DropdownMenuItem(text = { Text(str(R.string.delete_playlist)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; confirmDelete = true })
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
            bottomBar = { if (editing == null) bottomBar() },
        ) { padding ->
            when (val s = vm.state) {
                Loadable.Loading -> CenteredLoading(Modifier.padding(padding))
                is Loadable.Failed -> ErrorMessage(s.message, { vm.load() }, Modifier.padding(padding))
                is Loadable.Ready -> {
                    val e = editing
                    if (e != null) EditList(e, padding) { editing = it }
                    else PlaylistContent(s.value, padding, onAlbum, onArtist, vm.offline)
                }
            }
        }
    }
    if (renaming && detail != null) NameDialog(str(R.string.rename_playlist), detail.playlist.name, str(R.string.rename), { renaming = false }) { renaming = false; vm.rename(it) }
    if (confirmDelete && detail != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(str(R.string.delete_2, detail.playlist.name)) },
        text = { Text(str(R.string.the_playlist_is_deleted_from_your)) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text(str(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun PlaylistContent(d: PlaylistDetail, padding: PaddingValues, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, offline: dev.jotnar.skald.data.downloads.OfflineController?) {
    val player = LocalPlayer.current
    val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val rules by (offline?.rules?.state ?: kotlinx.coroutines.flow.MutableStateFlow(dev.jotnar.skald.data.downloads.OfflineState())).collectAsStateWithLifecycle()
    val kept = d.playlist.id in rules.playlists
    val done by (downloads?.completed ?: kotlinx.coroutines.flow.MutableStateFlow(emptySet())).collectAsStateWithLifecycle()
    val group = dev.jotnar.skald.ui.components.rememberDownload(dev.jotnar.skald.data.downloads.Downloads.playlistGroup(d.playlist.id))
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val head = entrance(0, m.slowSpatialSpec())
    val rest = entrance(120, m.defaultSpatialSpec())
    val p = d.playlist
    LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(p.cover, Modifier.size(240.dp).rise(head.value, px).shadow(24.dp, RoundedCornerShape(32.dp)), RoundedCornerShape(32.dp), Icons.AutoMirrored.Rounded.QueueMusic)
                Spacer(Modifier.height(20.dp))
                Text(p.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center, modifier = Modifier.rise(rest.value, px))
                p.comment?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp).rise(rest.value, px))
                }
                Text(
                    listOfNotNull(songs(d.tracks.size), formatLong((d.tracks.sumOf { it.durationMs } / 1000).toInt()).takeIf { d.tracks.isNotEmpty() },
                        p.owner?.takeIf { !p.editable }?.let { str(R.string.by_owner, it) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).rise(rest.value, px),
                )
                Row(Modifier.padding(vertical = 20.dp).rise(rest.value, px), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { player.play(d.tracks) }, enabled = d.tracks.isNotEmpty(), modifier = Modifier.height(52.dp).widthIn(min = 150.dp)) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(str(R.string.play))
                    }
                    FilledTonalButton(onClick = { player.play(d.tracks, shuffled = true) }, enabled = d.tracks.isNotEmpty(), modifier = Modifier.height(52.dp).widthIn(min = 150.dp)) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text(str(R.string.shuffle))
                    }
                }
                if (offline != null && d.tracks.isNotEmpty()) dev.jotnar.skald.ui.offline.KeepOfflineCard(
                    on = kept,
                    status = dev.jotnar.skald.ui.offline.keepOfflineStatus(
                        kept, d.tracks.count { it.id in done }, d.tracks.size,
                        android.text.format.Formatter.formatShortFileSize(context, group?.bytes ?: 0L), rules.playlists[d.playlist.id] ?: 0L,
                    ),
                    onChange = { offline.keepPlaylist(d.playlist.id, it) },
                    modifier = Modifier.padding(bottom = 8.dp).rise(rest.value, px),
                )
                if (d.tracks.isEmpty()) Text(
                    str(R.string.no_songs_yet_add_songs_from),
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Una lista puede repetir canción: la clave lleva la posición.
        itemsIndexed(d.tracks, key = { i, t -> "$i:${t.id}" }) { i, t ->
            Box(Modifier.rise(rest.value, px)) {
                TrackRow(t, playing = player.current?.id == t.id, isPlayingNow = player.isPlaying, showCover = true,
                    onClick = { player.play(d.tracks, i) }, onAlbum = onAlbum, onArtist = onArtist,
                    offline = if (kept && t.uri.startsWith("http")) t.id in done else null)
            }
        }
    }
}

/** Edición local: arrastrar ☰ para ordenar y ⊖ para quitar. Nada llega al servidor hasta "Save". */
@Composable
private fun EditList(tracks: List<Track>, padding: PaddingValues, onChange: (List<Track>) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val list = rememberLazyListState()
    // Cada fila lleva una clave estable (posición original) para que el gesto no se corte al moverla.
    var rows by remember { mutableStateOf(tracks.mapIndexed { i, t -> i to t }) }
    var dragging by remember { mutableStateOf<Int?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    fun publish() = onChange(rows.map { it.second })

    LazyColumn(state = list, contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Text(str(R.string.drag_to_reorder_tap_to_remove),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        }
        itemsIndexed(rows, key = { _, r -> r.first }) { pos, (key, t) ->
            val isDragged = dragging == pos
            val elevation by animateDpAsState(if (isDragged) 8.dp else 0.dp, label = "lift")
            val handle = Modifier.pointerInput(key) {
                detectVerticalDragGestures(
                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); dragging = rows.indexOfFirst { it.first == key }; offset = 0f },
                    onVerticalDrag = { change, dy ->
                        change.consume()
                        offset += dy
                        val cur = dragging ?: return@detectVerticalDragGestures
                        val info = list.layoutInfo.visibleItemsInfo
                        // +1: la primera fila de la lista es el texto de ayuda.
                        val me = info.firstOrNull { it.index == cur + 1 } ?: return@detectVerticalDragGestures
                        val center = me.offset + me.size / 2 + offset
                        val target = info.firstOrNull { it.index != cur + 1 && it.index > 0 && center.toInt() in it.offset..(it.offset + it.size) } ?: return@detectVerticalDragGestures
                        rows = rows.toMutableList().apply { add(target.index - 1, removeAt(cur)) }
                        offset += (me.offset - target.offset)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        dragging = target.index - 1
                    },
                    onDragEnd = { dragging = null; offset = 0f; publish() },
                    onDragCancel = { dragging = null; offset = 0f },
                )
            }
            Box(Modifier.a11yReorder(
                up = { rows = rows.toMutableList().apply { add(pos - 1, removeAt(pos)) }; publish() }.takeIf { pos > 0 },
                down = { rows = rows.toMutableList().apply { add(pos + 1, removeAt(pos)) }; publish() }.takeIf { pos < rows.lastIndex },
            ).zIndex(if (isDragged) 1f else 0f).graphicsLayer { translationY = if (isDragged) offset else 0f }
                .then(if (isDragged) Modifier else Modifier.animateItem())) {
                Surface(shadowElevation = elevation, color = MaterialTheme.colorScheme.surface) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            IconButton(onClick = { rows = rows.filterNot { it.first == key }; publish() }) {
                                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = str(R.string.remove_2, t.title), tint = MaterialTheme.colorScheme.error)
                            }
                        },
                        supportingContent = { Text("${t.artist} · ${formatDuration(t.durationMs)}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Icon(Icons.Rounded.DragHandle, contentDescription = str(R.string.reorder_2, t.title), modifier = handle.size(28.dp)) },
                    ) { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}
