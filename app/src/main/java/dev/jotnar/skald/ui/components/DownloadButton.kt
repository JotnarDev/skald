@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.components

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.data.downloads.DownloadGroup
import dev.jotnar.skald.data.downloads.Downloads

val LocalDownloads = staticCompositionLocalOf<Downloads?> { null }

/** Estado de descarga de un álbum, libro o episodio (null = no descargado). */
@Composable
fun rememberDownload(group: String): DownloadGroup? {
    val d = LocalDownloads.current ?: return null
    val groups by d.groups.collectAsStateWithLifecycle()
    return groups.firstOrNull { it.group == group }
}

/**
 * Descargar → progreso ondulado (tocar cancela) → descargado (tocar ofrece borrar). Si algo falló,
 * tocar vuelve a intentarlo.
 */
@Composable
fun DownloadButton(group: String, what: String, modifier: Modifier = Modifier, onDownload: () -> Unit) {
    val downloads = LocalDownloads.current ?: return
    val state = rememberDownload(group)
    var confirm by remember { mutableStateOf(false) }
    val phase = when {
        state == null -> 0
        state.complete -> 2
        state.failed > 0 && state.done + state.failed == state.total -> 3
        else -> 1
    }
    AnimatedContent(phase, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith fadeOut() }, label = "dl", modifier = modifier) { p ->
        when (p) {
            0 -> IconButton(onClick = onDownload) { Icon(Icons.Rounded.Download, contentDescription = str(R.string.download, what)) }
            1 -> IconButton(onClick = { downloads.remove(group) }) {
                Box(contentAlignment = Alignment.Center) {
                    val progress = state?.progress ?: 0f
                    if (progress > 0f) CircularWavyProgressIndicator(progress = { progress }, modifier = Modifier.size(32.dp))
                    else CircularWavyProgressIndicator(Modifier.size(32.dp))
                    Icon(Icons.Rounded.Stop, contentDescription = str(R.string.cancel_download), Modifier.size(16.dp))
                }
            }
            2 -> FilledTonalIconButton(onClick = { confirm = true }) { Icon(Icons.Rounded.DownloadDone, contentDescription = str(R.string.downloaded_remove_download)) }
            else -> IconButton(onClick = { downloads.remove(group); onDownload() }) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = str(R.string.download_failed_try_again), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(str(R.string.remove_download)) },
        text = { Text(str(R.string.youll_need_a_connection_to_play, what)) },
        confirmButton = { TextButton(onClick = { confirm = false; downloads.remove(group) }) { Text(str(R.string.remove)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(str(R.string.cancel)) } },
    )
}
