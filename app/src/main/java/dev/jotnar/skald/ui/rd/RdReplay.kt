package dev.jotnar.skald.ui.rd

import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.l10n.L10n
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import android.widget.Toast
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.jotnar.skald.core.suspendRunCatching
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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

internal fun hourText(h: Int) = when {
    L10n.locale.language == "es" -> "$h:00"
    h == 0 -> "12 am"
    h < 12 -> "$h am"
    h == 12 -> "12 pm"
    else -> "${h - 12} pm"
}

private fun spokenText(sec: Double): String {
    val m = (sec / 60).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else str(R.string.min, m)
}

/**
 * Replay (tableros RDReplay y RDReplayMore): periodo, minutos, canciones, horas de libros, "Watch your
 * …", top canciones y artistas, el reloj de escucha y libros y podcasts. Todo se cuenta en el teléfono.
 */
@Composable
fun RdReplay(vm: ReplayViewModel, bar: @Composable () -> Unit, onStory: () -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit, onBook: (String) -> Unit, onPodcast: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    val plays by vm.plays.collectAsStateWithLifecycle()
    val s = remember(plays, vm.spoken, vm.period) { vm.summary(plays) }
    val sharer = rememberReplaySharer(s, vm.covers)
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
                        RdTopRow { RdIconButton(Icons.Outlined.Share, str(R.string.share), { sharer.share(null) }, bg = c.s2, iconSize = 22.dp) }
                        RdH1(str(R.string.replay))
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
                            Text(str(R.string.watch_your, s.name), style = rd(16, 700), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
                if (s.topSongs.isNotEmpty()) item(key = "songs") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2(str(R.string.top_songs))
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
                                Text(plural(R.plurals.plays, t.count), style = rd(13), color = c.onv)
                            }
                        }
                    }
                }
                if (s.topArtists.isNotEmpty()) item(key = "artists") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2(str(R.string.top_artists))
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                            items(s.topArtists.take(8), key = { it.id ?: it.name }) { a ->
                                Column(
                                    Modifier.width(116.dp).clickable(enabled = a.id != null) { a.id?.let(onArtist) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Cover(a.cover, Modifier.size(72.dp), CircleShape, Icons.Rounded.Person)
                                    Text(a.name, style = rd(13, 650), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                    Text(str(R.string.min_5, Replay.number(a.minutes)), style = rd(12), color = c.onv)
                                }
                            }
                        }
                    }
                }
                if (!s.isEmpty) item(key = "clock") { ListeningClock(s, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) }
                if (s.spoken.isNotEmpty()) item(key = "spoken") {
                    Column(Modifier.padding(top = 24.dp)) {
                        RdH2(str(R.string.books_podcasts))
                        s.spoken.take(6).forEachIndexed { i, b ->
                            val when_ = when (s.period) { ReplayPeriod.Week -> str(R.string.this_week); ReplayPeriod.Month -> str(R.string.this_month); ReplayPeriod.Year -> str(R.string.this_year); else -> str(R.string.in_all) }
                            val sub = if (b.progress >= 0.99 && !b.podcast) str(R.string.finished) else "${spokenText(b.sec)} $when_" + if (!b.podcast && b.progress > 0) str(R.string.read, (b.progress * 100).toInt()) else ""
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
                            str(R.string.counted_on_this_phone_from_what),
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
                Text(str(R.string.minutes_listened), style = rd(13, 650), modifier = Modifier.graphicsLayer { alpha = 0.85f })
                val shown by animateFloatAsState(s.minutes.toFloat(), MaterialTheme.motionScheme.slowEffectsSpec(), label = "minutes")
                Text(Replay.number(shown.toInt()), style = rd(52, 800, 60.sp, (-1.5).sp), maxLines = 1, modifier = Modifier.padding(top = 18.dp))
                val change = s.changePercent
                if (change != null && s.previousName != null) Text(
                    str(R.string.change_on, (if (change >= 0) "+" else "−") + kotlin.math.abs(change), s.previousName), style = rd(13), modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SmallTile(Replay.number(s.songsPlayed), str(R.string.songs_played), c.tertiaryContainer, c.onTertiaryContainer, Modifier.weight(1f))
            val h = s.spokenMinutes / 60
            SmallTile(if (h > 0) "$h h" else str(R.string.min_6, s.spokenMinutes), str(R.string.of_audiobooks), c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f))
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
            Text(str(R.string.your_listening_clock), style = rd(18, 750))
            s.peakHour?.let { Text(str(R.string.you_listen_most_around, hourText(it)), style = rd(13), color = c.onv, modifier = Modifier.padding(top = 2.dp)) }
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
 * "Watch your …" (tablero RDReplayStory): pantallas que pasan solas cada 5 s, con la portada en grande
 * sobre la mancha de color; tocar a la izquierda vuelve y a la derecha avanza. Cada una se puede compartir.
 */
@Composable
fun RdReplayStory(vm: ReplayViewModel, onClose: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val plays by vm.plays.collectAsStateWithLifecycle()
    val s = remember(plays, vm.spoken, vm.period) { vm.summary(plays) }
    val slides = remember(s, vm.covers) { replaySlides(s, vm.covers) }
    var index by remember { mutableIntStateOf(0) }
    val sharer = rememberReplaySharer(s, vm.covers)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(index) { progress.snapTo(0f) }
    // Se para mientras se comparte: al volver sigue en la misma pantalla.
    LaunchedEffect(index, sharer.busy) {
        if (sharer.busy) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            progress.animateTo(1f, tween((5000 * (1f - progress.value)).toInt(), easing = LinearEasing))
            if (index < slides.lastIndex) index++
        }
    }
    val current = slides[index.coerceAtMost(slides.lastIndex)]
    val cover = current.art ?: s.topSongs.firstOrNull()?.play?.cover ?: s.spoken.firstOrNull()?.let { vm.covers[it.itemId] }
    // Sin Surface el texto saldría en negro.
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides c.onSurface) {
        Box(
            Modifier.fillMaxSize().background(c.background).semantics {
                customActions = listOf(
                    CustomAccessibilityAction(str(R.string.next_card)) { if (index < slides.lastIndex) index++ else onClose(); true },
                    CustomAccessibilityAction(str(R.string.previous_card)) { if (index > 0) index--; true },
                    CustomAccessibilityAction(str(R.string.close)) { onClose(); true },
                )
            }.pointerInput(slides.size) {
                detectTapGestures { o -> if (o.x < size.width / 3) { if (index > 0) index-- } else if (index < slides.lastIndex) index++ else onClose() }
            },
        ) {
            if (cover != null) AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(40.dp).graphicsLayer { alpha = 0.35f; scaleX = 1.3f; scaleY = 1.3f })
            Box(Modifier.fillMaxSize().background(c.background.copy(alpha = 0.45f)))
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    slides.indices.forEach { i ->
                        val f = when { i < index -> 1f; i == index -> progress.value; else -> 0f }
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(c.onSurface.copy(alpha = 0.25f))) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(c.onSurface))
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp))
                    Text(str(R.string.skald_replay, s.name.replaceFirstChar { it.uppercase() }), style = rd(14, 650), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    RdIconButton(Icons.Rounded.Close, str(R.string.close), onClose, fg = c.onSurface)
                }
                AnimatedContent(index, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.92f)) togetherWith fadeOut() }, label = "story", modifier = Modifier.weight(1f)) { i ->
                    SlideView(slides[i.coerceAtMost(slides.lastIndex)])
                }
                // La última pantalla comparte el resumen entero.
                val last = index >= slides.lastIndex
                Surface(
                    onClick = { sharer.share(if (last) null else current) }, shape = CircleShape, color = c.primary, contentColor = c.onPrimary,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 20.dp).height(52.dp),
                ) {
                    Row(Modifier.padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(20.dp))
                        Text(if (last) str(R.string.share_your_replay) else str(R.string.share_this), style = rd(16, 700), modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

/** Crea la imagen y abre el panel de compartir; [busy] mientras tanto, para no lanzar dos. */
private class ReplaySharer(val busy: Boolean, val share: (ReplaySlide?) -> Unit)

@Composable
private fun rememberReplaySharer(s: ReplaySummary, covers: Map<String, String>): ReplaySharer {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return ReplaySharer(busy) { slide ->
        if (!busy && !s.isEmpty) {
            busy = true
            scope.launch {
                try {
                    suspendRunCatching { shareReplay(context, s, covers, c, slide) }
                        .onFailure { Toast.makeText(context, str(R.string.couldnt_create_the_image), Toast.LENGTH_SHORT).show() }
                } finally {
                    busy = false
                }
            }
        }
    }
}

private fun replaySlides(s: ReplaySummary, covers: Map<String, String>): List<ReplaySlide> = buildList {
    val hours = s.minutes / 60
    add(
        ReplaySlide(
            str(R.string.you_listened_for), Replay.number(s.minutes), str(R.string.minutes),
            if (hours > 0) plural(R.plurals.hours_of_sound, hours, hours, s.name) else str(R.string.a_good_start),
            s.peakHour?.let { str(R.string.your_favourite_hour_was, hourText(it)) } ?: "",
        ),
    )
    s.topArtists.firstOrNull()?.let { a ->
        add(
            ReplaySlide(
                str(R.string.your_top_artist), a.name, Replay.number(a.minutes), str(R.string.minutes_together), plural(R.plurals.artists_in_all, s.artists),
                art = a.cover, round = true,
                extras = s.topSongs.filter { it.play.artist == a.name }.mapNotNull { it.play.cover }.distinct().filter { it != a.cover }.take(3),
            ),
        )
    }
    s.topSongs.firstOrNull()?.let { t ->
        add(ReplaySlide(str(R.string.your_top_song), t.play.title, "${t.count}", plural(R.plurals.plays_word, t.count), t.play.artist, art = t.play.cover))
    }
    if (s.songsPlayed > 0) add(ReplaySlide(str(R.string.you_played), Replay.number(s.songsPlayed), plural(R.plurals.songs_word, s.songsPlayed), plural(R.plurals.from_albums, s.albums)))
    s.spoken.firstOrNull { !it.podcast }?.let { b ->
        val (n, unit) = listened(b.sec)
        add(ReplaySlide(str(R.string.your_top_book), b.title, n, unit, b.author, art = covers[b.itemId], book = true))
    }
    s.spoken.firstOrNull { it.podcast }?.let { p ->
        val (n, unit) = listened(p.sec)
        add(ReplaySlide(str(R.string.your_top_podcast), p.title, n, unit, plural(R.plurals.episodes_in_all, s.episodes), art = covers[p.itemId], book = true))
    }
    add(ReplaySlide(str(R.string.that_was_your), s.name.replaceFirstChar { it.uppercase() }, "", str(R.string.thanks_for_listening_with_skald), str(R.string.counted_on_this_phone_nothing_is)))
}

private val BlobShape = GenericShape { size, _ ->
    for (i in 0..360 step 2) {
        val a = (i * PI / 180).toFloat()
        val x = size.width / 2 * (1 + blobRadius(a) * cos(a))
        val y = size.height / 2 * (1 + blobRadius(a) * sin(a))
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** El contenido de una pantalla de la historia; la mancha se ajusta al alto que haya (tablet apaisada). */
@Composable
private fun SlideView(sl: ReplaySlide) {
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val art = minOf(maxWidth * 0.84f, maxHeight * 0.5f, 420.dp)
        val roomy = maxHeight > 560.dp
        val fill = if (sl.book) c.tertiaryContainer else c.primary
        val ink = if (sl.book) c.onTertiaryContainer else c.onPrimary
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(sl.lead, style = rd(24, 800), textAlign = TextAlign.Center)
            Box(Modifier.padding(vertical = 16.dp).size(art), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().clip(BlobShape).background(fill))
                if (sl.art != null) {
                    Cover(sl.art, Modifier.size(art * 0.72f), if (sl.round) CircleShape else RoundedCornerShape(24.dp))
                } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val long = sl.big.length > 6
                    Text(sl.big, style = rd(if (long) 52 else 88, 850, if (long) 60.sp else 96.sp, (-2).sp), color = ink, maxLines = 1)
                    if (sl.unit.isNotEmpty()) Text(sl.unit, style = rd(22, 700), color = ink)
                }
            }
            val side = Modifier.padding(horizontal = 32.dp)
            if (sl.art != null) {
                Text(sl.big, style = rd(32, 850, 38.sp), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = side)
                Text("${sl.unit} ${sl.line}", style = rd(18, 650), color = c.primary, textAlign = TextAlign.Center, modifier = side.padding(top = 4.dp))
            } else {
                Text(sl.line, style = rd(24, 750, 30.sp), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = side)
            }
            if (sl.note.isNotEmpty()) Text(sl.note, style = rd(15), color = c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, modifier = side.padding(top = 8.dp))
            if (roomy && sl.extras.isNotEmpty()) Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                sl.extras.forEach { Cover(it, Modifier.size(64.dp), RoundedCornerShape(16.dp)) }
            }
        }
    }
}
