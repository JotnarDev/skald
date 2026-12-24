package dev.jotnar.skald.ui.books

import dev.jotnar.skald.l10n.L10n
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.LocalSkaldColors
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.Progress

/** "3 h 12 min", "45 min", "<1 min". */
fun spokenDuration(sec: Double): String {
    val m = (sec / 60).toInt()
    return when {
        m >= 60 -> "${m / 60} h ${m % 60} min"
        m >= 1 -> str(R.string.min, m)
        else -> "<1 min"
    }
}

fun remaining(totalSec: Double, p: Progress?): String = when {
    p == null || p.currentSec <= 0 -> spokenDuration(totalSec)
    p.finished -> str(R.string.finished)
    else -> spokenDuration((totalSec - p.currentSec).coerceAtLeast(0.0)) + str(R.string.left_2)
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

/** Barra de progreso fina y redondeada del lienzo (pista + relleno animado). */
@Composable
fun SlimProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, track: Color = MaterialTheme.colorScheme.outlineVariant) {
    val c = MaterialTheme.colorScheme
    val shown by animateFloatAsState(fraction.coerceIn(0f, 1f), MaterialTheme.motionScheme.slowEffectsSpec(), label = "slim")
    Box(modifier.fillMaxWidth().height(height).background(track, RoundedCornerShape(height))) {
        Box(Modifier.fillMaxWidth(shown).height(height).background(c.primary, RoundedCornerShape(height)))
    }
}

/** Chip de filtro (36 dp, radio 10): el elegido relleno con ✓, los demás con borde. */
@Composable
fun SkaldChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surface, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "chip")
    Surface(
        onClick = onClick, shape = RoundedCornerShape(10.dp), color = bg,
        contentColor = if (selected) c.onPrimaryContainer else c.onSurfaceVariant,
        border = BorderStroke(1.dp, if (selected) c.primaryContainer else c.outlineVariant),
        modifier = Modifier.height(36.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(selected) { Icon(Icons.Rounded.Check, null, Modifier.padding(end = 6.dp).size(18.dp)) }
            Text(label, fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(550))
        }
    }
}

/**
 * Botón redondo con borde para reproducir un episodio: play, pausa si suena, indicador al abrir
 * y ✓ verde si ya se escuchó.
 */
@Composable
fun OutlinedPlay(playing: Boolean, starting: Boolean, finished: Boolean, size: Dp = 44.dp, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = CircleShape, color = Color.Transparent, contentColor = c.primary,
        border = BorderStroke(1.dp, c.outlineVariant), modifier = Modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                when { starting -> 0; playing -> 1; finished -> 2; else -> 3 },
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith fadeOut() }, label = "outlinedPlay",
            ) { st ->
                when (st) {
                    0 -> LoadingIndicator(Modifier.size(28.dp))
                    1 -> Icon(Icons.Rounded.Pause, contentDescription = str(R.string.pause))
                    2 -> Icon(Icons.Rounded.Check, contentDescription = str(R.string.play_again), tint = LocalSkaldColors.current.success, modifier = Modifier.size(22.dp))
                    else -> Icon(Icons.Rounded.PlayArrow, contentDescription = str(R.string.play))
                }
            }
        }
    }
}

/** "Today", "Yesterday", "Dec 8" (o con año si no es este). */
fun relativeDate(ms: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val today = java.time.LocalDate.now(zone)
    return when (d) {
        today -> str(R.string.today)
        today.minusDays(1) -> str(R.string.yesterday)
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern(str(if (d.year == today.year) R.string.date_pattern_day else R.string.date_pattern_day_year), L10n.locale))
    }
}

/** "4 h 20 m" para las fichas (más corto que [spokenDuration]). */
fun hm(sec: Double): String {
    val m = (sec / 60).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} m" else str(R.string.min, m)
}

/**
 * Audiobookshelf ya no acepta la sesión (el refresh token caducó o se cerró desde el servidor): en vez
 * de fallar en silencio, se pide volver a entrar. Se ve encima de Inicio, Audiobooks y Podcasts.
 */
@androidx.compose.runtime.Composable
fun SignInAgainCard(onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(onClick = onSignIn, shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = c.errorContainer, contentColor = c.onErrorContainer,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
        androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Login, null)
            androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                androidx.compose.material3.Text(str(R.string.audiobookshelf_signed_you_out), style = MaterialTheme.typography.titleSmall)
                androidx.compose.material3.Text(str(R.string.your_progress_is_kept_on_this), style = MaterialTheme.typography.bodySmall)
            }
            androidx.compose.material3.Text(str(R.string.sign_in), style = MaterialTheme.typography.labelLarge)
        }
    }
}
