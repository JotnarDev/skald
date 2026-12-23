package dev.jotnar.skald.ui.player

import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.ui.focus.focusRequester

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.books.Bookmark
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.settings.Listening
import dev.jotnar.skald.data.settings.Sound
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Vibration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.ui.books.spokenDuration
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.SpokenTheme
import kotlinx.coroutines.launch

/**
 * Aviso arriba cuando agitar el teléfono sumó minutos al temporizador, con "Undo" (lienzo
 * "Sleep timer · shake to add time", aprobado). Se va solo a los 6 s.
 */
@Composable
fun ShakeNotice(modifier: Modifier = Modifier) {
    val player = LocalPlayer.current
    val ext = player.sleepExtended
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(ext?.at) {
        if (ext == null || !ext.shake || System.currentTimeMillis() - ext.at > 8_000) return@LaunchedEffect
        visible = true; kotlinx.coroutines.delay(6_000); visible = false
    }
    val m = MaterialTheme.motionScheme
    AnimatedVisibility(visible, modifier, enter = fadeIn(m.defaultEffectsSpec()) + scaleIn(m.fastSpatialSpec(), 0.9f), exit = fadeOut(m.fastEffectsSpec())) {
        Surface(
            shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shadowElevation = 6.dp, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(56.dp),
        ) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Vibration, contentDescription = null)
                Text("Shaken · ${ext?.minutes ?: 0} more minutes", fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.weight(1f).padding(start = 12.dp))
                androidx.compose.material3.TextButton(onClick = { visible = false; player.undoSleepExtend() }) {
                    Text("Undo", color = MaterialTheme.colorScheme.inversePrimary, fontWeight = FontWeight(600))
                }
            }
        }
    }
}

/** "11 h 32 m" / "18 m". */
private fun hm(sec: Double): String {
    val m = (sec / 60).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} m" else "$m m"
}

/**
 * Reproductor de audio hablado (lienzo "Now playing · audiobook", aprobado): ámbar para libros, verde
 * azulado para podcasts. Portada de libro, capítulo actual en una píldora, barra ondulada del capítulo,
 * lo que queda del libro, saltos de 10/30 s y abajo Speed / Sleep / Chapters / Bookmark. Los capítulos
 * se abren en una hoja que sube desde abajo.
 * [onBookmark] guarda un marcador en Audiobookshelf (null en podcasts).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpokenPlayer(
    graph: AppGraph,
    chapters: List<Chapter>,
    onClose: () -> Unit,
    onOpenItem: (() -> Unit)?,
    onQueue: (() -> Unit)? = null,
) {
    val player = LocalPlayer.current
    val now = player.current ?: run { LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); onClose() } /* al girar, el reproductor tarda en reconectarse */; return }
    val scope = rememberCoroutineScope()
    val itemId = now.absItemId
    val sound by remember(itemId) { graph.settings.sound(itemId) }.collectAsStateWithLifecycle(Sound(player.speed))
    val generalSpeed by graph.settings.speechSpeed.collectAsStateWithLifecycle(1f)
    val listening by graph.settings.listening.collectAsStateWithLifecycle(Listening())
    val marks by graph.positions.marks.collectAsStateWithLifecycle()
    val historyKey = itemId?.let { id -> now.absEpisodeId?.let { "$id/$it" } ?: id }
    // Marcadores de Audiobookshelf (solo libros): se leen al abrir la hoja y tras cada cambio.
    var bookmarks by remember(itemId) { mutableStateOf<List<Bookmark>?>(null) }
    var bookmarksError by remember(itemId) { mutableStateOf<String?>(null) }
    var bookmarksLoading by remember(itemId) { mutableStateOf(false) }
    val canBookmark = !now.isPodcast && itemId != null
    suspend fun reloadBookmarks() {
        if (!canBookmark) return
        bookmarksLoading = true
        suspendRunCatching { graph.books.bookmarks(itemId) }
            .onSuccess { bookmarks = it; bookmarksError = null }
            .onFailure { bookmarksError = "Couldn't load bookmarks from Audiobookshelf" }
        bookmarksLoading = false
    }
    SpokenTheme(podcast = now.isPodcast) {
        val c = MaterialTheme.colorScheme
        val m = MaterialTheme.motionScheme
        val px = with(LocalDensity.current) { 16.dp.toPx() }
        val parts = List(5) { entrance(60L + it * 60L, m.defaultSpatialSpec()) }
        val pos by player.rememberGlobalSec(250)
        val total = now.totalSec.takeIf { it > 0 } ?: (player.durationMs / 1000.0)
        val chapterIndex = chapters.indexOfLast { it.startSec <= pos + 0.5 }
        val chapter = chapters.getOrNull(chapterIndex)
        val segStart = chapter?.startSec ?: 0.0
        val segEnd = chapter?.endSec ?: total
        var showSpeed by remember { mutableStateOf(false) }
        var showSleep by remember { mutableStateOf(false) }
        var showChapters by remember { mutableStateOf(false) }
        var showMarks by remember { mutableStateOf(false) }
        var menu by remember { mutableStateOf(false) }
        var drag by remember { mutableStateOf<Float?>(null) }
        val sleepLabel = rememberSleepLabel()

        val expanded = dev.jotnar.skald.ui.components.LocalLayout.current.expanded
        var panelTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
        Box(Modifier.fillMaxSize()) {
        Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
          // Tablet y tele: el reproductor a la izquierda y capítulos / marcadores / Up next a la derecha.
          Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
          androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val coverH = if (expanded) (maxHeight - 380.dp).coerceIn(140.dp, 320.dp) else 320.dp
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // Fase 4: si hay música guardada, la cabecera es el cambio Music | Book.
                val lastMusic by graph.history.last.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { graph.history.load() }
                val switcher = rememberQueueSwitcher()
                PlayerHeader(
                    if (now.isPodcast) "Podcast" else "Audiobook", if (now.isPodcast) now.artist else now.title, onClose,
                    center = lastMusic?.takeIf { it.tracks.isNotEmpty() }?.let { { QueueSwitch(music = false, podcast = now.isPodcast, onMusic = switcher::toMusic, onSpoken = {}) } },
                ) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (onQueue != null) DropdownMenuItem(
                                text = { Text("Queue") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                onClick = { menu = false; onQueue() },
                            )
                            if (onOpenItem != null)
                            DropdownMenuItem(
                                text = { Text(if (now.isPodcast) "Go to podcast" else "Go to book") },
                                leadingIcon = { Icon(Icons.Outlined.Info, null) },
                                onClick = { menu = false; onOpenItem?.invoke() },
                            )
                        }
                    }
                }

                // Portada: libro vertical (236 × 320); podcast cuadrado. Respira con el play.
                val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.92f, m.slowSpatialSpec(), label = "cover")
                val coverMod = if (now.isPodcast) Modifier.size(minOf(280.dp, coverH)) else Modifier.size(coverH * 236f / 320f, coverH)
                Box(Modifier.padding(top = 12.dp).weight(1f, fill = false), contentAlignment = Alignment.Center) {
                    Cover(now.cover, coverMod.graphicsLayer { scaleX = scale; scaleY = scale }.shadow(20.dp, RoundedCornerShape(24.dp)), RoundedCornerShape(24.dp))
                }

                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp).rise(parts[0].value, px), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        now.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight(600)),
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(now.artist, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    AnimatedVisibility(chapter != null, enter = fadeIn(m.defaultEffectsSpec()) + scaleIn(m.fastSpatialSpec(), 0.8f), exit = fadeOut()) {
                        val chip = c.primary.copy(alpha = 0.12f).compositeOver(c.surface)
                        Surface(
                            onClick = { showChapters = true }, shape = RoundedCornerShape(18.dp), color = chip, contentColor = c.primary,
                            modifier = Modifier.padding(top = 12.dp).height(36.dp),
                        ) {
                            Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = null, Modifier.size(18.dp))
                                AnimatedContent(chapterIndex, transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "ch") { i ->
                                    Text(
                                        "Ch. ${i + 1} · ${chapters.getOrNull(i)?.title.orEmpty()}",
                                        fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Progreso del capítulo (o del episodio entero si no hay capítulos).
                Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp).rise(parts[1].value, px), horizontalAlignment = Alignment.CenterHorizontally) {
                    val fraction = if (segEnd > segStart) ((pos - segStart) / (segEnd - segStart)).toFloat() else 0f
                    WaveSeek(
                        progress = fraction, playing = player.isPlaying,
                        onSeek = { player.seekGlobal(segStart + it * (segEnd - segStart)) },
                        onDrag = { drag = it },
                    )
                    val at = drag?.let { segStart + it * (segEnd - segStart) } ?: pos
                    SeekTimes(
                        formatDuration(((at - segStart) * 1000).toLong().coerceAtLeast(0)),
                        "-" + formatDuration(((segEnd - at) * 1000).toLong().coerceAtLeast(0)),
                    )
                    if (total > 0) Text(
                        "${hm((total - pos).coerceAtLeast(0.0))} left in ${if (now.isPodcast) "episode" else "book"}",
                        fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
                    )
                }

                Spacer(Modifier.weight(0.5f))
                val tv = dev.jotnar.skald.ui.components.LocalLayout.current.tv
                // Tele: los mismos controles como botones redondos con foco blanco; el foco empieza en play.
                if (tv) {
                    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    LaunchedEffect(Unit) { suspendRunCatching { playFocus.requestFocus() } }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvRound(Icons.Rounded.SkipPrevious, "Previous chapter", { chapters.getOrNull(if (pos - segStart > 3) chapterIndex else chapterIndex - 1)?.let { player.seekGlobal(it.startSec) } ?: player.seekGlobal(0.0) }, 48.dp)
                        TvRound(Icons.Rounded.Replay, "Back ${listening.skipBack} seconds", { player.skip(-listening.skipBack) }, 56.dp)
                        TvRound(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.isPlaying) "Pause" else "Play", player::toggle, 72.dp,
                            main = true, modifier = Modifier.focusRequester(playFocus))
                        TvRound(Icons.Rounded.Forward30, "Forward ${listening.skipForward} seconds", { player.skip(listening.skipForward) }, 56.dp)
                        TvRound(Icons.Rounded.SkipNext, "Next chapter", { chapters.getOrNull(chapterIndex + 1)?.let { player.seekGlobal(it.startSec) } }, 48.dp, enabled = chapterIndex + 1 < chapters.size)
                    }
                } else {
                Row(Modifier.fillMaxWidth().rise(parts[2].value, px), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    SkipButton(
                        Icons.Rounded.SkipPrevious, "Previous chapter",
                        { chapters.getOrNull(if (pos - segStart > 3) chapterIndex else chapterIndex - 1)?.let { player.seekGlobal(it.startSec) } ?: player.seekGlobal(0.0) },
                        tint = c.onSurfaceVariant, box = 48.dp, iconSize = 30.dp,
                    )
                    SkipButton("Back ${listening.skipBack} seconds", { player.skip(-listening.skipBack) }, tint = c.onPrimaryContainer) {
                        SkipIcon(back = true, seconds = listening.skipBack, size = 50.dp)
                    }
                    PlayButton(player.isPlaying, player::toggle, icon = 44.dp)
                    SkipButton("Forward ${listening.skipForward} seconds", { player.skip(listening.skipForward) }, tint = c.onPrimaryContainer) {
                        SkipIcon(back = false, seconds = listening.skipForward, size = 50.dp)
                    }
                    SkipButton(
                        Icons.Rounded.SkipNext, "Next chapter",
                        { chapters.getOrNull(chapterIndex + 1)?.let { player.seekGlobal(it.startSec) } },
                        tint = c.onSurfaceVariant, box = 48.dp, iconSize = 30.dp, enabled = chapterIndex + 1 < chapters.size,
                    )
                }
                }
                player.error?.let { Text("Playback error: $it", color = c.error, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.weight(0.5f))

                if (tv) Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvChip(Icons.Rounded.Speed, speedText(player.speed).replace(".0×", "×"), { showSpeed = true })
                    TvChip(Icons.Outlined.Bedtime, sleepLabel ?: "Sleep", { showSleep = true })
                } else {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).rise(parts[3].value, px), horizontalArrangement = Arrangement.SpaceAround) {
                    val pill = c.surfaceContainerHighest
                    ActionPill("Speed", { showSpeed = true }, c.primary, pill) {
                        Text(speedText(player.speed).replace(".0×", "×"), fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(650))
                    }
                    ActionPill(sleepLabel ?: "Sleep", { showSleep = true }, if (sleepLabel != null) c.primary else c.onSurfaceVariant, pill) {
                        Icon(Icons.Outlined.Bedtime, contentDescription = null)
                    }
                    if (!expanded && chapters.isNotEmpty()) ActionPill("Chapters", { showChapters = true }, c.onSurfaceVariant, pill) {
                        Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = null)
                    }
                    if (!expanded && historyKey != null) ActionPill(if (canBookmark) "Bookmark" else "History", {
                        showMarks = true
                        scope.launch { reloadBookmarks() }
                    }, c.onSurfaceVariant, pill) {
                        Icon(if (canBookmark) Icons.Outlined.BookmarkAdd else Icons.Outlined.History, contentDescription = null)
                    }
                }
                }
            }
          }
          if (expanded) Surface(
              color = c.surfaceContainerLow, shape = RoundedCornerShape(28.dp),
              modifier = Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp),
          ) {
              Column {
                  val tabs = buildList {
                      if (chapters.isNotEmpty()) add("Chapters")
                      if (historyKey != null) add(if (canBookmark) "Bookmarks" else "History")
                      add("Up next")
                  }
                  val sel = panelTab.coerceIn(0, tabs.lastIndex)
                  Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      tabs.forEachIndexed { i, t ->
                          androidx.compose.material3.FilterChip(selected = sel == i, onClick = {
                              panelTab = i
                              if (t == "Bookmarks") scope.launch { reloadBookmarks() }
                          }, label = { Text(t) }, shape = RoundedCornerShape(18.dp), border = null)
                      }
                  }
                  LaunchedEffect(itemId, tabs.getOrNull(sel)) { if (tabs.getOrNull(sel) == "Bookmarks" && bookmarks == null) reloadBookmarks() }
                  when (tabs[sel]) {
                      "Chapters" -> ChaptersSheet(chapters, total, onDismiss = {}, inline = true)
                      "Up next" -> QueueTabs(1, {}, null, Modifier.fillMaxSize())
                      else -> if (historyKey != null) BookmarksSheet(
                          title = now.title, chapters = chapters, positionSec = pos,
                          bookmarks = if (canBookmark) bookmarks ?: if (bookmarksLoading || bookmarksError != null) null else emptyList() else null,
                          bookmarksError = bookmarksError, loading = canBookmark && bookmarksLoading,
                          history = marks[historyKey].orEmpty(),
                          onJump = { player.seekGlobal(it) },
                          onAdd = { note -> graph.books.addBookmark(itemId, pos.toInt(), note.ifEmpty { chapter?.title ?: "Bookmark" }); reloadBookmarks() },
                          onRename = { bm, t -> graph.books.renameBookmark(itemId, bm.timeSec, t); reloadBookmarks() },
                          onDelete = { bm -> graph.books.deleteBookmark(itemId, bm.timeSec); reloadBookmarks() },
                          onDismiss = {}, inline = true,
                      )
                  }
              }
          }
          }
        }
        ShakeNotice(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp))
        }

        if (showSpeed && itemId != null) SpeedSoundSheet(
            title = if (now.isPodcast) now.artist else now.title, podcast = now.isPodcast, sound = sound, generalSpeed = generalSpeed,
            remainingSec = (total - pos).coerceAtLeast(0.0),
            onSpeed = { v, book -> player.changeSpeed(v); scope.launch { graph.settings.setSpeed(itemId, v, book) } },
            onSilence = { on -> scope.launch { graph.settings.setBookSilence(itemId, on) } },
            onBoost = { on -> scope.launch { graph.settings.setBookBoost(itemId, on) } },
            onDismiss = { showSpeed = false },
        )
        if (showMarks && historyKey != null) BookmarksSheet(
            title = now.title, chapters = chapters, positionSec = pos,
            bookmarks = if (canBookmark) bookmarks ?: if (bookmarksLoading || bookmarksError != null) null else emptyList() else null,
            bookmarksError = bookmarksError, loading = canBookmark && bookmarksLoading,
            history = marks[historyKey].orEmpty(),
            onJump = { player.seekGlobal(it) },
            onAdd = { note ->
                val at = pos.toInt()
                graph.books.addBookmark(itemId, at, note.ifEmpty { chapter?.title ?: "Bookmark" })
                reloadBookmarks()
            },
            onRename = { b, t -> graph.books.renameBookmark(itemId, b.timeSec, t); reloadBookmarks() },
            onDelete = { b -> graph.books.deleteBookmark(itemId, b.timeSec); reloadBookmarks() },
            onDismiss = { showMarks = false },
        )
        if (showSleep) SleepTimerSheet(
            chapterEnd = chapter?.endSec, spoken = true, onDismiss = { showSleep = false },
            chapterName = chapter?.let { "Ch. ${chapterIndex + 1}" }, listening = listening,
            onListening = { f -> scope.launch { graph.settings.setListening(f) } },
        )
        if (showChapters) ChaptersSheet(chapters, total, onDismiss = { showChapters = false })
    }
}

/**
 * Hoja de capítulos (lienzo "Chapters sheet", aprobado): sube con resorte y se cierra arrastrando.
 * Los ya escuchados con una marca, el actual resaltado con barras animadas y lo que le queda, el resto
 * numerados. Tocar uno salta a su inicio.
 */
@Composable
fun ChaptersSheet(
    chapters: List<Chapter>, totalSec: Double, onDismiss: () -> Unit,
    /** Posición fija (ficha de un libro que no suena); null = la del reproductor. */
    position: Double? = null,
    /** Qué hacer al elegir un capítulo; null = saltar en el reproductor. */
    onPick: ((Chapter) -> Unit)? = null,
    /** En el panel del reproductor (tablet y tele) en vez de en una hoja. */
    inline: Boolean = false,
) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val live by player.rememberGlobalSec(500)
    val pos = position ?: live
    val current = chapters.indexOfLast { it.startSec <= pos + 0.5 }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { if (current > 3) list.scrollToItem(current - 3) }
    val wrap: @Composable (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) -> Unit =
        if (inline) { body -> Column(Modifier.fillMaxSize()) { body() } }
        else { body -> ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = c.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) { body() } }
    wrap {
        if (!inline) Row(Modifier.padding(start = 24.dp, end = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chapters", style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(600)))
                Text("${chapters.size} chapters · ${hm(totalSec)}", fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(if (inline) 1f else 0.72f).padding(horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(chapters) { i, ch ->
                val done = i < current
                val active = i == current
                val bg = if (active) c.primary.copy(alpha = 0.16f).compositeOver(if (inline) c.surfaceContainerLow else c.surfaceContainer) else Color.Transparent
                Row(
                    Modifier.fillMaxWidth().height(52.dp).background(bg, RoundedCornerShape(16.dp))
                        .clickable { onPick?.invoke(ch) ?: player.seekGlobal(ch.startSec); onDismiss() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                        when {
                            active -> EqualizerBars(c.primary, player.isPlaying && position == null)
                            done -> Icon(Icons.Rounded.Check, contentDescription = "Listened", tint = c.outline, modifier = Modifier.size(20.dp))
                            else -> Text("${i + 1}", fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
                        }
                    }
                    Text(
                        ch.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight(if (active) 600 else 450),
                        color = when { active -> c.primary; done -> c.outline; else -> c.onSurface },
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    )
                    Text(
                        if (active) "${spokenDuration((ch.endSec - pos).coerceAtLeast(0.0))} left" else formatDuration(((ch.endSec - ch.startSec) * 1000).toLong()),
                        fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = if (active) c.primary else c.onSurfaceVariant,
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
