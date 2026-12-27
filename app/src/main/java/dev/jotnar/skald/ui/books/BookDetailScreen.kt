@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.books

import dev.jotnar.skald.data.books.chapterPosition
import dev.jotnar.skald.ui.player.chapterLabel
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.books.BookDetail
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.ErrorMessage
import dev.jotnar.skald.ui.music.Loadable
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.rememberGlobalSec
import dev.jotnar.skald.ui.theme.SpokenTheme

/**
 * Ficha del libro (lienzo "Audiobook detail", aprobado): portada de libro y datos al lado, progreso,
 * "Resume · Ch. N" y marcar como terminado, sinopsis plegable y los capítulos alrededor del actual
 * ("All N" abre la hoja con todos).
 */
@Composable
fun BookDetailScreen(vm: BookDetailViewModel, onBack: () -> Unit, bottomBar: @Composable () -> Unit) = SpokenTheme(podcast = false) {
    val c = MaterialTheme.colorScheme
    Scaffold(containerColor = c.surface, contentColor = c.onSurface, bottomBar = bottomBar) { padding ->
        Column(Modifier.fillMaxSize()) {
            val d = (vm.state as? Loadable.Ready)?.value
            Row(Modifier.statusBarsPadding().height(64.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) }
                Spacer(Modifier.weight(1f))
                if (d != null) {
                    val downloads = dev.jotnar.skald.ui.components.LocalDownloads.current
                    dev.jotnar.skald.ui.components.DownloadButton(dev.jotnar.skald.data.downloads.Downloads.bookGroup(d.book.id), str(R.string.this_audiobook)) {
                        vm.download(d.book.id, null, downloads)
                    }
                    BookMenu(vm, d)
                }
            }
            Box(Modifier.weight(1f)) {
                when (val s = vm.state) {
                    Loadable.Loading -> CenteredLoading()
                    is Loadable.Failed -> ErrorMessage(s.message, vm::load)
                    is Loadable.Ready -> BookContent(vm, s.value, padding)
                }
            }
        }
        vm.playError?.let { ErrorSnack(it) { vm.playError = null } }
    }
}

@Composable
private fun BookMenu(vm: BookDetailViewModel, d: BookDetail) {
    var open by remember { mutableStateOf(false) }
    var chapters by remember { mutableStateOf(false) }
    val finished = d.book.progress?.finished == true
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (d.chapters.isNotEmpty()) DropdownMenuItem(text = { Text(str(R.string.all_chapters)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null) }, onClick = { open = false; chapters = true })
            if (LocalPlayer.current.current?.absItemId != d.book.id) {
                val ref = dev.jotnar.skald.data.history.SpokenRef(d.book.id, null, d.book.title, d.book.author, d.book.cover)
                dev.jotnar.skald.ui.player.UpNextItems(ref) { open = false }
            }
            DropdownMenuItem(
                text = { Text(if (finished) str(R.string.mark_as_not_finished) else str(R.string.mark_as_finished)) }, leadingIcon = { Icon(Icons.Rounded.DoneAll, null) },
                onClick = { open = false; vm.setFinished(!finished) },
            )
        }
    }
    if (chapters) BookChapters(vm, d) { chapters = false }
}

/** Hoja con todos los capítulos: salta si el libro suena, si no empieza en ese capítulo. */
@Composable
private fun BookChapters(vm: BookDetailViewModel, d: BookDetail, onDismiss: () -> Unit) {
    val player = LocalPlayer.current
    val b = d.book
    val playingThis = player.current?.absItemId == b.id && player.current?.absEpisodeId == null
    dev.jotnar.skald.ui.player.ChaptersSheet(
        d.chapters, b.durationSec, onDismiss,
        position = if (playingThis) null else b.progress?.currentSec ?: -1.0,
        onPick = { ch ->
            if (playingThis) player.seekGlobal(ch.startSec)
            else vm.start(b.id, null) { s, speed -> player.playSession(s.copy(startSec = ch.startSec), speed) }
        },
    )
}

@Composable
private fun BookContent(vm: BookDetailViewModel, d: BookDetail, padding: PaddingValues) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val b = d.book
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 24.dp.toPx() }
    val parts = List(4) { entrance(40L + it * 70L, m.defaultSpatialSpec()) }
    val playingThis = player.current?.absItemId == b.id && player.current?.absEpisodeId == null
    val livePos by player.rememberGlobalSec(1000)
    val pos = if (playingThis) livePos else b.progress?.currentSec ?: 0.0
    val finished = b.progress?.finished == true
    val started = pos > 0 && !finished
    val currentIdx = d.chapters.indexOfLast { it.startSec <= pos + 0.5 }.coerceAtLeast(0)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var allChapters by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp), modifier = Modifier.fillMaxSize()) {
        item(key = "head") {
            // Al menos como la portada; crece si el título, el narrador y la serie no caben (letra grande, títulos largos).
            Row(Modifier.padding(horizontal = 20.dp).heightIn(min = 190.dp).height(IntrinsicSize.Min).rise(parts[0].value, px)) {
                Cover(b.cover, Modifier.size(132.dp, 190.dp), RoundedCornerShape(16.dp), Icons.Rounded.AutoStories)
                Column(Modifier.weight(1f).padding(start = 18.dp, top = 4.dp)) {
                    Text(b.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight(600)), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(b.author, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    b.narrator?.let { Text(str(R.string.read_by, it), fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)) }
                    Text(
                        listOfNotNull(hm(b.durationSec), d.chapters.size.takeIf { it > 0 }?.let { "$it chapters" }, b.series).joinToString(" · "),
                        fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    val frac = if (finished) 1f else if (b.durationSec > 0) (pos / b.durationSec).toFloat() else 0f
                    SlimProgress(frac, Modifier.padding(top = 8.dp), height = 6.dp)
                    Text(
                        when {
                            finished -> str(R.string.finished)
                            started -> str(R.string.percent_and_left, (frac * 100).toInt(), hm((b.durationSec - pos).coerceAtLeast(0.0)))
                            else -> str(R.string.not_started)
                        },
                        fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        item(key = "actions") {
            Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp).rise(parts[1].value, px), verticalAlignment = Alignment.CenterVertically) {
                val source = remember { MutableInteractionSource() }
                val scale by pressScale(source)
                Surface(
                    onClick = { if (playingThis) player.toggle() else vm.start(b.id, null) { s, speed -> player.playSession(s, speed) } },
                    interactionSource = source, shape = RoundedCornerShape(28.dp), color = c.primary, contentColor = c.onPrimary,
                    modifier = Modifier.weight(1f).height(56.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                ) {
                    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        if (vm.starting != null) LoadingIndicator(Modifier.size(32.dp), color = c.onPrimary)
                        else {
                            Icon(if (playingThis && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                            val ch = d.chapters.getOrNull(currentIdx)?.let { " · " + chapterLabel(d.chapters, currentIdx) }.orEmpty()
                            Text(
                                when { playingThis && player.isPlaying -> str(R.string.pause); playingThis || started -> str(R.string.resume, ch); finished -> str(R.string.listen_again); else -> str(R.string.play) },
                                fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                            )
                        }
                    }
                }
                val bg by animateColorAsState(if (finished) c.primaryContainer else c.surfaceContainerHighest, m.defaultEffectsSpec(), label = "done")
                Surface(
                    onClick = { vm.setFinished(!finished) }, shape = RoundedCornerShape(18.dp), color = bg,
                    contentColor = if (finished) c.onPrimaryContainer else c.onSurface, modifier = Modifier.padding(start = 8.dp).size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DoneAll, contentDescription = if (finished) str(R.string.mark_as_not_finished) else str(R.string.mark_as_finished)) }
                }
            }
        }
        d.description?.takeIf { it.isNotBlank() }?.let { text ->
            item(key = "about") {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp).rise(parts[2].value, px)) {
                    Text(
                        text, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 21.sp, color = c.onSurfaceVariant,
                        maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(m.defaultSpatialSpec()),
                    )
                    Text(if (expanded) str(R.string.less) else str(R.string.more), fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(550), color = c.primary,
                        modifier = Modifier.padding(top = 2.dp).clickable { expanded = !expanded })
                }
            }
        }
        if (d.chapters.isNotEmpty()) {
            item(key = "chTitle") {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 8.dp).rise(parts[3].value, px), verticalAlignment = Alignment.CenterVertically) {
                    Text(str(R.string.chapters), fontFamily = GoogleSans, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight(600), modifier = Modifier.weight(1f))
                    Text(str(R.string.all, d.chapters.size), fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(550), color = c.primary,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { allChapters = true }.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
            val from = if (started || playingThis) (currentIdx - 2).coerceAtLeast(0) else 0
            val window = d.chapters.drop(from).take(4)
            items(window.size, key = { "ch" + (from + it) }) { k ->
                val i = from + k
                val ch = window[k]
                val active = (started || playingThis) && i == currentIdx
                val done = (started || playingThis) && i < currentIdx || finished
                Row(
                    Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (active) c.primary.copy(alpha = 0.10f).compositeOver(c.surface) else Color.Transparent)
                        .clickable {
                            if (playingThis) player.seekGlobal(ch.startSec)
                            else vm.start(b.id, null) { s, speed -> player.playSession(s.copy(startSec = ch.startSec), speed) }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp).rise(parts[3].value, px),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                        when {
                            active -> EqualizerBars(c.primary, playingThis && player.isPlaying)
                            done -> Icon(Icons.Rounded.Check, contentDescription = str(R.string.listened), tint = c.outline, modifier = Modifier.size(20.dp))
                            else -> Text(chapterPosition(d.chapters, i)?.toString().orEmpty(), fontFamily = GoogleSans, fontSize = 14.sp, color = c.onSurfaceVariant)
                        }
                    }
                    Text(
                        ch.title, fontFamily = GoogleSans, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(if (active) 600 else 450),
                        color = when { active -> c.primary; done -> c.outline; else -> c.onSurface }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    )
                    Text(
                        if (active) str(R.string.left, spokenDuration((ch.endSec - pos).coerceAtLeast(0.0))) else formatDuration(((ch.endSec - ch.startSec) * 1000).toLong()),
                        fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (allChapters) BookChapters(vm, d) { allChapters = false }
}
