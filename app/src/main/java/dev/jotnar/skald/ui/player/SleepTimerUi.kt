package dev.jotnar.skald.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BedtimeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.music.formatDuration
import kotlinx.coroutines.delay

private val MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)

/**
 * Botón del temporizador para dormir: luna, y con el temporizador activo la cuenta atrás.
 * [chapterEnd]: fin del capítulo actual (segundo del libro), para "End of chapter".
 */
@Composable
fun SleepTimerButton(chapterEnd: Double?, spoken: Boolean) {
    val player = LocalPlayer.current
    var open by remember { mutableStateOf(false) }
    val state = player.sleep
    val label by produceState(sleepLabel(state, player), state) {
        while (true) { value = sleepLabel(state, player); delay(500) }
    }
    TextButton(onClick = { open = true }) {
        Icon(Icons.Rounded.Bedtime, contentDescription = null)
        Spacer(Modifier.size(8.dp))
        AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "sleep") { Text(it) }
    }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Text("Sleep timer", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp))
        Text(
            "Playback fades out and pauses. It keeps counting even if you close Skald.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        FlowRow(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MINUTES.forEach { m ->
                FilterChip(selected = false, onClick = { player.sleepIn(m); open = false }, label = { Text(if (m < 60) "$m min" else if (m == 60) "1 h" else "${m / 60} h ${m % 60} min") })
            }
            if (spoken && chapterEnd != null) FilterChip(
                selected = state is SleepState.EndOfChapter, onClick = { player.sleepAtChapterEnd(chapterEnd); open = false }, label = { Text("End of chapter") },
            )
            if (!spoken) FilterChip(selected = state == SleepState.EndOfTrack, onClick = { player.sleepAtEndOfTrack(); open = false }, label = { Text("End of song") })
            if (state != null) AssistChip(
                onClick = { player.cancelSleep(); open = false }, label = { Text("Turn off") },
                leadingIcon = { Icon(Icons.Rounded.BedtimeOff, null, Modifier.size(18.dp)) },
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun sleepLabel(s: SleepState?, player: PlayerConnection): String = when (s) {
    null -> "Sleep"
    is SleepState.Minutes -> formatDuration((s.endsAt - System.currentTimeMillis()).coerceAtLeast(0))
    SleepState.EndOfTrack -> "End of song"
    is SleepState.EndOfChapter -> {
        val left = ((s.endSec - player.globalSec()) * 1000 / player.speed).toLong().coerceAtLeast(0)
        "Chapter · ${formatDuration(left)}"
    }
}
