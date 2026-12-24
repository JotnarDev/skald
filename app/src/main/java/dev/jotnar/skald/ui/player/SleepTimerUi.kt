package dev.jotnar.skald.ui.player

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.settings.Listening
import dev.jotnar.skald.ui.theme.GoogleSansRounded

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

/** Texto del temporizador activo (cuenta atrás, "End of song"…) o null si está apagado. */
@Composable
fun rememberSleepLabel(): String? {
    val player = LocalPlayer.current
    val state = player.sleep
    val label by produceState(state?.let { sleepLabel(it, player) }, state) {
        while (state != null) { value = sleepLabel(state, player); delay(500) }
        value = null
    }
    return label
}

/**
 * Hoja del temporizador para dormir (lienzo "Sleep timer · shake to add time", aprobado). [chapterEnd]:
 * fin del capítulo actual (segundo del libro), para "End of chapter". Si está en marcha, arriba lo que
 * queda y "+5 min". Con [listening], el interruptor de agitar y cuántos minutos suma.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    chapterEnd: Double?, spoken: Boolean, onDismiss: () -> Unit,
    chapterName: String? = null,
    listening: Listening? = null,
    onListening: (((Listening) -> Listening) -> Unit)? = null,
) {
    val player = LocalPlayer.current
    val state = player.sleep
    val c = MaterialTheme.colorScheme
    val label = rememberSleepLabel()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.surfaceContainer) {
        Text(str(R.string.sleep_timer_2), style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(600)), modifier = Modifier.padding(horizontal = 24.dp))
        Text(
            str(R.string.playback_fades_out_and_pauses_it),
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        if (state != null && state != SleepState.EndOfTrack && label != null) {
            val left = label.removePrefix(str(R.string.chapter))
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
                    .background(c.primary.copy(alpha = 0.12f).compositeOver(c.surfaceContainer), RoundedCornerShape(20.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Bedtime, null, tint = c.primary)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(str(R.string.pausing_in, left), fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp, color = c.primary)
                    Text(
                        (if (state is SleepState.EndOfChapter) str(R.string.at_the_end_of, chapterName ?: str(R.string.the_chapter)) else "") + str(R.string.fades_out_the_last_10_s),
                        fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = { player.extendSleep(5) }) { Text("+5 min") }
            }
        }
        FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MINUTES.forEach { m ->
                FilterChip(selected = false, onClick = { player.sleepIn(m); onDismiss() }, label = { Text(if (m < 60) str(R.string.min, m) else if (m == 60) "1 h" else "${m / 60} h ${m % 60} min") })
            }
            if (spoken && chapterEnd != null) FilterChip(
                selected = state is SleepState.EndOfChapter, onClick = { player.sleepAtChapterEnd(chapterEnd); onDismiss() }, label = { Text(str(R.string.end_of_chapter)) },
            )
            if (!spoken) FilterChip(selected = state == SleepState.EndOfTrack, onClick = { player.sleepAtEndOfTrack(); onDismiss() }, label = { Text(str(R.string.end_of_song)) })
            if (state != null) AssistChip(
                onClick = { player.cancelSleep(); onDismiss() }, label = { Text(str(R.string.turn_off)) },
                leadingIcon = { Icon(Icons.Rounded.BedtimeOff, null, Modifier.size(18.dp)) },
            )
        }
        if (listening != null && onListening != null) {
            ToggleRow(Icons.Outlined.Vibration, str(R.string.shake_to_add_time), str(R.string.while_it_fades_out_shake_the), listening.shake, { on -> onListening { it.copy(shake = on) } })
            if (listening.shake) Row(Modifier.padding(start = 64.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { m ->
                    FilterChip(selected = listening.shakeMinutes == m, onClick = { onListening { it.copy(shakeMinutes = m) } }, label = { Text("+$m min") })
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun sleepLabel(s: SleepState, player: PlayerConnection): String = when (s) {
    is SleepState.Minutes -> formatDuration((s.endsAt - System.currentTimeMillis()).coerceAtLeast(0))
    SleepState.EndOfTrack -> str(R.string.end_of_song)
    is SleepState.EndOfChapter -> {
        val left = ((s.endSec - player.globalSec()) * 1000 / player.speed).toLong().coerceAtLeast(0)
        str(R.string.chapter_2, formatDuration(left))
    }
}
