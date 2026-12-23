package dev.jotnar.skald.ui.playlists

import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.ui.theme.SkaldShapes
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.Playlist
import dev.jotnar.skald.data.music.SRV
import dev.jotnar.skald.ui.components.Cover
import kotlinx.coroutines.launch

/** Repositorio de música para menús que viven en cualquier pantalla (⋮ de canción, cola). */
val LocalMusic = staticCompositionLocalOf<MusicRepository?> { null }

/** ¿Se pueden añadir estas canciones a una lista del servidor? (las del teléfono, no). */
fun canAddToPlaylist(ids: List<String>) = ids.any { it.startsWith(SRV) }

/**
 * Hoja "Add to playlist": las listas propias del servidor y "New playlist". Solo cambia el
 * servidor cuando el usuario elige una lista o crea una nueva.
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AddToPlaylistSheet(trackIds: List<String>, onDismiss: () -> Unit) {
    val repo = LocalMusic.current ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lists by remember { mutableStateOf<List<Playlist>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        suspendRunCatching { repo.playlists().filter { it.editable } }.onSuccess { lists = it }.onFailure { failed = true }
    }
    fun done(message: String) { Toast.makeText(context, message, Toast.LENGTH_SHORT).show(); onDismiss() }
    fun add(p: Playlist) = scope.launch {
        suspendRunCatching { repo.addToPlaylist(p.id, trackIds) }
            .onSuccess { done(if (trackIds.size == 1) "Added to ${p.name}" else "${trackIds.size} songs added to ${p.name}") }
            .onFailure { done("Couldn't add to ${p.name}") }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text("Add to playlist", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            ListItem(
                modifier = Modifier.clickable { naming = true },
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                leadingContent = {
                    Surface(Modifier.size(48.dp), RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Rounded.Add, null, Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                },
            ) { Text("New playlist") }
            when {
                failed -> Text("Couldn't load your playlists.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.error)
                lists == null -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally).padding(16.dp))
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(lists!!, key = { it.id }) { p ->
                        ListItem(
                            modifier = Modifier.clickable { add(p) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                            leadingContent = { Cover(p.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp), Icons.AutoMirrored.Rounded.QueueMusic) },
                            supportingContent = { Text(songs(p.songCount)) },
                        ) { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }
    }
    if (naming) NameDialog(title = "New playlist", initial = "", confirm = "Create", onDismiss = { naming = false }) { name ->
        naming = false
        scope.launch {
            suspendRunCatching { repo.createPlaylist(name, trackIds) }
                .onSuccess { done("Created $name") }
                .onFailure { done("Couldn't create the playlist") }
        }
    }
}

fun songs(n: Int) = if (n == 1) "1 song" else "$n songs"

/** Diálogo con un campo de texto para el nombre de una lista. */
@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it }, label = { Text("Name") }, singleLine = true, shape = SkaldShapes.field, modifier = Modifier.fillMaxWidth().focusRequester(focus))
        },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
