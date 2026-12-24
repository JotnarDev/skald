package dev.jotnar.skald.ui.offline

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.downloads.PodcastRule
import dev.jotnar.skald.data.downloads.Storage
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.LocalSkaldColors

/** Texto de calidad: "Original" o "128 kbps". */
fun qualityText(kbps: Int) = if (kbps <= 0) str(R.string.original) else "$kbps kbps"

/** "3 songs · 30 min", "Off"… */
fun aheadText(songs: Int, minutes: Int): String = when {
    songs <= 0 && minutes <= 0 -> str(R.string.off)
    minutes <= 0 -> plural(R.plurals.songs, songs)
    songs <= 0 -> str(R.string.minutes_short, minutes)
    else -> plural(R.plurals.songs, songs) + " · " + str(R.string.minutes_short, minutes)
}

fun mbText(mb: Int) = if (mb >= 1024) str(R.string.gb, mb / 1024) else str(R.string.mb, mb)

/** "just now", "40 min ago", "2 h ago", "3 d ago". */
fun agoText(at: Long, now: Long = System.currentTimeMillis()): String {
    val min = (now - at).coerceAtLeast(0) / 60_000
    return when {
        min < 1 -> str(R.string.just_now)
        min < 60 -> str(R.string.min_ago, min)
        min < 24 * 60 -> str(R.string.h_ago, min / 60)
        else -> str(R.string.d_ago, min / (24 * 60))
    }
}

/** "synced 2 h ago" / "waiting to sync". */
fun syncedText(at: Long): String = if (at <= 0) str(R.string.waiting_to_sync) else str(R.string.synced_ago, agoText(at))

/** Barra de espacio: descargas (primario), caché (teal) y el resto. */
@Composable
fun StorageBar(s: Storage, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val teal = LocalSkaldColors.current.podcast
    val total = (s.downloads + s.cache + s.free).coerceAtLeast(1L).toFloat()
    // Un mínimo visible para que lo pequeño no desaparezca.
    fun w(b: Long) = if (b <= 0) 0f else (b / total).coerceAtLeast(0.02f)
    Row(modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(c.surfaceContainerHighest), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (s.downloads > 0) Box(Modifier.weight(w(s.downloads)).fillMaxHeight().background(c.primary))
        if (s.cache > 0) Box(Modifier.weight(w(s.cache)).fillMaxHeight().background(teal))
        Box(Modifier.weight((1f - w(s.downloads) - w(s.cache)).coerceAtLeast(0.01f)).fillMaxHeight())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(items: List<Pair<String, Color>>) {
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items.forEach { (t, col) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(col))
                Text(t, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Tarjeta "Skald uses 7.3 GB" (Ajustes) o solo barra y leyenda (Descargas, [header] = false). */
@Composable
fun StorageCard(s: Storage?, modifier: Modifier = Modifier, header: Boolean = true, onClick: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    fun size(b: Long) = Formatter.formatShortFileSize(ctx, b)
    Surface(
        color = c.surfaceContainer, shape = RoundedCornerShape(24.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(24.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (header) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                Text(if (s == null) str(R.string.skald_storage) else str(R.string.skald_uses, size(s.downloads + s.cache)), fontFamily = GoogleSans, fontWeight = FontWeight(600), fontSize = 15.sp, modifier = Modifier.weight(1f))
                s?.let { Text(str(R.string.free_on_phone, size(it.free)), fontFamily = GoogleSans, fontSize = 12.sp, color = c.onSurfaceVariant) }
            }
            if (s == null) StorageBar(Storage(0, 0, 0, 1))
            else {
                StorageBar(s)
                val teal = LocalSkaldColors.current.podcast
                Legend(
                    listOf(
                        str(R.string.downloads_2, size(s.downloads)) to c.primary,
                        (if (header) str(R.string.cache_of, size(s.cache), mbText((s.cacheLimit / (1024 * 1024)).toInt())) else str(R.string.cache, size(s.cache))) to teal,
                        (if (header) str(R.string.free) else "${size(s.free)} free") to c.outline,
                    ),
                )
            }
        }
    }
}

/** Fila con radio (diálogos de Ajustes). */
@Composable
private fun RadioRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private val QUALITIES get() = listOf(
    0 to str(R.string.flac_or_mp3_as_stored_up),
    320 to str(R.string.about_140_mb_per_hour),
    192 to str(R.string.about_85_mb_per_hour),
    128 to str(R.string.about_58_mb_per_hour_sounds),
    96 to str(R.string.about_43_mb_per_hour),
)

/** Lienzo "Streaming quality on mobile data" (aprobado); también para Wi-Fi. */
@Composable
fun QualityDialog(mobile: Boolean, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var choice by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (mobile) Icons.Rounded.SignalCellularAlt else Icons.Rounded.Wifi, null) },
        title = { Text(if (mobile) str(R.string.streaming_on_mobile_data) else str(R.string.streaming_on_wi_fi), textAlign = TextAlign.Center) },
        text = {
            Column {
                Text(str(R.string.lower_quality_saves_data_downloads_always), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
                QUALITIES.forEach { (k, sub) -> RadioRow(qualityText(k), sub, choice == k) { choice = k } }
                Row(
                    Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(str(R.string.seeking_inside_a_converted_song_can), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(choice) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/** "Get ahead": canciones siguientes y minutos de libro o podcast. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AheadDialog(songs: Int, minutes: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    var s by remember { mutableIntStateOf(songs) }
    var m by remember { mutableIntStateOf(minutes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.get_ahead)) },
        text = {
            Column {
                Text(str(R.string.saved_while_you_listen_so_music),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(str(R.string.music), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 3, 5, 10).forEach { v -> FilterChip(selected = s == v, onClick = { s = v }, label = { Text(if (v == 0) str(R.string.off) else str(R.string.next_2, v)) }) }
                }
                Text(str(R.string.audiobooks_and_podcasts), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 15, 30, 60).forEach { v -> FilterChip(selected = m == v, onClick = { m = v }, label = { Text(if (v == 0) str(R.string.off) else str(R.string.min_3, v)) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(s, m) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/** Tope de la caché de streaming. */
@Composable
fun CacheLimitDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var choice by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(str(R.string.cache_limit)) },
        text = {
            Column {
                Text(str(R.string.when_its_full_the_oldest_is), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                listOf(512, 1024, 2048, 5120, 10240).forEach { v -> RadioRow(mbText(v), null, choice == v) { choice = v } }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(choice) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

/** Lienzo "Playlist · keep offline" (aprobado): tarjeta con interruptor y estado de la sincronización. */
@Composable
fun KeepOfflineCard(on: Boolean, status: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.primaryContainer.copy(alpha = 0.35f))
            .clickable { onChange(!on) }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.OfflinePin, null, tint = c.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(str(R.string.keep_offline), fontFamily = GoogleSans, fontWeight = FontWeight(600), fontSize = 15.sp, lineHeight = 20.sp, color = c.onSurface)
            Text(status, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = onChange)
    }
}

/** Estado de "Keep offline" bajo el título. */
fun keepOfflineStatus(on: Boolean, done: Int, total: Int, bytes: String, syncedAt: Long): String =
    if (!on) str(R.string.download_this_playlist_and_keep_it)
    else str(R.string.of_songs_nnew_songs_download_removed, done, total, bytes, syncedText(syncedAt))

/** Lienzo "Podcast · auto-download" (aprobado). Se muestra dentro del tema teal de podcasts. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AutoDownloadSheet(title: String, rule: PodcastRule?, lastCheck: Long, onDevice: Int, onDeviceBytes: String, wifiOnly: Boolean, onChange: (PodcastRule?) -> Unit, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val keep = rule?.keep ?: 0
    val deleteFinished = rule?.deleteFinished ?: true
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainerLow) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(str(R.string.auto_download), style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(600)))
                    Text(title, fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = str(R.string.close)) }
            }
            Text(str(R.string.new_episodes_are_saved_on_this), fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp,
                color = c.onSurfaceVariant, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp))
            Text(str(R.string.keep_downloaded), fontFamily = GoogleSans, fontWeight = FontWeight(600), fontSize = 14.sp, color = c.primary,
                modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
            FlowRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 3, 5).forEach { v ->
                    FilterChip(
                        selected = keep == v,
                        onClick = { onChange(if (v == 0) null else PodcastRule(v, deleteFinished)) },
                        label = { Text(if (v == 0) str(R.string.off) else str(R.string.latest, v)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.primaryContainer, selectedLabelColor = c.onPrimaryContainer),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clickable(enabled = keep > 0) { onChange(PodcastRule(keep, !deleteFinished)) }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Delete, null, tint = c.onSurfaceVariant)
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(str(R.string.delete_when_finished), fontFamily = GoogleSans, fontSize = 16.sp)
                    Text(str(R.string.frees_space_once_you_have_listened), fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant)
                }
                Switch(checked = deleteFinished, enabled = keep > 0, onCheckedChange = { onChange(PodcastRule(keep, it)) })
            }
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(c.primaryContainer.copy(alpha = 0.3f)).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Schedule, null, tint = c.primary)
                val last = if (lastCheck > 0) str(R.string.last_check, agoText(lastCheck)) else ""
                Text(
                    str(if (wifiOnly) R.string.checked_daily_wifi else R.string.checked_daily) + "$last · " + plural(R.plurals.episodes_on_phone, onDevice) + if (onDevice > 0) ", $onDeviceBytes" else "",
                    fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
    }
}

/** Etiqueta pequeña ("Synced", "Auto"). */
@Composable
fun Tag(text: String, color: Color) {
    Text(
        text, fontFamily = GoogleSans, fontWeight = FontWeight(600), fontSize = 11.sp, lineHeight = 14.sp, color = color,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp)
            .semantics { contentDescription = text },
    )
}

