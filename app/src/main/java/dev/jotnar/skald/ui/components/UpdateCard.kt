package dev.jotnar.skald.ui.components

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.jotnar.skald.data.update.Update

/** Tarjeta de Inicio "Skald x is available". Sirve igual con el dedo y con el mando de la tele. */
@Composable
fun UpdateCard(update: Update, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth().background(c.surfaceContainerHigh, RoundedCornerShape(24.dp)).padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(Icons.Rounded.Update, contentDescription = null, tint = c.primary, modifier = Modifier.size(28.dp))
            Column {
                Text(str(R.string.skald_is_available, update.version), style = MaterialTheme.typography.titleMedium)
                Text(str(R.string.you_have, update.current), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            val later = remember { MutableInteractionSource() }
            val get = remember { MutableInteractionSource() }
            TextButton(onClick = onDismiss, interactionSource = later, modifier = Modifier.focusFrame(later, CircleShape)) { Text(str(R.string.not_now)) }
            Button(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, update.page.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: ActivityNotFoundException) {
                        // Muchas teles no traen navegador.
                        Toast.makeText(context, str(R.string.no_browser_here_get_it_at, update.page.removePrefix("https://")), Toast.LENGTH_LONG).show()
                    }
                },
                interactionSource = get, modifier = Modifier.focusFrame(get, CircleShape),
            ) { Text(str(R.string.download_2)) }
        }
    }
}
