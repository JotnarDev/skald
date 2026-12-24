package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.jotnar.skald.data.music.ArtistInfo

/** Píldora bajo los datos del artista (tablero RDArtistInfoButton): "Québec · since 2019 · active ›". */
@Composable
fun ArtistInfoPill(info: ArtistInfo, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val text = info.line.ifBlank { str(R.string.about) }
    Row(
        modifier.heightIn(min = 36.dp).widthIn(max = 360.dp).clip(CircleShape).background(c.s2)
            .clickable(onClickLabel = str(R.string.more_info), role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Rounded.Info, null, tint = c.primary, modifier = Modifier.size(20.dp))
        Text(text, style = rd(14, 600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.outline, modifier = Modifier.size(18.dp))
    }
}

/**
 * Hoja "More info" (tableros RDArtistInfo / RDArtistInfoEnded): logo o nombre, tarjetas con inicio,
 * estado o años, país, los géneros y el resumen. Lo que está vacío no se muestra.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistInfoSheet(name: String, logo: String?, albums: Int, info: ArtistInfo, discography: dev.jotnar.skald.data.music.Discography? = null, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.s1, contentColor = c.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x9E0A0605),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(32.dp, 4.dp).clip(CircleShape).background(c.outline)) },
    ) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.weight(1f)) {
                    var failed by remember(logo) { mutableStateOf(false) }
                    if (logo != null && !failed) AsyncImage(
                        logo, name, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                        onError = { failed = true }, modifier = Modifier.widthIn(max = 230.dp).height(52.dp),
                    ) else Text(name, style = rd(32, 800, 38.sp, (-0.5).sp))
                }
                RdIconButton(Icons.Rounded.Close, str(R.string.close), onDismiss, size = 44.dp, bg = c.s3)
            }
            val kind = info.type.ifBlank { null }
            Text(
                listOfNotNull(kind, plural(R.plurals.albums_in_library, albums)).joinToString(" · "),
                style = rd(14), color = c.onv, modifier = Modifier.padding(top = 6.dp),
            )
            // Géneros (Music Tags): fichas tonales bajo el subtítulo.
            if (info.genres.isNotEmpty()) FlowRow(
                Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                info.genres.forEach { g ->
                    Row(
                        Modifier.heightIn(min = 32.dp).clip(CircleShape).background(c.secondaryContainer).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = c.onSecondaryContainer, modifier = Modifier.size(16.dp))
                        Text(g, style = rd(13, 600), color = c.onSecondaryContainer)
                    }
                }
            }
            val facts = buildList {
                when {
                    info.started.isNotBlank() && info.ended.isNotBlank() -> add(Fact(Icons.Rounded.Flag, str(R.string.active), "${info.started} – ${info.ended}"))
                    else -> {
                        if (info.started.isNotBlank()) add(Fact(Icons.Rounded.Flag, str(R.string.started), info.started))
                        if (info.active) add(Fact(Icons.Rounded.RadioButtonChecked, str(R.string.status), str(R.string.still_active), accent = true))
                        else if (info.ended.isNotBlank()) add(Fact(Icons.Rounded.Flag, str(R.string.ended), info.ended))
                    }
                }
                if (info.country.isNotBlank()) add(Fact(Icons.Rounded.Public, str(R.string.from_4), info.country))
            }
            // Dos por fila; si queda uno solo, ocupa toda la fila (como en el tablero).
            facts.chunked(2).forEachIndexed { i, row ->
                Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 16.dp else 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { FactCard(it) }
                }
            }
            discography?.let { DiscographyCard(it, Modifier.padding(top = if (facts.isEmpty()) 16.dp else 8.dp)) }
            Text(str(R.string.about), style = rd(16, 700), modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp))
            if (info.summary.isNotBlank()) {
                info.summary.split(Regex("\\n\\s*\\n")).forEachIndexed { i, p ->
                    Text(p.trim(), style = rd(15, line = 23.sp), modifier = Modifier.padding(horizontal = 4.dp).padding(top = if (i == 0) 0.dp else 10.dp))
                }
            } else {
                Text(str(R.string.no_summary_yet_add_one_in), style = rd(15, line = 23.sp), color = c.onv, modifier = Modifier.padding(horizontal = 4.dp))
            }
            Row(Modifier.padding(start = 4.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Storage, null, tint = c.onv, modifier = Modifier.size(16.dp))
                Text(str(R.string.from_your_server_music_tags), style = rd(12), color = c.onv)
            }
        }
    }
}

private data class Fact(val icon: ImageVector, val label: String, val value: String, val accent: Boolean = false)

@Composable
private fun RowScope.FactCard(f: Fact) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(c.s2).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(f.icon, null, tint = c.onv, modifier = Modifier.size(16.dp))
            Text(f.label, style = rd(12, 600), color = c.onv)
        }
        Text(f.value, style = rd(18, 700), color = if (f.accent) c.primary else c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    }
}
