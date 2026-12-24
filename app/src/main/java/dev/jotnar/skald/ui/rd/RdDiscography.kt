package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.l10n.L10n
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import dev.jotnar.skald.data.music.Discography
import dev.jotnar.skald.data.music.ReleaseGroup
import dev.jotnar.skald.ui.setup.pressScale

/** "Discography 12/13" o "Complete discography" (solo álbumes de estudio); null si no hay ninguno. */
fun discographyLabel(d: Discography?): String? {
    val s = d?.studio ?: return null
    if (s.total <= 0) return null
    return if (s.have >= s.total) str(R.string.complete_discography) else str(R.string.discography, s.have, s.total)
}

/** Píldora pequeña bajo "N albums · N songs": la discografía, y abre "More info". */
@Composable
fun DiscographyBadge(d: Discography, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val label = discographyLabel(d) ?: return
    val complete = d.studio.have >= d.studio.total
    Row(
        modifier.heightIn(min = 32.dp).clip(CircleShape).background(if (complete) c.secondaryContainer else c.s2)
            .clickable(onClickLabel = str(R.string.discography_2), role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(if (complete) Icons.Rounded.CheckCircle else Icons.Rounded.LibraryMusic, null, tint = if (complete) c.onSecondaryContainer else c.primary, modifier = Modifier.size(18.dp))
        Text(label, style = rd(13, 600), color = if (complete) c.onSecondaryContainer else c.onSurface, maxLines = 1)
    }
}

private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Portada de un álbum que falta: en gris y atenuada (o a color, para lo que aún no ha salido). La
 * Cover Art Archive puede no tenerla (404): entonces se ve el disco de relleno.
 */
@Composable
fun MissingCover(url: String?, modifier: Modifier, shape: Shape, dim: Boolean = true) {
    val c = MaterialTheme.colorScheme
    var failed by remember(url) { mutableStateOf(url == null) }
    Box(modifier.clip(shape).background(c.s2), contentAlignment = Alignment.Center) {
        if (failed) Icon(Icons.Rounded.Album, null, tint = c.onv, modifier = Modifier.size(36.dp))
        if (url != null) AsyncImage(
            url, null, contentScale = ContentScale.Crop, colorFilter = if (dim) grey else null,
            onError = { failed = true }, onSuccess = { failed = false },
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (dim) 0.55f else 0.9f },
        )
    }
}

/** Lo que se copia al mantener pulsado un álbum que falta: /album Título Artista. */
fun albumCommand(album: String, artist: String) = "/album ${album.trim()} ${artist.trim()}"

private const val HOLD_MS = 5000

/**
 * Tile de la fila "Not in your library" / "Upcoming": sin botón de reproducir. Tocar abre la hoja;
 * mantenerlo pulsado 5 s copia /album Título Artista (un anillo se llena mientras tanto).
 */
@Composable
fun MissingTile(g: ReleaseGroup, artist: String, onClick: () -> Unit, width: Dp = 140.dp) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    val hold = remember { Animatable(0f) }
    val copy = {
        val text = albumCommand(g.title, artist)
        val cm = context.getSystemService(android.content.ClipboardManager::class.java)
        cm?.setPrimaryClip(android.content.ClipData.newPlainText(str(R.string.album), text))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        android.widget.Toast.makeText(context, str(R.string.copied, text), android.widget.Toast.LENGTH_SHORT).show()
    }
    Column(
        Modifier.width(width).graphicsLayer { scaleX = scale; scaleY = scale }
            .semantics {
                onClick(str(R.string.details)) { onClick(); true }
                onLongClick(str(R.string.copy_album_command)) { copy(); true }
            }
            .pointerInput(g.id, artist) {
                var fired = false
                detectTapGestures(
                    onPress = { offset ->
                        fired = false
                        val press = PressInteraction.Press(offset)
                        source.emit(press)
                        val job = scope.launch {
                            hold.snapTo(0f)
                            // Un momento sin anillo: un toque normal no debe enseñarlo.
                            delay(250)
                            hold.animateTo(1f, tween(HOLD_MS - 250, easing = LinearEasing))
                            fired = true
                            copy()
                        }
                        val released = tryAwaitRelease()
                        job.cancel()
                        source.emit(if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                        scope.launch { hold.animateTo(0f, tween(150)) }
                    },
                    onTap = { if (!fired) onClick() },
                )
            },
    ) {
        Box(contentAlignment = Alignment.Center) {
            MissingCover(g.coverUrl, Modifier.width(width).height(width), RoundedCornerShape(20.dp), dim = !g.upcoming)
            if (hold.value > 0f) Box(Modifier.size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(progress = { hold.value }, color = c.primary, trackColor = Color.White.copy(alpha = 0.25f), strokeWidth = 5.dp, modifier = Modifier.size(48.dp))
                Icon(Icons.Rounded.ContentCopy, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Text(g.title, style = rd(14, 600), color = if (g.upcoming) c.onSurface else c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(releaseSubtitle(g), style = rd(12), color = c.onv.copy(alpha = if (g.upcoming) 1f else 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "1998 · Album", o la fecha completa si aún no ha salido ("Mar 20, 2026 · Album"). */
fun releaseSubtitle(g: ReleaseGroup) = listOfNotNull((if (g.upcoming) prettyDate(g.date) else g.year).ifBlank { null }, g.kindLabel).joinToString(" · ")

/** "2026-03-20" → "Mar 20, 2026"; "2026-03" → "Mar 2026"; "2026" se queda igual. */
fun prettyDate(date: String): String {
    val p = date.split('-')
    val m = p.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }?.let { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.SHORT, L10n.locale) } ?: return date
    val d = p.getOrNull(2)?.toIntOrNull()
    return if (d != null) str(R.string.date_day_month_year, m, d, p[0]) else "$m ${p[0]}"
}

/** Hoja pequeña de un álbum que falta: portada grande, título, fecha, tipo y el enlace a MusicBrainz. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseSheet(g: ReleaseGroup, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val uri = LocalUriHandler.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.s1, contentColor = c.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x9E0A0605),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 10.dp).size(32.dp, 4.dp).clip(CircleShape).background(c.outline)) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // La de 250 px ya está cargada (la fila): se ve al momento y la grande la tapa cuando llega.
            Box(Modifier.widthIn(max = 240.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp))) {
                MissingCover(g.coverUrl, Modifier.fillMaxSize(), RoundedCornerShape(28.dp), dim = false)
                g.bigCoverUrl?.let { AsyncImage(it, g.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
            Text(g.title, style = rd(24, 750, 30.sp), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 18.dp))
            Text(
                listOfNotNull(prettyDate(g.date.ifBlank { g.year }).ifBlank { null }, g.kindLabel).joinToString(" · "),
                style = rd(15), color = c.onv, modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                if (g.upcoming) str(R.string.not_out_yet) else str(R.string.not_in_your_library),
                style = rd(13, 600), color = if (g.upcoming) c.primary else c.onv, modifier = Modifier.padding(top = 10.dp),
            )
            val source = remember { MutableInteractionSource() }
            val scale by pressScale(source)
            Surface(
                onClick = { suspendRunCatching { uri.openUri(g.musicbrainzUrl) } }, interactionSource = source, shape = CircleShape,
                color = c.secondaryContainer, contentColor = c.onSecondaryContainer,
                modifier = Modifier.padding(top = 20.dp).height(52.dp).graphicsLayer { scaleX = scale; scaleY = scale },
            ) {
                Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(20.dp))
                    Text(str(R.string.open_on_musicbrainz), style = rd(16, 650))
                }
            }
        }
    }
}

/** Tarjeta "Discography" de la hoja "More info": tengo / hay por tipo, con su barra. */
@Composable
fun DiscographyCard(d: Discography, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val rows = d.progress
    if (rows.isEmpty()) return
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.s2).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.LibraryMusic, null, tint = c.onv, modifier = Modifier.size(16.dp))
            Text(str(R.string.discography_2), style = rd(12, 600), color = c.onv, modifier = Modifier.weight(1f))
            discographyLabel(d)?.takeIf { d.studio.have >= d.studio.total }?.let {
                Icon(Icons.Rounded.CheckCircle, null, tint = c.primary, modifier = Modifier.size(16.dp))
                Text(str(R.string.complete), style = rd(12, 650), color = c.primary)
            }
        }
        rows.forEach { (label, n) ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = rd(15, 600), modifier = Modifier.weight(1f))
                Text("${n.have}/${n.total}", style = rd(15, 700), color = if (n.have >= n.total) c.primary else c.onSurface)
            }
            LinearProgressIndicator(
                progress = { (n.have.toFloat() / n.total).coerceIn(0f, 1f) }, color = c.primary, trackColor = c.s3, strokeCap = StrokeCap.Round,
                gapSize = 0.dp, drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp),
            )
        }
    }
}

/** Fila "Not in your library" (y "Upcoming") al final de la página del artista en el teléfono. */
@Composable
fun MissingSection(title: String, groups: List<ReleaseGroup>, artist: String, onPick: (ReleaseGroup) -> Unit) {
    if (groups.isEmpty()) return
    Column(Modifier.padding(top = 26.dp)) {
        RdH2(title, action = "${groups.size}")
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp),
        ) {
            items(groups.size, key = { groups[it].id }) { i -> MissingTile(groups[i], artist, { onPick(groups[i]) }) }
        }
    }
}
