package dev.jotnar.skald.ui.player

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.SkaldApplication
import dev.jotnar.skald.data.history.SpokenRef
import dev.jotnar.skald.ui.theme.GoogleSans
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

val Context.graph: AppGraph get() = (applicationContext as SkaldApplication).graph

/**
 * Cambio entre la cola de música y la de libros y podcasts (fase 4). Volver a la música retoma la
 * canción, el segundo, el aleatorio y la repetición; volver al libro abre su sesión en Audiobookshelf
 * (igual que tocar Play), que la retoma donde iba.
 */
class QueueSwitcher(private val context: Context, private val player: PlayerConnection, private val scope: CoroutineScope) {
    private val graph = context.graph
    var starting by mutableStateOf<String?>(null); private set

    fun toMusic() {
        scope.launch {
            val last = graph.history.load()
            if (last == null || last.tracks.isEmpty()) toast(str(R.string.no_music_to_go_back_to)) else player.resumeMusic(last)
        }
    }

    fun toSpoken(ref: SpokenRef? = graph.spoken.state.value.now) {
        ref ?: return
        if (starting != null) return
        starting = ref.key
        scope.launch {
            suspendRunCatching { graph.books.startSession(ref.itemId, ref.episodeId) }
                .onSuccess { s ->
                    if (s == null || s.tracks.isEmpty()) toast(str(R.string.this_item_has_no_playable_audio))
                    else player.playSession(s, graph.settings.sound(ref.itemId).first().speed)
                }
                .onFailure { toast(str(R.string.couldnt_start_playback_2, it.message ?: it.javaClass.simpleName)) }
            starting = null
        }
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

@Composable
fun rememberQueueSwitcher(): QueueSwitcher {
    val context = LocalContext.current
    val player = LocalPlayer.current
    val scope = rememberCoroutineScope()
    return remember(player) { QueueSwitcher(context, player, scope) }
}

/** Píldora "Music | Book" de la cabecera del reproductor (lienzo "Book player · switch", aprobado). */
@Composable
fun QueueSwitch(music: Boolean, podcast: Boolean, onMusic: () -> Unit, onSpoken: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(21.dp), color = c.surfaceContainerHighest) {
        Row(Modifier.padding(3.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Segment(str(R.string.music), Icons.Rounded.MusicNote, music) { if (!music) onMusic() }
            Segment(if (podcast) str(R.string.podcast) else str(R.string.book), if (podcast) Icons.Rounded.Podcasts else Icons.AutoMirrored.Rounded.MenuBook, !music) { if (music) onSpoken() }
        }
    }
}

@Composable
private fun Segment(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primary else c.surfaceContainerHighest, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "seg")
    val fg = if (selected) c.onPrimary else c.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(18.dp), color = bg, contentColor = fg,
        modifier = Modifier.height(36.dp).selectable(selected, role = Role.Tab, onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp))
            Text(label, fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/** "Play next" y "Add to Up next" para un menú desplegable (lienzo "Episode menu", aprobado). */
@Composable
fun UpNextItems(ref: SpokenRef, onDone: () -> Unit) {
    val context = LocalContext.current
    val queue = context.graph.spoken
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(str(R.string.play_next), color = c.primary) },
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = c.primary) },
        onClick = { onDone(); queue.add(ref, next = true); Toast.makeText(context, str(R.string.plays_next), Toast.LENGTH_SHORT).show() },
    )
    androidx.compose.material3.DropdownMenuItem(
        text = { Text(str(R.string.add_to_up_next), color = c.primary) },
        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, tint = c.primary) },
        onClick = { onDone(); queue.add(ref, next = false); Toast.makeText(context, str(R.string.added_to_up_next), Toast.LENGTH_SHORT).show() },
    )
}

/** Botón ⋮ con [UpNextItems] (filas de episodio). */
@Composable
fun UpNextMenu(ref: SpokenRef) {
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        androidx.compose.material3.IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) { UpNextItems(ref) { open = false } }
    }
}
