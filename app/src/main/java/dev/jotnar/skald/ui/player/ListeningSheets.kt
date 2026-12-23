package dev.jotnar.skald.ui.player

import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.books.Bookmark
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.history.PositionMark
import dev.jotnar.skald.data.settings.Sound
import dev.jotnar.skald.ui.books.hm
import dev.jotnar.skald.ui.books.relativeDate
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Velocidades rápidas de la hoja; el resto con − / + (pasos de 0,05) o la barra. */
private val QUICK = listOf(1f, 1.25f, 1.5f, 1.75f, 2f)
const val MIN_SPEED = 0.5f
const val MAX_SPEED = 3f

/** Redondea a pasos de 0,05 dentro de 0,5–3×. */
fun snapSpeed(v: Float) = ((v * 20).roundToInt() / 20f).coerceIn(MIN_SPEED, MAX_SPEED)

/** "1.25×", "1.0×", "0.85×". */
fun speedText(v: Float): String {
    val s = snapSpeed(v)
    return (if ((s * 10) % 1f == 0f) "%.1f" else "%.2f").format(java.util.Locale.ROOT, s) + "×"
}

@Composable
private fun SheetTitle(title: String, subtitle: String?, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(start = 24.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(600)))
            if (subtitle != null) Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
    }
}

/** Interruptor con icono, título y explicación (hojas y Ajustes). */
@Composable
fun ToggleRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = c.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 22.sp)
            Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Dos opciones en una píldora (This book / All books, Bookmarks / History). */
@Composable
private fun Segmented(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(20.dp)).padding(4.dp), content = content)
}

@Composable
private fun RowScope.Segment(selected: Boolean, icon: ImageVector, text: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.primaryContainer else Color.Transparent, MaterialTheme.motionScheme.fastEffectsSpec(), label = "seg")
    Row(
        Modifier.weight(1f).height(36.dp).background(bg, RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (selected) c.onPrimaryContainer else c.onSurfaceVariant
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(
            text, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, color = fg, maxLines = 1,
            fontWeight = FontWeight(if (selected) 600 else 450), modifier = Modifier.padding(start = 6.dp),
        )
    }
}

/**
 * Hoja "Speed & sound" (lienzo aprobado): velocidad grande con − / + en pasos de 0,05, barra de 0,5 a 3×,
 * velocidades rápidas, si vale solo para este libro o para todos, y el sonido del libro (saltar
 * silencios, realce de voz).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedSoundSheet(
    title: String,
    podcast: Boolean,
    sound: Sound,
    generalSpeed: Float,
    remainingSec: Double,
    onSpeed: (speed: Float, thisBook: Boolean) -> Unit,
    onSilence: (Boolean) -> Unit,
    onBoost: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var thisBook by remember { mutableStateOf(sound.ownSpeed) }
    var drag by remember { mutableStateOf<Float?>(null) }
    val speed = drag ?: sound.speed
    val set = { v: Float -> onSpeed(snapSpeed(v), thisBook) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainer) {
        SheetTitle("Speed & sound", title, onDismiss)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Remove, "Slower", enabled = speed > MIN_SPEED) { set(speed - 0.05f) }
            Column(Modifier.width(180.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                AnimatedContent(speedText(speed), transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }, label = "speed") {
                    Text(it, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 48.sp, lineHeight = 56.sp, fontWeight = FontWeight(600)), color = c.primary)
                }
                if (remainingSec > 0) Text(
                    "${hm(remainingSec / speed)} left at this speed", fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
                )
            }
            RoundButton(Icons.Rounded.Add, "Faster", enabled = speed < MAX_SPEED) { set(speed + 0.05f) }
        }
        Column(Modifier.padding(horizontal = 24.dp)) {
            Slider(
                value = speed, onValueChange = { drag = snapSpeed(it) }, onValueChangeFinished = { drag?.let(set); drag = null },
                valueRange = MIN_SPEED..MAX_SPEED,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("0.5×", "1×", "1.5×", "2×", "2.5×", "3×").forEach { Text(it, fontFamily = GoogleSans, fontSize = 11.sp, lineHeight = 14.sp, color = c.outline) }
            }
        }
        FlowRow(Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QUICK.forEach { v ->
                FilterChip(
                    selected = snapSpeed(speed) == v, onClick = { set(v) }, label = { Text(speedText(v).replace(".0×", "×")) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.primaryContainer, selectedLabelColor = c.onPrimaryContainer),
                )
            }
        }
        Segmented(Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp)) {
            Segment(thisBook, if (podcast) Icons.Outlined.Podcasts else Icons.Outlined.Book, if (podcast) "This podcast" else "This book") {
                if (!thisBook) { thisBook = true; onSpeed(snapSpeed(speed), true) }
            }
            Segment(!thisBook, Icons.AutoMirrored.Outlined.LibraryBooks, "All · ${speedText(if (thisBook) generalSpeed else speed)}") {
                if (thisBook) { thisBook = false; onSpeed(generalSpeed, false) }
            }
        }
        Text("Sound", fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight(600), color = c.primary,
            modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 4.dp))
        ToggleRow(Icons.Outlined.ContentCut, "Skip silence", "Trims long pauses, keeps the rhythm of speech", sound.silence, onSilence)
        ToggleRow(Icons.Outlined.RecordVoiceOver, "Voice boost", "Evens out loud and quiet voices for cars and streets", sound.boost, onBoost)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun RoundButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(56.dp),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = description, Modifier.size(28.dp)) } }
}

/** Capítulo en el que cae [sec]: "Ch. 12", o null si el libro no tiene capítulos. */
private fun chapterAt(chapters: List<Chapter>, sec: Double): Pair<Int, Chapter>? =
    chapters.indexOfLast { it.startSec <= sec + 0.5 }.takeIf { it >= 0 }?.let { it to chapters[it] }

private fun at(sec: Double) = formatDuration((sec * 1000).toLong())

private fun whenText(ms: Long): String {
    val time = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    return "${relativeDate(ms)} " + "%02d:%02d".format(time.hour, time.minute)
}

/**
 * Hoja "Bookmarks" (lienzos "Bookmarks sheet" y "position history", aprobados). Pestaña de marcadores:
 * añadir en la posición actual con una nota, la lista (tocar = saltar; ⋮ = editar o borrar). Pestaña de
 * historial: dónde estaba antes de cada salto, pausa o temporizador, con "Go back".
 * [bookmarks] null = sin marcadores (podcasts): solo historial.
 */
@Composable
fun BookmarksSheet(
    title: String,
    chapters: List<Chapter>,
    positionSec: Double,
    bookmarks: List<Bookmark>?,
    bookmarksError: String?,
    loading: Boolean,
    history: List<PositionMark>,
    onJump: (Double) -> Unit,
    onAdd: suspend (note: String) -> Unit,
    onRename: suspend (Bookmark, String) -> Unit,
    onDelete: suspend (Bookmark) -> Unit,
    onDismiss: () -> Unit,
    /** En el panel del reproductor (tablet y tele) en vez de en una hoja. */
    inline: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(if (bookmarks == null && !loading && bookmarksError == null) 1 else 0) }
    val canBookmark = bookmarks != null || loading || bookmarksError != null
    var editing by remember { mutableStateOf<Bookmark?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val run = { block: suspend () -> Unit ->
        scope.launch {
            busy = true; failure = null
            suspendRunCatching { block() }.onFailure { failure = "Couldn't reach Audiobookshelf" }
            busy = false
        }
        Unit
    }
    val wrap: @Composable (@Composable ColumnScope.() -> Unit) -> Unit =
        if (inline) { body -> Column(Modifier.fillMaxSize()) { body() } }
        else { body -> ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.surfaceContainer) { body() } }
    wrap {
        if (!inline) SheetTitle(if (canBookmark) "Bookmarks" else "History", title, onDismiss)
        if (canBookmark) Segmented(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            Segment(tab == 0, Icons.Outlined.Bookmarks, "Bookmarks" + (bookmarks?.let { " · ${it.size}" } ?: "")) { tab = 0 }
            Segment(tab == 1, Icons.Outlined.History, "History") { tab = 1 }
        }
        val inSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val outSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(tab, transitionSpec = { fadeIn(inSpec) togetherWith fadeOut(outSpec) }, label = "tab") { t ->
            LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(if (inline) 1f else 0.72f).padding(horizontal = 8.dp)) {
                if (t == 0) {
                    item { AddBookmark(chapterAt(chapters, positionSec), positionSec, busy) { note -> run { onAdd(note) } } }
                    (failure ?: bookmarksError)?.let { msg -> item { Text(msg, color = c.error, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) } }
                    if (loading && bookmarks == null) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    if (bookmarks?.isEmpty() == true) item {
                        Text("No bookmarks yet. They're saved in Audiobookshelf, so you see them on every device.",
                            fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                    items(bookmarks.orEmpty(), key = { it.timeSec }) { b ->
                        BookmarkRow(b, chapterAt(chapters, b.timeSec), onClick = { onJump(b.timeSec); onDismiss() }, onEdit = { editing = b },
                            onDelete = { run { onDelete(b) } })
                    }
                } else {
                    item {
                        Text("Where you were before each jump, pause or sleep timer. Kept on this phone, last 20.",
                            fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                    if (history.isEmpty()) item {
                        Text("Nothing yet.", fontFamily = GoogleSans, fontSize = 14.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(16.dp))
                    }
                    itemsIndexed(history) { i, m -> HistoryRow(m, chapters, first = i == 0) { onJump(m.sec); onDismiss() } }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
    editing?.let { b ->
        var text by remember(b) { mutableStateOf(b.title) }
        AlertDialog(
            onDismissRequest = { editing = null },
            icon = { Icon(Icons.Outlined.Edit, null) },
            title = { Text("Edit note") },
            text = { OutlinedTextField(text, { text = it }, singleLine = false, maxLines = 4, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { editing = null; run { onRename(b, text.trim().ifEmpty { b.title }) } }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddBookmark(chapter: Pair<Int, Chapter>?, sec: Double, busy: Boolean, onSave: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var note by remember { mutableStateOf("") }
    val save = { onSave(note.trim()); note = "" }
    Column(
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth()
            .background(c.primary.copy(alpha = 0.12f).compositeOver(c.surfaceContainer), RoundedCornerShape(20.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BookmarkAdd, null, tint = c.primary)
            Column(Modifier.padding(start = 10.dp)) {
                Text("Add at ${at(sec)}", fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(600), color = c.primary)
                chapter?.let { (i, ch) -> Text("Ch. ${i + 1} · ${ch.title}", fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                note, { note = it }, placeholder = { Text("Add a note (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { if (!busy) save() }),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
            )
            Button(onClick = save, enabled = !busy, modifier = Modifier.padding(start = 8.dp).height(48.dp)) { Text("Save") }
        }
    }
}

@Composable
private fun BookmarkRow(b: Bookmark, chapter: Pair<Int, Chapter>?, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    // La nota es el título del marcador, salvo que sea solo el nombre del capítulo (marcador sin nota).
    val note = b.title.takeIf { t -> t.isNotBlank() && t != chapter?.second?.title && t != "Bookmark" }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Outlined.Bookmark, null, tint = c.primary, modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                at(b.timeSec) + (chapter?.let { " · Ch. ${it.first + 1}" } ?: ""),
                fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(600),
            )
            if (note != null) Text(note, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
            if (b.createdAt > 0) Text(relativeDate(b.createdAt), fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.outline, modifier = Modifier.padding(top = 2.dp))
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Bookmark options") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Edit note") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.Delete, null) }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun HistoryRow(m: PositionMark, chapters: List<Chapter>, first: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val ch = chapterAt(chapters, m.sec)
    val (icon, event) = when (m.kind) {
        PositionMark.Kind.Sleep -> Icons.Outlined.Bedtime to "Sleep timer paused"
        PositionMark.Kind.Pause -> Icons.Rounded.Pause to "Paused"
        PositionMark.Kind.Jump -> {
            val to = m.toSec ?: m.sec
            val target = chapterAt(chapters, to)?.let { "Ch. ${it.first + 1}" } ?: at(to)
            (if (to >= m.sec) Icons.Rounded.FastForward else Icons.Rounded.FastRewind) to "Before jumping to $target"
        }
    }
    val tint = if (first) c.primary else c.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(if (first) c.primary.copy(alpha = 0.16f).compositeOver(c.surfaceContainer) else Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(
                at(m.sec) + (ch?.let { " · Ch. ${it.first + 1}" } ?: ""), fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp,
                fontWeight = FontWeight(if (first) 600 else 450), color = if (first) c.primary else c.onSurface,
            )
            Text("$event · ${whenText(m.at)}", fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.Undo, null, tint = c.primary, modifier = Modifier.size(18.dp))
            Text("Go back", fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight(600), color = c.primary, modifier = Modifier.padding(start = 4.dp))
        }
    }
}

/**
 * Icono de salto con su número: los de Material cuando existen (5/10/30) y, si no, la flecha circular
 * con el número encima (15, 45, 60).
 */
@Composable
fun SkipIcon(back: Boolean, seconds: Int, size: Dp) {
    val stock = when {
        back && seconds == 5 -> Icons.Rounded.Replay5
        back && seconds == 10 -> Icons.Rounded.Replay10
        back && seconds == 30 -> Icons.Rounded.Replay30
        !back && seconds == 5 -> Icons.Rounded.Forward5
        !back && seconds == 10 -> Icons.Rounded.Forward10
        !back && seconds == 30 -> Icons.Rounded.Forward30
        else -> null
    }
    if (stock != null) { Icon(stock, contentDescription = null, Modifier.size(size)); return }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Replay, contentDescription = null, Modifier.size(size).graphicsLayer { if (!back) scaleX = -1f })
        Text(
            "$seconds", fontFamily = GoogleSans, fontWeight = FontWeight(700), fontSize = (size.value * 0.24f).sp,
            lineHeight = (size.value * 0.24f).sp, modifier = Modifier.padding(top = size * 0.12f),
        )
    }
}
