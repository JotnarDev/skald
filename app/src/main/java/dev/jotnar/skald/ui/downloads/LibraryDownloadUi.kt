package dev.jotnar.skald.ui.downloads

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.R
import dev.jotnar.skald.core.suspendRunCatching
import dev.jotnar.skald.data.downloads.LibraryDownload
import dev.jotnar.skald.data.downloads.LibraryPlan
import dev.jotnar.skald.l10n.str

/** Margen que se deja libre en el teléfono. */
private const val SPARE_BYTES = 500L * 1024 * 1024

/** El botón "Descargar toda la biblioteca" o, con una cola en marcha, lo que queda y cómo cancelarlo. */
@Composable
fun LibraryDownloadRow(library: LibraryDownload, pending: Int, wifiOnly: Boolean) {
    val preparing by library.preparing.collectAsStateWithLifecycle()
    val missed by library.missed.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        val p = preparing
        if (p != null || pending > 0) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (p != null && p.total > 0) str(R.string.preparing_books, p.done, p.total) else str(R.string.files_left_in_the_queue, pending),
                style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { library.cancel() }) { Text(str(R.string.cancel)) }
        } else Button(onClick = { ask = true }, colors = ButtonDefaults.filledTonalButtonColors(), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.DownloadForOffline, null, Modifier.padding(end = 8.dp).size(20.dp))
            Text(str(R.string.download_whole_library))
        }
        if (missed > 0 && p == null) Text(str(R.string.books_that_couldnt_be_prepared, missed), style = MaterialTheme.typography.bodySmall, color = c.error)
    }
    if (ask) LibraryDialog(library, wifiOnly) { ask = false }
}

/** Antes de empezar: qué se va a bajar, cuánto ocupa y si cabe. */
@Composable
private fun LibraryDialog(library: LibraryDownload, wifiOnly: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var plan by remember { mutableStateOf<LibraryPlan?>(null) }
    var failed by remember { mutableStateOf(false) }
    var music by remember { mutableStateOf(true) }
    var books by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { suspendRunCatching { library.measure() }.onSuccess { plan = it }.onFailure { failed = true } }
    val c = MaterialTheme.colorScheme
    val size = { bytes: Long -> Formatter.formatShortFileSize(context, bytes) }
    val withMusic = music && (plan?.songs ?: 0) > 0
    val withBooks = books && !plan?.books.isNullOrEmpty()
    val bytes = plan?.let { (if (withMusic) it.musicBytes else 0) + (if (withBooks) it.bookBytes else 0) } ?: 0
    val fits = plan?.let { bytes + SPARE_BYTES <= it.free } ?: false
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.download_whole_library)) },
        text = {
            val p = plan
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    failed -> Text(str(R.string.couldnt_read_your_library))
                    p == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.padding(end = 16.dp).size(24.dp))
                        Text(str(R.string.reading_your_library))
                    }
                    p.songs == 0 && p.books.isEmpty() -> Text(str(R.string.everything_is_already_downloaded))
                    else -> {
                        if (p.songs > 0) Choice(str(R.string.music), str(R.string.songs_and_size, p.songs, size(p.musicBytes)), music) { music = it }
                        if (p.books.isNotEmpty()) Choice(str(R.string.audiobooks), str(R.string.books_and_size, p.books.size, size(p.bookBytes)), books) { books = it }
                        Text(str(R.string.free_on_this_phone, size(p.free)), style = MaterialTheme.typography.bodySmall)
                        if (!fits) Text(str(R.string.it_doesnt_fit_on_this_phone), style = MaterialTheme.typography.bodySmall, color = c.error)
                        if (wifiOnly) Text(str(R.string.only_over_wifi_as_set), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        Text(str(R.string.podcasts_are_not_included), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            plan?.let { p ->
                if (p.songs > 0 || p.books.isNotEmpty()) TextButton(enabled = fits && (withMusic || withBooks), onClick = { library.start(p, withMusic, withBooks); onDismiss() }) {
                    Text(str(R.string.download_everything))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

@Composable
private fun Choice(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null, Modifier.padding(end = 16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
