package dev.jotnar.skald.ui.rd

import dev.jotnar.skald.core.suspendRunCatching
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.books.Bookmark
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.data.eq.Presets
import dev.jotnar.skald.data.eq.bandGains
import dev.jotnar.skald.data.music.LOCAL
import dev.jotnar.skald.data.music.Lyrics
import dev.jotnar.skald.data.music.SRV
import dev.jotnar.skald.data.music.SongInfo
import dev.jotnar.skald.data.settings.Levelling
import dev.jotnar.skald.data.settings.Listening
import dev.jotnar.skald.data.settings.MusicPrefs
import dev.jotnar.skald.data.settings.Sound
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.EqualizerBars
import dev.jotnar.skald.ui.music.MixSeed
import dev.jotnar.skald.ui.music.canMix
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.music.rememberStartMix
import dev.jotnar.skald.ui.player.BookmarksSheet
import dev.jotnar.skald.ui.player.ChaptersSheet
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.LyricLines
import dev.jotnar.skald.ui.player.ShakeNotice
import dev.jotnar.skald.ui.player.SleepTimerSheet
import dev.jotnar.skald.ui.player.SpeedSoundSheet
import dev.jotnar.skald.ui.player.WaveSeek
import dev.jotnar.skald.ui.player.rememberGlobalSec
import dev.jotnar.skald.ui.player.rememberPosition
import dev.jotnar.skald.ui.player.rememberSleepLabel
import dev.jotnar.skald.ui.player.speedText
import dev.jotnar.skald.ui.setup.pressScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------------------------
// Piezas compartidas
// ---------------------------------------------------------------------------------------------

/** Arrastrar hacia abajo cierra el reproductor (lo que se arrastra se desplaza con el dedo). */
private class DragClose(val offset: Animatable<Float, *>)

@Composable
private fun rememberDragClose(): DragClose = remember { DragClose(Animatable(0f)) }

@Composable
private fun Modifier.dragToClose(d: DragClose, onClose: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val limit = with(LocalDensity.current) { 140.dp.toPx() }
    return draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { delta -> scope.launch { d.offset.snapTo((d.offset.value + delta).coerceAtLeast(0f)) } },
        onDragStopped = { v -> if (d.offset.value > limit || v > 2400f) onClose() else scope.launch { d.offset.animateTo(0f) } },
    )
}

/** Volumen del sistema (música): barra que se arrastra o se toca. */
@Composable
fun RdVolume(modifier: Modifier = Modifier, fill: Color = MaterialTheme.colorScheme.onSurface, height: Dp = 8.dp) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1 }
    var vol by remember { mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) }
    var dragging by remember { mutableStateOf(false) }
    // Los botones del teléfono también lo cambian.
    LaunchedEffect(Unit) { while (true) { delay(400); if (!dragging) vol = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: vol } }
    fun set(f: Float) {
        val v = (f * max).roundToInt().coerceIn(0, max)
        if (v != vol) { vol = v; suspendRunCatching { audio?.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0) } }
    }
    Row(modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.AutoMirrored.Rounded.VolumeMute, "Lower volume", Modifier.size(20.dp).clickable { set((vol - 1f) / max) }, tint = c.onv)
        BoxWithConstraints(
            Modifier.weight(1f).height(24.dp)
                .pointerInput(max) { detectTapGestures { set(it.x / size.width) } }
                .pointerInput(max) {
                    detectHorizontalDragGestures(onDragStart = { dragging = true; set(it.x / size.width) }, onDragEnd = { dragging = false }, onDragCancel = { dragging = false }) { ch, _ ->
                        set(ch.position.x / size.width)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.dim))
            Box(Modifier.width(maxWidth * (vol.toFloat() / max)).height(height).clip(CircleShape).background(fill))
        }
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Raise volume", Modifier.size(20.dp).clickable { set((vol + 1f) / max) }, tint = c.onv)
    }
}

/** Una acción de abajo (Lyrics / Play on / Queue…): 72 × 48, rellena si está activa. */
@Composable
private fun BottomAction(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = RoundedCornerShape(24.dp), color = if (active) c.secondaryContainer else Color.Transparent,
        contentColor = if (active) c.onSecondaryContainer else c.onv, modifier = Modifier.size(72.dp, 48.dp),
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(24.dp)) } }
}

/** Pausa grande 120 × 96: cuadrado redondeado mientras suena, más redondo en pausa. */
@Composable
private fun BigPause(playing: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val scale by pressScale(source)
    val corner by animateDpAsState(if (playing) 34.dp else 48.dp, m.fastSpatialSpec(), label = "corner")
    Surface(
        onClick = onClick, interactionSource = source, shape = RoundedCornerShape(corner), color = c.primary, contentColor = c.onPrimary,
        modifier = Modifier.size(120.dp, 96.dp).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(playing, transitionSpec = { fadeIn(m.fastEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "pp") { p ->
                Icon(if (p) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (p) "Pause" else "Play", Modifier.size(46.dp))
            }
        }
    }
}

/**
 * Mitad de abajo del reproductor (tableros RDPlayer y RDBookPlayer): barra ondulada, tiempos con la
 * píldora del formato o la velocidad, transporte, volumen y las tres acciones.
 */
@Composable
private fun PlayerBottom(
    progress: Float, left: String, right: String, onSeek: (Float) -> Unit, onDrag: (Float?) -> Unit,
    chipIcon: ImageVector, chip: String?, onChip: (() -> Unit)?,
    sideL: Triple<ImageVector, String, () -> Unit>, sideR: Triple<ImageVector, String, () -> Unit>, sideREnabled: Boolean,
    actions: @Composable RowScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp)) {
        WaveSeek(progress, player.isPlaying, onSeek, Modifier.fillMaxWidth(), onDrag = onDrag)
        Row(Modifier.fillMaxWidth().padding(top = 2.dp).height(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(left, style = rd(12, 600), color = c.onv, modifier = Modifier.weight(1f))
            if (chip != null) Row(
                Modifier.height(22.dp).clip(RoundedCornerShape(11.dp)).background(c.s2).then(if (onChip != null) Modifier.clickable(onClick = onChip) else Modifier).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(chipIcon, null, Modifier.size(14.dp), tint = c.onv)
                Text(chip, style = rd(12, 600), color = c.onv)
            }
            Text(right, style = rd(12, 600), color = c.onv, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(96.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            RdIconButton(sideL.first, sideL.second, sideL.third, size = 72.dp, bg = c.s3, fg = c.onSurface, iconSize = 34.dp)
            BigPause(player.isPlaying, player::toggle)
            RdIconButton(sideR.first, sideR.second, sideR.third, size = 72.dp, bg = c.s3, fg = c.onSurface, iconSize = 34.dp, enabled = sideREnabled)
        }
        player.error?.let { Text("Playback error: $it", style = rd(12), color = c.error, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) }
        RdVolume(Modifier.fillMaxWidth().padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, content = actions)
    }
}

/** Cabecera compacta de Letra y Cola: portada 56 (vuelve al reproductor), título, consola y favorito. */
@Composable
private fun CompactHeader(cover: String?, title: String, sub: String, onBack: () -> Unit, onConsole: () -> Unit, heart: (@Composable () -> Unit)?, modifier: Modifier, extra: (@Composable () -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp).height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Cover(cover, Modifier.size(56.dp).clickable(onClick = onBack), RoundedCornerShape(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = rd(18, 700), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = rd(14), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        extra?.invoke()
        RdIconButton(Icons.Rounded.Tune, "Sound console", onConsole, size = 44.dp, bg = c.s2, fg = c.onSurface, iconSize = 22.dp)
        heart?.invoke()
    }
}

/** Portada a sangre con el degradado y la barra de arriba (cerrar · de dónde suena · ⋮). */
@Composable
private fun PlayerHero(cover: String?, label: String, onClose: () -> Unit, onMore: () -> Unit, drag: DragClose, modifier: Modifier) {
    val m = MaterialTheme.motionScheme
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().clipToBounds().dragToClose(drag, onClose)) {
        // Tablet en vertical: la portada llena todo el hueco (con 520 dp quedaba una franja arriba).
        val height = if (maxWidth >= 600.dp) maxOf(520.dp, maxHeight) else 520.dp
        AnimatedContent(cover, transitionSpec = { fadeIn(m.slowEffectsSpec()) togetherWith fadeOut(m.slowEffectsSpec()) }, label = "hero", modifier = Modifier.align(Alignment.BottomCenter)) { url ->
            RdHeroImage(url, height, height - 190.dp, placeholder = Icons.Rounded.MusicNote)
        }
        Row(Modifier.statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RdScrimButton(Icons.Rounded.KeyboardArrowDown, "Close", onClose)
            Text(label, style = rd(13, 600), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            RdScrimButton(Icons.Rounded.MoreVert, "More", onMore)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Reproductor de música
// ---------------------------------------------------------------------------------------------

private fun qualityText(info: SongInfo?, fallback: String?): String? {
    val f = (info?.format ?: fallback)?.uppercase() ?: return null
    val depth = info?.bitDepth; val rate = info?.sampleRate
    return when {
        depth != null && rate != null && depth > 0 && rate > 0 -> "$f $depth/${rate / 1000}"
        info?.bitRate != null -> "$f ${info.bitRate}"
        else -> f
    }
}

/**
 * Reproductor de música del teléfono (tableros RDPlayer, RDPlayerLyrics y RDPlayerQueue): portada a
 * sangre, título y artista, la línea de la letra que suena, la onda, transporte grande, volumen y
 * Lyrics / Play on / Queue. Letra y cola se abren dentro, con la cabecera compacta.
 */
@Composable
fun RdMusicPlayer(graph: AppGraph, onClose: () -> Unit, onArtist: (String) -> Unit, onAlbum: (String) -> Unit, onAutoEq: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val now = player.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drag = rememberDragClose()
    if (now == null) { LaunchedEffect(Unit) { delay(1500); onClose() }; return }
    val repo = graph.music
    val fromServer = now.id.startsWith(SRV)
    var info by remember(now.id) { mutableStateOf<SongInfo?>(null) }
    var starred by remember(now.id) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(now.id) { if (fromServer) { info = suspendRunCatching { repo.songInfo(now.id) }.getOrNull(); starred = info?.starred } }
    val prefs by graph.settings.music.collectAsStateWithLifecycle(MusicPrefs())
    val lyrics by produceState<Result<Lyrics?>?>(null, now.id, prefs.lyricsOnline) {
        value = null
        value = suspendRunCatching { repo.lyrics(now.id, now.title, now.artist, now.album, player.durationMs, prefs.lyricsOnline) }
    }
    val tr = dev.jotnar.skald.ui.player.rememberTranslation(graph.translations, graph.settings, now.artist, now.album, now.title)
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var console by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    var sleep by remember { mutableStateOf(false) }
    if (console) RdSoundConsole(graph, onDismiss = { console = false }, onAutoEq = { console = false; onAutoEq() })
    if (output) RdOutputSheet(graph) { output = false }
    if (sleep) SleepTimerSheet(chapterEnd = null, spoken = false, onDismiss = { sleep = false })
    if (sheet) player.currentTrack()?.let { t ->
        RdSongSheet(t, onDismiss = { sheet = false }, onArtist = { onArtist(it) }, onAlbum = { onAlbum(it) }, onSleep = { sleep = true })
    } ?: run { sheet = false }

    val heart: (@Composable () -> Unit)? = if (fromServer) ({
        val on = starred == true
        RdIconButton(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (on) "Remove from favourites" else "Add to favourites", {
            val next = !on
            starred = next
            scope.launch { suspendRunCatching { repo.setStarred(now.id, next) }.onFailure { starred = !next; Toast.makeText(context, "Couldn't update favourites", Toast.LENGTH_SHORT).show() } }
        }, size = 44.dp, bg = c.s2, fg = c.primary, iconSize = 22.dp, enabled = starred != null)
    }) else null

    val position by player.rememberPosition(200)
    var seekDrag by remember { mutableStateOf<Float?>(null) }
    val duration = player.durationMs
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize().offset { IntOffset(0, drag.offset.value.roundToInt()) }) {
        Column(Modifier.fillMaxSize()) {
            val ms = MaterialTheme.motionScheme
            AnimatedContent(mode, transitionSpec = { fadeIn(ms.defaultEffectsSpec()) togetherWith fadeOut(ms.fastEffectsSpec()) }, label = "mode", modifier = Modifier.weight(1f)) { md ->
                when (md) {
                    1 -> Box(Modifier.fillMaxSize()) {
                        RdBackdrop(now.cover, 0.5f)
                        Column(Modifier.fillMaxSize()) {
                            CompactHeader(now.cover, now.title, now.artist, { mode = 0 }, { console = true }, heart, Modifier.dragToClose(drag, onClose), extra = if (tr.available) ({
                                // "Show translation": se enciende con el color primario y se recuerda entre canciones.
                                RdIconButton(Icons.Rounded.Translate, if (tr.show) "Hide translation" else "Show translation", tr.toggle, size = 44.dp,
                                    bg = if (tr.show) c.primary else c.s2, fg = if (tr.show) c.onPrimary else c.onSurface, iconSize = 22.dp)
                            }) else null)
                            Box(Modifier.weight(1f).padding(top = 8.dp)) {
                                val l = lyrics?.getOrNull()
                                when {
                                    lyrics == null -> dev.jotnar.skald.ui.music.CenteredLoading()
                                    l == null -> Text(if (lyrics?.isFailure == true) "Couldn't load the lyrics." else "No lyrics for this song.", style = rd(16), color = c.onv, modifier = Modifier.align(Alignment.Center))
                                    else -> LyricLines(l, 1f, start = 24.dp, translation = tr.shown)
                                }
                            }
                            lyrics?.getOrNull()?.let { l ->
                                Text(listOfNotNull(if (l.synced) "Synced" else "Not synced", l.source, tr.shown?.let { "${it.language} translation by Music Tags" }).joinToString(" · "), style = rd(13), color = c.onv, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
                            }
                        }
                    }
                    2 -> Box(Modifier.fillMaxSize()) {
                        RdBackdrop(now.cover, 0.45f)
                        Column(Modifier.fillMaxSize()) {
                            CompactHeader(now.cover, now.title, now.artist, { mode = 0 }, { console = true }, heart, Modifier.dragToClose(drag, onClose))
                            QueuePanel(now.mixSeed ?: now.album, Modifier.weight(1f))
                        }
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        PlayerHero(now.cover, "Playing from " + (now.mixSeed ?: now.album), onClose, { sheet = true }, drag, Modifier.weight(1f))
                        Row(Modifier.padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(now.title, style = rd(26, 750, 32.sp), maxLines = 1, modifier = Modifier.basicMarquee())
                                Text(now.artist, style = rd(17, 600), color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = now.artistId != null) { now.artistId?.let(onArtist) })
                            }
                            RdIconButton(Icons.Rounded.Tune, "Sound console", { console = true }, size = 44.dp, bg = c.s2, fg = c.onSurface, iconSize = 22.dp)
                            heart?.invoke()
                        }
                        val line = lyrics?.getOrNull()?.let { l -> liveLine(l, position) }
                        Row(
                            Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp).fillMaxWidth().height(24.dp).clickable(enabled = line != null) { mode = 1 }.alpha(if (line != null) 1f else 0f),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, Modifier.size(18.dp), tint = c.onv)
                            AnimatedContent(line.orEmpty(), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "line", modifier = Modifier.weight(1f)) { t ->
                                Text(t, style = rd(15, 600), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.onv)
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            PlayerBottom(
                progress = if (duration > 0) position.toFloat() / duration else 0f,
                left = formatDuration(seekDrag?.let { (it * duration).toLong() } ?: position),
                right = "-" + formatDuration((duration - (seekDrag?.let { (it * duration).toLong() } ?: position)).coerceAtLeast(0)),
                onSeek = { if (duration > 0) player.seekTo((it * duration).toLong()) }, onDrag = { seekDrag = it },
                chipIcon = Icons.Rounded.GraphicEq, chip = qualityText(info, player.currentTrack()?.format), onChip = { output = true },
                sideL = Triple(Icons.Rounded.SkipPrevious, "Previous", player::previous), sideR = Triple(Icons.Rounded.SkipNext, "Next", player::next), sideREnabled = player.hasNext,
            ) {
                BottomAction(Icons.Outlined.Lyrics, "Lyrics", mode == 1) { mode = if (mode == 1) 0 else 1 }
                BottomAction(Icons.Outlined.Headphones, "Play on", false) { output = true }
                BottomAction(Icons.AutoMirrored.Outlined.QueueMusic, "Queue", mode == 2) { mode = if (mode == 2) 0 else 2 }
            }
        }
    }
}

/** La línea de la letra que suena (o la primera, si no va sincronizada). */
private fun liveLine(l: Lyrics, position: Long): String? =
    if (l.synced) l.lines.lastOrNull { (it.startMs ?: Long.MAX_VALUE) <= position + 250 }?.text?.takeIf { it.isNotBlank() } ?: l.lines.firstOrNull { it.text.isNotBlank() }?.text
    else l.lines.firstOrNull { it.text.isNotBlank() }?.text

/** Cola dentro del reproductor: lo que suena, lo siguiente (arrastrar para mover, × para quitar) y Shuffle · Repeat · Mix. */
@Composable
private fun QueuePanel(from: String, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val startMix = rememberStartMix()
    val q = player.queue
    val cur = q.indexOfFirst { it.current }
    val next = if (cur >= 0) q.drop(cur + 1) else q
    val rowPx = with(LocalDensity.current) { 64.dp.toPx() }
    Column(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = 24.dp)) {
                    Text("Queue", style = rd(24, 750), modifier = Modifier.padding(top = 12.dp))
                    Text("Now playing", style = rd(14, 600), color = c.onv, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                }
            }
            q.getOrNull(cur)?.let { n ->
                item(key = "now") {
                    RdRow(n.cover, n.title, n.artist, {}, accent = true, coverSize = 52.dp) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(20.dp)) { EqualizerBars(c.primary, player.isPlaying) } }
                    }
                }
            }
            if (next.isNotEmpty()) item(key = "nexthead") {
                Text("Next from: $from", style = rd(14, 600), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp))
            }
            items(next, key = { "${it.index}:${it.id}" }) { item ->
                var dy by remember(item.index) { mutableFloatStateOf(0f) }
                Row(
                    Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(64.dp).graphicsLayer { translationY = dy }
                        .clip(RoundedCornerShape(16.dp)).background(if (dy != 0f) c.s2 else Color.Transparent).clickable { player.jumpTo(item.index) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.DragIndicator, "Hold and drag to move", Modifier.size(40.dp).padding(9.dp).pointerInput(item.index, player.shuffle) {
                        if (player.shuffle) return@pointerInput
                        detectDragGesturesAfterLongPress(
                            onDragEnd = {
                                val steps = (dy / rowPx).roundToInt()
                                val to = (item.index + steps).coerceIn(cur + 1, (q.lastOrNull()?.index ?: item.index))
                                dy = 0f
                                if (to != item.index) player.move(item.index, to)
                            },
                            onDragCancel = { dy = 0f },
                        ) { ch, d -> ch.consume(); dy += d.y }
                    }, tint = c.outline)
                    Cover(item.cover, Modifier.size(48.dp), RoundedCornerShape(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, style = rd(16, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.artist, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    RdIconButton(Icons.Rounded.Close, "Remove ${item.title}", { player.removeAt(item.index) }, size = 40.dp, fg = c.onv)
                }
            }
        }
        Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(c.s2)) {
            @Composable
            fun Seg(icon: ImageVector, label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
                Row(
                    Modifier.weight(1f).fillMaxSize().background(if (on) c.secondaryContainer else Color.Transparent).clickable(enabled = enabled, onClick = onClick),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    val fg = if (on) c.onSecondaryContainer else if (enabled) c.onSurface else c.onSurface.copy(alpha = 0.38f)
                    Icon(icon, null, Modifier.size(20.dp), tint = fg)
                    Text(label, style = rd(14, 650), color = fg)
                }
            }
            Seg(Icons.Rounded.Shuffle, "Shuffle", player.shuffle) { player.toggleShuffle() }
            Seg(if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                if (player.repeatMode == Player.REPEAT_MODE_ONE) "One" else "Repeat", player.repeatMode != Player.REPEAT_MODE_OFF) { player.cycleRepeat() }
            val n = player.current
            Seg(Icons.Rounded.AllInclusive, "Mix", n?.mixSeed != null, enabled = canMix(n?.id)) {
                n?.let { startMix(MixSeed(it.id, it.title, it.artist, first = player.currentTrack())) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Reproductor de libros y podcasts
// ---------------------------------------------------------------------------------------------

private fun hm(sec: Double): String {
    val m = (sec / 60).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

/**
 * Reproductor de audio hablado del teléfono (tablero RDBookPlayer): portada a sangre, lo que queda
 * arriba, título y autor, el capítulo (abre la lista), la onda del capítulo con la velocidad,
 * −10 / pausa / +30 y Chapters / Sleep / Bookmarks.
 */
@Composable
fun RdBookPlayer(graph: AppGraph, chapters: List<Chapter>, onClose: () -> Unit, onOpenItem: (() -> Unit)?, onAutoEq: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val player = LocalPlayer.current
    val now = player.current ?: run { LaunchedEffect(Unit) { delay(1500); onClose() }; return }
    val scope = rememberCoroutineScope()
    val drag = rememberDragClose()
    val itemId = now.absItemId
    val sound by remember(itemId) { graph.settings.sound(itemId) }.collectAsStateWithLifecycle(Sound(player.speed))
    val generalSpeed by graph.settings.speechSpeed.collectAsStateWithLifecycle(1f)
    val listening by graph.settings.listening.collectAsStateWithLifecycle(Listening())
    val marks by graph.positions.marks.collectAsStateWithLifecycle()
    val historyKey = itemId?.let { id -> now.absEpisodeId?.let { "$id/$it" } ?: id }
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
    val pos by player.rememberGlobalSec(250)
    val total = now.totalSec.takeIf { it > 0 } ?: (player.durationMs / 1000.0)
    val chapterIndex = chapters.indexOfLast { it.startSec <= pos + 0.5 }
    val chapter = chapters.getOrNull(chapterIndex)
    val segStart = chapter?.startSec ?: 0.0
    val segEnd = chapter?.endSec ?: total
    var seekDrag by remember { mutableStateOf<Float?>(null) }
    var showSpeed by remember { mutableStateOf(false) }
    var showSleep by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showMarks by remember { mutableStateOf(false) }
    var console by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sleepLabel = rememberSleepLabel()

    Box(Modifier.fillMaxSize()) {
        Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize().offset { IntOffset(0, drag.offset.value.roundToInt()) }) {
            Column(Modifier.fillMaxSize()) {
                val left = if (total > 0) "${hm((total - pos).coerceAtLeast(0.0))} left in the ${if (now.isPodcast) "episode" else "book"}" else ""
                Box(Modifier.weight(1f)) {
                    PlayerHero(now.cover, left, onClose, { menu = true }, drag, Modifier.fillMaxSize())
                    Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 56.dp, end = 12.dp)) {
                        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                            if (onOpenItem != null) androidx.compose.material3.DropdownMenuItem({ Text(if (now.isPodcast) "Go to podcast" else "Go to book") }, { menu = false; onOpenItem() })
                            androidx.compose.material3.DropdownMenuItem({ Text("Speed & sound") }, { menu = false; showSpeed = true })
                        }
                    }
                }
                Row(Modifier.padding(start = 24.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(now.title, style = rd(26, 750, 32.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(now.artist, style = rd(17, 600), color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    RdIconButton(Icons.Rounded.Tune, "Sound console", { console = true }, size = 44.dp, bg = c.s2, fg = c.onSurface, iconSize = 22.dp)
                }
                Row(
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp).fillMaxWidth().height(24.dp).clickable(enabled = chapters.isNotEmpty()) { showChapters = true }.alpha(if (chapter != null) 1f else 0f),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Bookmark, null, Modifier.size(18.dp), tint = c.onv)
                    Text("Chapter ${chapterIndex + 1} · ${chapter?.title.orEmpty()}", style = rd(15, 600), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = c.onv)
                }
                Spacer(Modifier.height(12.dp))
                val at = seekDrag?.let { segStart + it * (segEnd - segStart) } ?: pos
                PlayerBottom(
                    progress = if (segEnd > segStart) ((pos - segStart) / (segEnd - segStart)).toFloat() else 0f,
                    left = formatDuration(((at - segStart) * 1000).toLong().coerceAtLeast(0)),
                    right = "-" + formatDuration(((segEnd - at) * 1000).toLong().coerceAtLeast(0)),
                    onSeek = { player.seekGlobal(segStart + it * (segEnd - segStart)) }, onDrag = { seekDrag = it },
                    chipIcon = Icons.Rounded.Speed, chip = speedText(player.speed).replace(".0×", "×"), onChip = { showSpeed = true },
                    sideL = Triple(Icons.Rounded.Replay10, "Back ${listening.skipBack} seconds", { player.skip(-listening.skipBack) }),
                    sideR = Triple(Icons.Rounded.Forward30, "Forward ${listening.skipForward} seconds", { player.skip(listening.skipForward) }), sideREnabled = true,
                ) {
                    BottomAction(Icons.AutoMirrored.Rounded.FormatListBulleted, "Chapters", false) { showChapters = true }
                    BottomAction(Icons.Outlined.Bedtime, sleepLabel ?: "Sleep", sleepLabel != null) { showSleep = true }
                    BottomAction(Icons.Outlined.BookmarkBorder, if (canBookmark) "Bookmarks" else "History", false) { showMarks = true; scope.launch { reloadBookmarks() } }
                }
            }
        }
        ShakeNotice(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp))
    }

    if (console) RdSoundConsole(graph, onDismiss = { console = false }, onAutoEq = { console = false; onAutoEq() }, onSpeed = { console = false; showSpeed = true })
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
        onAdd = { note -> graph.books.addBookmark(itemId, pos.toInt(), note.ifEmpty { chapter?.title ?: "Bookmark" }); reloadBookmarks() },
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

// ---------------------------------------------------------------------------------------------
// Hojas: consola de sonido y "Play on"
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RdSheet(title: String, subtitle: String, onDismiss: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.s1, contentColor = c.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), scrimColor = Color(0x99000000),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 14.dp).size(32.dp, 4.dp).clip(CircleShape).background(c.outline)) },
    ) {
        Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = rd(26, 750, 32.sp))
                    Text(subtitle, style = rd(14), color = c.onv, modifier = Modifier.padding(top = 2.dp))
                }
                actions()
            }
            content()
        }
    }
}

private fun widthLabel(w: Int) = when { w == 0 -> "Mono"; w < 90 -> "Narrow"; w <= 110 -> "Normal"; else -> "Wide" }
private fun balanceLabel(b: Int) = when { b == 0 -> "Centre"; b < 0 -> "Left ${-b}"; else -> "Right $b" }

/**
 * Consola de sonido (tablero RDSoundConsole): ecualizador de diez bandas con sus ajustes, realce de
 * graves, anchura estéreo y balance, y accesos a AutoEQ, al nivelado de volumen y a la velocidad.
 * Se guarda para la salida que suena si tiene perfil propio; si no, para todo.
 */
@Composable
fun RdSoundConsole(graph: AppGraph, onDismiss: () -> Unit, onAutoEq: () -> Unit, onSpeed: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    val store = graph.eq
    val st by store.state.collectAsStateWithLifecycle()
    val prefs by graph.settings.music.collectAsStateWithLifecycle(MusicPrefs())
    val scope = rememberCoroutineScope()
    val player = LocalPlayer.current
    val device = st.currentDevice
    val sub = device?.let { d -> d.name + " · " + if (d.eq != null) "own profile" else "general settings" } ?: "General settings"
    RdSheet("Sound", sub, onDismiss, actions = {
        RdIconButton(Icons.Rounded.RestartAlt, "Reset", { store.resetConsole() }, size = 44.dp, bg = c.s3)
        RdIconButton(Icons.Rounded.Close, "Close", onDismiss, size = 44.dp, bg = c.s3)
    }) {
        // Ecualizador
        Surface(color = c.s2, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(top = 14.dp).fillMaxWidth()) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Equalizer", style = rd(16, 700), modifier = Modifier.weight(1f))
                    Switch(st.enabled, { store.setEnabled(it) })
                }
                val preset = st.selectedPreset
                var live by remember(preset.id, preset.filters) { mutableStateOf(preset.bandGains()) }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp).height(150.dp).alpha(if (st.enabled) 1f else 0.5f), horizontalArrangement = Arrangement.SpaceBetween) {
                    Presets.BANDS.forEachIndexed { i, f ->
                        EqBand(
                            gain = live.getOrElse(i) { 0.0 }, label = if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}",
                            onChange = { g -> live = live.toMutableList().also { it[i] = g } },
                            onDone = { store.save(Presets.graphic(live)) },
                        )
                    }
                }
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    st.presets.sortedBy { if (it.id == Presets.CUSTOM) 0 else 1 }.forEach { p ->
                        val on = st.enabled && st.selected == p.id
                        Box(
                            Modifier.height(32.dp).clip(CircleShape).background(if (on) c.secondaryContainer else c.s3).clickable { store.select(p.id) }.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(p.name.replace("Bass boost", "Bass"), style = rd(13, 600), color = if (on) c.onSecondaryContainer else c.onSurface) }
                    }
                }
            }
        }
        // Graves, anchura y balance
        Surface(color = c.s2, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) {
            Column {
                var bass by remember(st.bass) { mutableIntStateOf(st.bass) }
                var width by remember(st.width) { mutableIntStateOf(st.width) }
                var balance by remember(st.balance) { mutableIntStateOf(st.balance) }
                ConsoleSlider(Icons.Rounded.Speaker, "Bass boost", "$bass%", bass / 100f, { bass = (it * 100).roundToInt() }) { store.setShape(bass = bass) }
                ConsoleSlider(Icons.Rounded.SurroundSound, "Stereo width", widthLabel(width), width / 200f, { width = (it * 200).roundToInt().let { v -> if (abs(v - 100) < 6) 100 else v } }) { store.setShape(width = width) }
                ConsoleSlider(Icons.Rounded.Balance, "Balance", balanceLabel(balance), (balance + 100) / 200f, { balance = (it * 200 - 100).roundToInt().let { v -> if (abs(v) < 6) 0 else v } }) { store.setShape(balance = balance) }
            }
        }
        // Accesos
        var levelOpen by remember { mutableStateOf(false) }
        var speedOpen by remember { mutableStateOf(false) }
        Surface(color = c.s2, shape = RoundedCornerShape(24.dp), modifier = Modifier.padding(top = 10.dp).fillMaxWidth()) {
            Column {
                val auto = st.effective()?.source?.takeIf { it.startsWith("AutoEQ", ignoreCase = true) }?.let { st.effective()?.name } ?: "Off"
                ConsoleLink(Icons.Rounded.Headphones, "AutoEQ for your headphones", auto, onAutoEq)
                ConsoleLink(Icons.Rounded.Equalizer, "Volume levelling", prefs.levelling.name, { levelOpen = !levelOpen })
                if (levelOpen) Row(Modifier.padding(start = 52.dp, end = 16.dp, bottom = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Levelling.entries.forEach { l -> RdChip(l.name, prefs.levelling == l, { scope.launch { graph.settings.setMusic { it.copy(levelling = l) } } }, height = 32.dp) }
                }
                ConsoleLink(Icons.Rounded.Speed, "Speed & pitch", speedText(player.speed).replace(".0×", "×"), { if (onSpeed != null) onSpeed() else speedOpen = !speedOpen })
                if (speedOpen) Row(Modifier.padding(start = 52.dp, end = 16.dp, bottom = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.8f, 0.9f, 1f, 1.1f, 1.25f, 1.5f).forEach { v -> RdChip(speedText(v).replace(".0×", "×"), abs(player.speed - v) < 0.01f, { player.changeSpeed(v) }, height = 32.dp) }
                }
            }
        }
    }
}

/** Una banda: carril de 6 dp, relleno desde el centro y un tirador; arrastrar o tocar cambia ±12 dB. */
@Composable
private fun EqBand(gain: Double, label: String, onChange: (Double) -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val trackH = 132.dp
    val half = with(LocalDensity.current) { (trackH / 2 - 10.dp).toPx() }
    val center = with(LocalDensity.current) { (trackH / 2).toPx() }
    fun gainAt(y: Float) = (((center - y) / half) * 12.0).coerceIn(-12.0, 12.0).let { (it * 2).roundToInt() / 2.0 }
    Column(Modifier.width(26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.width(26.dp).height(trackH)
                .pointerInput(Unit) { detectTapGestures { onChange(gainAt(it.y)); onDone() } }
                .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = onDone) { ch, _ -> ch.consume(); onChange(gainAt(ch.position.y)) } },
            contentAlignment = Alignment.TopCenter,
        ) {
            val y = (trackH / 2) - (trackH / 2 - 10.dp) * (gain / 12.0).toFloat()
            Box(Modifier.width(6.dp).fillMaxSize().clip(RoundedCornerShape(3.dp)).background(c.dim))
            val top = minOf(y, trackH / 2); val h = abs((trackH / 2 - y).value).dp
            Box(Modifier.offset(y = top).width(6.dp).height(h).clip(RoundedCornerShape(3.dp)).background(c.primary))
            Box(Modifier.offset(y = y - 13.dp).size(26.dp).clip(CircleShape).background(c.s2), contentAlignment = Alignment.Center) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(c.primary))
            }
        }
        Text(label, style = rd(11), color = c.onv, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ConsoleSlider(icon: ImageVector, label: String, value: String, fraction: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = c.onv)
            Text(label, style = rd(15, 600), modifier = Modifier.weight(1f))
            Text(value, style = rd(13), color = c.onv)
        }
        BoxWithConstraints(
            Modifier.padding(start = 34.dp, top = 2.dp).fillMaxWidth().height(24.dp)
                .pointerInput(Unit) { detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)); onDone() } }
                .pointerInput(Unit) { detectHorizontalDragGestures(onDragEnd = onDone) { ch, _ -> ch.consume(); onChange((ch.position.x / size.width).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.dim))
            Box(Modifier.width(maxWidth * fraction.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(c.primary))
        }
    }
}

@Composable
private fun ConsoleLink(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = c.onv)
        Text(label, style = rd(15, 600), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = rd(13), color = c.onv, maxLines = 1)
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.outline)
    }
}

/** Abre el selector de salida de Android (auriculares, altavoces, tele…). */
private fun openOutputSwitcher(context: android.content.Context) {
    if (android.os.Build.VERSION.SDK_INT >= 34 && suspendRunCatching { android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher() }.getOrDefault(false)) return
    suspendRunCatching {
        context.startActivity(android.content.Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
            .setPackage("com.android.systemui").putExtra("package_name", context.packageName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { suspendRunCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/**
 * "Play on" (tablero RDOutput): las salidas que Skald conoce (la actual marcada), otras salidas por el
 * selector de Android, el volumen y la calidad del streaming para la red en la que estás.
 */
@Composable
fun RdOutputSheet(graph: AppGraph, onDismiss: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by graph.eq.state.collectAsStateWithLifecycle()
    val data by graph.settings.data.collectAsStateWithLifecycle(dev.jotnar.skald.data.settings.DataPrefs())
    val metered = remember { context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered == true }
    RdSheet("Play on", "Where Skald plays and at what quality", onDismiss, actions = { RdIconButton(Icons.Rounded.Close, "Close", onDismiss, size = 44.dp, bg = c.s3) }) {
        @Composable
        fun Device(icon: ImageVector, name: String, sub: String, on: Boolean, onClick: () -> Unit) {
            Row(
                Modifier.padding(top = 8.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(if (on) c.secondaryContainer else c.s2).clickable(onClick = onClick).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val fg = if (on) c.onSecondaryContainer else c.onSurface
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = fg) }
                Column(Modifier.weight(1f)) {
                    Text(name, style = rd(16, 650), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, style = rd(13), color = fg.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (on) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(24.dp), tint = fg)
            }
        }
        Column(Modifier.padding(top = 8.dp)) {
            val devices = st.devices.sortedWith(compareByDescending<dev.jotnar.skald.data.eq.DeviceProfile> { it.key == st.current }.thenByDescending { it.lastSeen }).take(4)
            if (devices.isEmpty()) Device(Icons.Rounded.Smartphone, "This phone", "Speaker", true) { openOutputSwitcher(context) }
            devices.forEach { d ->
                val on = d.key == st.current
                Device(
                    if (d.kind == "Built-in") Icons.Rounded.Smartphone else dev.jotnar.skald.ui.sound.kindIcon(d.kind),
                    if (d.kind == "Built-in") "This phone" else d.name,
                    if (on) "Playing here" + (if (d.kind != "Built-in") " · ${d.kind}" else "") else d.kind, on,
                ) { openOutputSwitcher(context) }
            }
            Text("Other outputs", style = rd(14, 650), color = c.onv, modifier = Modifier.padding(start = 4.dp, top = 18.dp))
            Device(Icons.Rounded.Cast, "Choose a speaker or TV", "Opens Android's output switcher", false) { openOutputSwitcher(context) }
            RdVolume(Modifier.padding(top = 18.dp).fillMaxWidth(), fill = c.primary, height = 10.dp)
            Text("Streaming quality · on ${if (metered) "mobile data" else "Wi-Fi"}", style = rd(14, 650), color = c.onv, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
            val kbps = if (metered) data.mobileKbps else data.wifiKbps
            RdGroup(radius = 20.dp) {
                listOf(Triple(0, "Original", "As stored on the server"), Triple(320, "High", "MP3 320 kbps"), Triple(128, "Data saver", "MP3 128 kbps")).forEach { (v, t, s) ->
                    Item {
                        val on = kbps == v || (v == 320 && kbps !in listOf(0, 128) && kbps >= 192) || (v == 128 && kbps in 1..191)
                        Row(
                            Modifier.fillMaxWidth().height(56.dp).clickable {
                                scope.launch { graph.settings.setData { if (metered) it.copy(mobileKbps = v) else it.copy(wifiKbps = v) } }
                            }.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(t, style = rd(16, 600))
                                Text(s, style = rd(13), color = c.onv)
                            }
                            Icon(if (on) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(22.dp), tint = if (on) c.primary else c.outline)
                        }
                    }
                }
            }
        }
    }
}
