package dev.jotnar.skald.ui.rd

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.jotnar.skald.data.replay.Replay
import dev.jotnar.skald.data.replay.ReplayPeriod
import dev.jotnar.skald.data.replay.ReplaySummary
import dev.jotnar.skald.ui.components.Cover

private fun hourText(h: Int) = when {
    h == 0 -> "12 am"
    h < 12 -> "$h am"
    h == 12 -> "12 pm"
    else -> "${h - 12} pm"
}

private fun spokenText(sec: Double): String {
    val m = (sec / 60).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

private fun share(context: android.content.Context, s: ReplaySummary) {
    val text = buildString {
        append("My Skald Replay · ${s.name.replaceFirstChar { it.uppercase() }}: ${Replay.number(s.minutes)} minutes listened")
        s.topArtists.firstOrNull()?.let { append(". Top artist: ${it.name}") }
        s.topSongs.firstOrNull()?.let { append(". Top song: ${it.play.title}") }
        s.spoken.firstOrNull { !it.podcast }?.let { append(". Top book: ${it.title}") }
        append(".")
    }
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share your Replay"))
}

/**
 * Replay (tableros RDReplay y RDReplayMore): periodo, minutos, canciones, horas de libros, "Watch your
 * …", top canciones y artistas, el reloj de escucha y libros y podcasts. Todo se cuenta en el teléfono.
 */
@Composable
fun RdReplay(vm: ReplayViewModel, bar: @Composable () -> Unit, onStory: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val plays by vm.plays.collectAsStateWithLifecycle()
    val s = remember(plays, vm.spoken, vm.period) { vm.summary(plays) }
    val list = rememberLazyListState()
    val scroll by remember { derivedStateOf { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset.toFloat() else 900f } }
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            RdBackdrop(s.topSongs.firstOrNull()?.play?.cover ?: s.spoken.firstOrNull()?.let { vm.covers[it.itemId] }, 0.32f, scroll = scroll)
            RdStatusScrim(list)
            val side = rdCenterPad(maxWidth)
            LazyColumn(state = list, contentPadding = PaddingValues(start = side, end = side, bottom = rdBottomPadding()), modifier = Modifier.fillMaxSize()) {
                item(key = "top") {
                    Column {
                        RdTopRow { RdIconButton(Icons.Outlined.Share, "Share", { share(context, s) }, bg = c.s2, iconSize = 22.dp) }
                        RdH1("Replay")
                        PeriodSwitch(vm.period) { vm.period = it }
                    }
                }
                item(key = "tiles") { Tiles(s, Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).rdEnter(0)) }
                item(key = "watch") {
                    Surface(
                        onClick = onStory, enabled = !s.isEmpty, shape = CircleShape, color = c.primary, contentColor = c.onPrimary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().height(56.dp).rdEnter(1),
                    ) {
                        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayCircle, null, Modifier.size(24.dp))
                            Text("Watch your ${s.name}", style = rd(16, 700), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                if (s.topSongs.isNotEmpty()) item(key = "songs") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2("Top songs")
                        s.topSongs.take(5).forEachIndexed { i, t ->
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = t.play.albumId != null) { t.play.albumId?.let(onAlbum) }
                                    .padding(horizontal = 20.dp, vertical = 4.dp).height(56.dp).rdEnter(i),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("${i + 1}", style = rd(20, 800), color = if (i == 0) c.primary else c.onv, modifier = Modifier.width(22.dp))
                                Cover(t.play.cover, Modifier.size(52.dp), RoundedCornerShape(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(t.play.title, style = rd(16, 650), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(t.play.artist, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text(if (t.count == 1) "1 play" else "${t.count} plays", style = rd(13), color = c.onv)
                            }
                        }
                    }
                }
                if (s.topArtists.isNotEmpty()) item(key = "artists") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2("Top artists")
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                            items(s.topArtists.take(8), key = { it.id ?: it.name }) { a ->
                                Column(
                                    Modifier.width(116.dp).clickable(enabled = a.id != null) { a.id?.let(onArtist) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Cover(a.cover, Modifier.size(72.dp), CircleShape, Icons.Rounded.Person)
                                    Text(a.name, style = rd(13, 650), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                    Text("${Replay.number(a.minutes)} min", style = rd(12), color = c.onv)
                                }
                            }
                        }
                    }
                }
                if (!s.isEmpty) item(key = "clock") { ListeningClock(s, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) }
                if (s.spoken.isNotEmpty()) item(key = "spoken") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2("Books & podcasts")
                        s.spoken.take(6).forEachIndexed { i, b ->
                            val when_ = when (s.period) { ReplayPeriod.Week -> "this week"; ReplayPeriod.Month -> "this month"; ReplayPeriod.Year -> "this year"; else -> "in all" }
                            val sub = if (b.progress >= 0.99 && !b.podcast) "Finished" else "${spokenText(b.sec)} $when_" + if (!b.podcast && b.progress > 0) " · ${(b.progress * 100).toInt()}% read" else ""
                            RdRow(
                                vm.covers[b.itemId], b.title, sub, { if (b.podcast) onPodcast(b.itemId) else onBook(b.itemId) },
                                placeholder = if (b.podcast) Icons.Rounded.Podcasts else Icons.Rounded.AutoStories, modifier = Modifier.rdEnter(i),
                            )
                        }
                    }
                }
                item(key = "note") {
                    Row(
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.s1).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(20.dp), tint = c.onv)
                        Text(
                            "Counted on this phone from what you play, plus the listening time Audiobookshelf already keeps. Nothing is sent anywhere.",
                            style = rd(13, line = 18.sp), color = c.onv,
                        )
                    }
                }
            }
            Box(Modifier.align(Alignment.BottomCenter)) { bar() }
        }
    }
}

@Composable
private fun PeriodSwitch(period: ReplayPeriod, onPick: (ReplayPeriod) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().height(44.dp).clip(CircleShape).background(c.s2).padding(4.dp)) {
        ReplayPeriod.entries.forEach { p ->
            val on = p == period
            val bg by animateColorAsState(if (on) c.onSurface else c.onSurface.copy(alpha = 0f), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "period")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(bg).clickable { onPick(p) },
                contentAlignment = Alignment.Center,
            ) { Text(p.label, style = rd(14, 650), color = if (on) c.background else c.onv) }
        }
    }
}

@Composable
private fun Tiles(s: ReplaySummary, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(176.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = RoundedCornerShape(32.dp), color = c.primaryContainer, contentColor = c.onPrimaryContainer, modifier = Modifier.weight(1.25f).fillMaxHeight()) {
            Column(Modifier.padding(18.dp)) {
                Text("Minutes listened", style = rd(13, 650), modifier = Modifier.graphicsLayer { alpha = 0.85f })
                val shown by animateFloatAsState(s.minutes.toFloat(), MaterialTheme.motionScheme.slowEffectsSpec(), label = "minutes")
                Text(Replay.number(shown.toInt()), style = rd(52, 800, 60.sp, (-1.5).sp), maxLines = 1, modifier = Modifier.padding(top = 18.dp))
                val change = s.changePercent
                if (change != null && s.previousName != null) Text(
                    (if (change >= 0) "+" else "−") + "${kotlin.math.abs(change)}% on ${s.previousName}", style = rd(13), modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallTile(Replay.number(s.songsPlayed), "songs played", c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f))
            val h = s.spokenMinutes / 60
            SmallTile(if (h > 0) "$h h" else "${s.spokenMinutes} min", "of audiobooks", c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SmallTile(value: String, label: String, bg: Color, fg: Color, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(24.dp), color = bg, contentColor = fg, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(value, style = rd(26, 800), maxLines = 1)
            Text(label, style = rd(12, 600), maxLines = 1)
        }
    }
}

/** Reloj de escucha: 24 barras, las de las horas punta en primario. */
@Composable
private fun ListeningClock(s: ReplaySummary, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val max = (s.clock.maxOrNull() ?: 0).coerceAtLeast(1)
    Surface(shape = RoundedCornerShape(28.dp), color = c.s2, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text("Your listening clock", style = rd(18, 750))
            s.peakHour?.let { Text("You listen most around ${hourText(it)}", style = rd(13), color = c.onv, modifier = Modifier.padding(top = 2.dp)) }
            Row(Modifier.padding(top = 16.dp).fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                s.clock.forEachIndexed { i, m ->
                    val f by animateFloatAsState(m.toFloat() / max, MaterialTheme.motionScheme.slowSpatialSpec(), label = "bar$i")
                    Box(Modifier.weight(1f).height((120 * f).coerceAtLeast(4f).dp).clip(RoundedCornerShape(4.dp)).background(if (m >= max * 0.8f) c.primary else c.dim))
                }
            }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("12 am", "6 am", "12 pm", "6 pm", "11 pm").forEach { Text(it, style = rd(11), color = c.onv) }
            }
        }
    }
}

/**
 * "Watch your …" (tablero RDReplayStory): pantallas que pasan solas cada 5 s, con la mancha de color
 * primario girada; tocar a la izquierda vuelve y a la derecha avanza.
 */
@Composable
fun RdReplayStory(vm: ReplayViewModel, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val plays by vm.plays.collectAsStateWithLifecycle()
    val s = remember(plays, vm.spoken, vm.period) { vm.summary(plays) }
    data class Slide(val lead: String, val big: String, val unit: String, val line: String, val note: String)
    val slides = remember(s) {
        buildList {
            val hours = s.minutes / 60
            add(Slide("You listened for", Replay.number(s.minutes), "minutes", if (hours > 0) "That is $hours hours of sound, ${s.name}." else "A good start.", s.peakHour?.let { "Your favourite hour was ${hourText(it)}." } ?: ""))
            s.topArtists.firstOrNull()?.let { add(Slide("Your top artist", Replay.number(it.minutes), "minutes", it.name, "${s.artists} artists in all.")) }
            s.topSongs.firstOrNull()?.let { add(Slide("Your top song", "${it.count}", if (it.count == 1) "play" else "plays", it.play.title, it.play.artist)) }
            if (s.songsPlayed > 0) add(Slide("You played", Replay.number(s.songsPlayed), "songs", "From ${s.albums} albums.", ""))
            s.spoken.firstOrNull { !it.podcast }?.let { add(Slide("Your top book", "${(it.sec / 3600).toInt().coerceAtLeast(0)}", "hours", it.title, it.author)) }
            s.spoken.firstOrNull { it.podcast }?.let { add(Slide("Your top podcast", "${(it.sec / 60).toInt()}", "minutes", it.title, "${s.episodes} episodes in all.")) }
            add(Slide("That was your", s.name.replaceFirstChar { it.uppercase() }, "", "Thanks for listening with Skald.", "Counted on this phone. Nothing is sent anywhere."))
        }
    }
    var index by remember { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(5000, easing = LinearEasing))
        if (index < slides.lastIndex) index++
    }
    val cover = s.topSongs.firstOrNull()?.play?.cover ?: s.spoken.firstOrNull()?.let { vm.covers[it.itemId] }
    Box(
        Modifier.fillMaxSize().background(c.background).pointerInput(slides.size) {
            detectTapGestures { o -> if (o.x < size.width / 3) { if (index > 0) index-- } else if (index < slides.lastIndex) index++ else onClose() }
        },
    ) {
        if (cover != null) AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(40.dp).graphicsLayer { alpha = 0.55f; scaleX = 1.3f; scaleY = 1.3f })
        Box(Modifier.fillMaxSize().background(c.background.copy(alpha = 0.45f)))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                slides.indices.forEach { i ->
                    val f = when { i < index -> 1f; i == index -> progress.value; else -> 0f }
                    Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(Color.White))
                    }
                }
            }
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RdIconButton(Icons.Rounded.Share, "Share", { share(context, s) }, fg = Color.White)
                Text("Skald Replay · ${s.name.replaceFirstChar { it.uppercase() }}", style = rd(14, 650), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                RdIconButton(Icons.Rounded.Close, "Close", onClose, fg = Color.White)
            }
            AnimatedContent(index, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith fadeOut() }, label = "story", modifier = Modifier.weight(1f)) { i ->
                val sl = slides[i]
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 96.dp).size(300.dp), contentAlignment = Alignment.Center) {
                        val turn by animateFloatAsState(if (i % 2 == 0) -8f else 6f, MaterialTheme.motionScheme.slowSpatialSpec(), label = "blob")
                        Box(Modifier.fillMaxSize().rotate(turn).clip(RoundedCornerShape(120.dp)).background(c.primary))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(sl.lead, style = rd(16, 700), color = c.onPrimary)
                            Text(sl.big, style = rd(if (sl.big.length > 6) 64 else 96, 850, if (sl.big.length > 6) 72.sp else 104.sp, (-3).sp), color = c.onPrimary, maxLines = 1)
                            if (sl.unit.isNotEmpty()) Text(sl.unit, style = rd(22, 700), color = c.onPrimary)
                        }
                    }
                    Text(sl.line, style = rd(26, 750, 32.sp), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 40.dp, end = 40.dp, top = 70.dp))
                    if (sl.note.isNotEmpty()) Text(sl.note, style = rd(15), color = c.onv, textAlign = TextAlign.Center, modifier = Modifier.padding(start = 40.dp, end = 40.dp, top = 12.dp))
                }
            }
            val covers = (s.topSongs.mapNotNull { it.play.cover } + s.spoken.mapNotNull { vm.covers[it.itemId] }).distinct().take(4)
            Row(Modifier.fillMaxWidth().padding(bottom = 40.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                covers.forEach { Cover(it, Modifier.size(56.dp), RoundedCornerShape(16.dp)) }
            }
        }
    }
}
