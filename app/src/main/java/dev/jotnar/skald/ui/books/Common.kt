package dev.jotnar.skald.ui.books

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.Progress

/** "3 h 12 min", "45 min", "<1 min". */
fun spokenDuration(sec: Double): String {
    val m = (sec / 60).toInt()
    return when {
        m >= 60 -> "${m / 60} h ${m % 60} min"
        m >= 1 -> "$m min"
        else -> "<1 min"
    }
}

fun remaining(totalSec: Double, p: Progress?): String = when {
    p == null || p.currentSec <= 0 -> spokenDuration(totalSec)
    p.finished -> "Finished"
    else -> spokenDuration((totalSec - p.currentSec).coerceAtLeast(0.0)) + " left"
}

@Composable
fun ProgressLine(p: Progress?, modifier: Modifier = Modifier) {
    if (p == null || p.fraction <= 0.0) return
    LinearProgressIndicator(
        progress = { p.fraction.toFloat().coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(4.dp),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        drawStopIndicator = {},
    )
}
