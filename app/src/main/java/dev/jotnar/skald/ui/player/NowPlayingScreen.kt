package dev.jotnar.skald.ui.player

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.StarBorder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Radio
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import dev.jotnar.skald.data.music.LOCAL
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.music.SongInfo
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.CoverTheme
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch

/**
 * Reproductor de música de la tele (propuesta aprobada el 24-12-2026): portada grande a la izquierda con
 * título y artista, la letra al lado, la barra a todo lo ancho y abajo los controles, con el foco en
 * play/pausa al abrir. El teléfono y la tablet usan [dev.jotnar.skald.ui.rd.RdMusicPlayer].
 */
@Composable
fun NowPlayingScreen(
    repo: MusicRepository,
    settings: dev.jotnar.skald.data.settings.SettingsStore,
    onClose: () -> Unit,
    onQueue: () -> Unit,
    onArtist: (String) -> Unit,
    onAlbum: (String) -> Unit,
    translations: dev.jotnar.skald.data.music.TranslationSource? = null,
) {
    val player = LocalPlayer.current
    val now = player.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    CoverTheme(now?.cover) {
        val c = MaterialTheme.colorScheme
        Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
            if (now == null) { LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); onClose() } /* el reproductor tarda en reconectarse */; return@Surface }
            val fromServer = !now.id.startsWith(LOCAL)
            var info by remember(now.id) { mutableStateOf<SongInfo?>(null) }
            var starred by remember(now.id) { mutableStateOf<Boolean?>(null) }
            var rating by remember(now.id) { mutableStateOf<Int?>(null) }
            var rate by remember { mutableStateOf(false) }
            LaunchedEffect(now.id) { info = repo.songInfo(now.id); starred = info?.starred; rating = info?.rating }
            val stars = rating
            if (rate && stars != null) dev.jotnar.skald.ui.smart.RateDialog(now.title, stars, { rate = false }) { v ->
                rate = false; rating = v
                scope.launch {
                    suspendRunCatching { repo.setRating(now.id, v) }.onFailure {
                        rating = stars
                        Toast.makeText(context, str(R.string.couldnt_save_the_rating), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            var sleep by remember { mutableStateOf(false) }
            var details by remember { mutableStateOf(false) }
            var showLyrics by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
            val sleepLabel = rememberSleepLabel()
            val musicPrefs by settings.music.collectAsStateWithLifecycle(initialValue = dev.jotnar.skald.data.settings.MusicPrefs())
            val translation = rememberTranslation(translations, settings, now.artist, now.album, now.title)
            val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(Unit) { suspendRunCatching { playFocus.requestFocus() } }

            // Fondo: la portada muy desenfocada y oscurecida (antes de Android 12 no hay desenfoque).
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                Cover(now.cover, Modifier.fillMaxSize().blur(72.dp).graphicsLayer { scaleX = 1.4f; scaleY = 1.4f })
                Box(Modifier.fillMaxSize().background(c.surface.copy(alpha = 0.7f)))
            }
            Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, top = 32.dp, bottom = 28.dp)) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally)) {
                    Column(Modifier.width(300.dp).fillMaxHeight()) {
                        Cover(now.cover, Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true).shadow(24.dp, RoundedCornerShape(24.dp)), RoundedCornerShape(24.dp))
                        Text(
                            now.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight(700)),
                            maxLines = 1, modifier = Modifier.padding(top = 12.dp).basicMarquee(),
                        )
                        Text(listOf(now.artist, now.album).filter { it.isNotBlank() }.joinToString(" · "), fontFamily = GoogleSans, fontSize = 15.sp, color = c.primary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (showLyrics) LyricsPanel(repo, musicPrefs.lyricsOnline, Modifier.weight(1f).fillMaxHeight(), translations, settings, interactive = false)
                }
                player.error?.let { Text(str(R.string.playback_error, it), color = c.error, fontSize = 12.sp) }
                MusicSeek(Modifier.padding(top = 10.dp))
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(72.dp)) {
                    Row(Modifier.align(Alignment.CenterStart), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (fromServer && starred != null) TvRound(
                            if (starred == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (starred == true) str(R.string.remove_from_favourites) else str(R.string.add_to_favourites),
                            {
                                val on = starred != true
                                starred = on
                                scope.launch {
                                    suspendRunCatching { repo.setStarred(now.id, on) }.onFailure {
                                        starred = !on
                                        Toast.makeText(context, str(R.string.couldnt_update_favourites), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            44.dp, tint = if (starred == true) FavoriteRed else c.onSurface,
                        )
                        TvRound(Icons.Outlined.Bedtime, sleepLabel?.let { str(R.string.sleep_timer, it) } ?: str(R.string.sleep_timer_2), { sleep = true }, 44.dp,
                            tint = if (sleepLabel != null) c.primary else c.onSurface)
                        TvRound(Icons.Outlined.Info, str(R.string.details), { details = true }, 44.dp)
                    }
                    Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvRound(Icons.Rounded.Shuffle, str(R.string.shuffle), player::toggleShuffle, 44.dp, tint = if (player.shuffle) c.primary else c.onSurfaceVariant)
                        TvRound(Icons.Rounded.SkipPrevious, str(R.string.previous), player::previous, 52.dp)
                        TvRound(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.isPlaying) str(R.string.pause) else str(R.string.play), player::toggle, 68.dp,
                            main = true, modifier = Modifier.focusRequester(playFocus))
                        TvRound(Icons.Rounded.SkipNext, str(R.string.next), player::next, 52.dp, enabled = player.hasNext)
                        TvRound(if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, str(R.string.repeat), player::cycleRepeat, 44.dp,
                            tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) c.primary else c.onSurfaceVariant)
                    }
                    Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (showLyrics && translation.available) TvRound(Icons.Rounded.Translate, if (translation.show) str(R.string.hide_translation) else str(R.string.show_translation), translation.toggle, 44.dp,
                            tint = if (translation.show) c.primary else c.onSurface)
                        TvRound(Icons.Outlined.Lyrics, if (showLyrics) str(R.string.hide_lyrics) else str(R.string.show_lyrics), { showLyrics = !showLyrics }, 44.dp,
                            tint = if (showLyrics) c.primary else c.onSurface)
                        TvRound(Icons.AutoMirrored.Rounded.QueueMusic, str(R.string.up_next), onQueue, 44.dp)
                    }
                }
            }
            if (sleep) SleepTimerSheet(chapterEnd = null, spoken = false, onDismiss = { sleep = false })
            val startMix = dev.jotnar.skald.ui.music.rememberStartMix()
            if (details) DetailsSheet(
                now = now, info = info, fromServer = fromServer, durationMs = player.durationMs,
                levelling = musicPrefs.levelling != dev.jotnar.skald.data.settings.Levelling.Off,
                onAlbum = now.albumId?.let { id -> { details = false; onAlbum(id) } },
                onArtist = { id -> details = false; onArtist(id) },
                onMix = if (fromServer) ({
                    details = false
                    startMix(dev.jotnar.skald.ui.music.MixSeed(now.id, now.title, now.artist, first = player.currentTrack()))
                }) else null,
                rating = stars?.takeIf { fromServer }, onRate = { details = false; rate = true },
                onDismiss = { details = false },
            )
        }
    }
}

@Composable
private fun MusicSeek(modifier: Modifier) {
    val player = LocalPlayer.current
    val position by player.rememberPosition(200)
    var drag by remember { mutableStateOf<Float?>(null) }
    val duration = player.durationMs
    Column(modifier) {
        WaveSeek(
            progress = if (duration > 0) position.toFloat() / duration else 0f,
            playing = player.isPlaying,
            onSeek = { if (duration > 0) player.seekTo((it * duration).toLong()) },
            onDrag = { drag = it },
        )
        SeekTimes(formatDuration(drag?.let { (it * duration).toLong() } ?: position), formatDuration(duration))
    }
}

/**
 * "Details" (lienzo "Details · artists, composer, quality, volume", aprobado): cada artista por
 * separado, compositor, género, calidad, nivelado de volumen y accesos al mix, al álbum y a una lista.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DetailsSheet(
    now: NowPlaying, info: SongInfo?, fromServer: Boolean, durationMs: Long, levelling: Boolean,
    onAlbum: (() -> Unit)?, onArtist: (String) -> Unit, onMix: (() -> Unit)?, rating: Int?, onRate: () -> Unit, onDismiss: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    var addTo by remember { mutableStateOf(false) }
    if (addTo) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(listOf(now.id)) { addTo = false }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(now.cover, Modifier.size(64.dp), RoundedCornerShape(16.dp))
            Column(Modifier.padding(start = 16.dp)) {
                Text(now.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(now.artist, color = c.onSurfaceVariant, maxLines = 1)
            }
        }
        // Un botón por artista (con uno solo, el de la canción).
        val artists = info?.artists?.takeIf { it.isNotEmpty() }
            ?: now.artistId?.let { listOf(dev.jotnar.skald.data.music.ArtistRef(it, now.artist)) }.orEmpty()
        if (artists.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(
            Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            artists.forEach { a ->
                Surface(onClick = { onArtist(a.id) }, shape = RoundedCornerShape(18.dp), color = c.surfaceContainerHighest) {
                    Row(Modifier.height(36.dp).padding(start = 4.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Person, null, Modifier.size(18.dp), tint = c.onPrimaryContainer)
                        }
                        Text(a.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        Column(Modifier.padding(top = 12.dp)) {
            val g = info?.gain
            val gainText = g?.let { gn ->
                listOfNotNull(gn.track?.let { "${dbText(it)} (track)" }, gn.album?.let { "${dbText(it)} (album)" }).joinToString(" · ") +
                    if (levelling) str(R.string.levelled) else ""
            }
            val quality = listOfNotNull(
                info?.format?.uppercase(), info?.bitDepth?.let { "$it-bit" }, info?.sampleRate?.let { khz(it) },
                info?.bitRate?.takeIf { info.bitDepth == null }?.let { "$it kbps" },
            ).takeIf { it.isNotEmpty() }?.joinToString(" · ")
            val rows = listOfNotNull(
                (str(R.string.album) to now.album).takeIf { now.album.isNotBlank() },
                info?.composer?.let { str(R.string.composer) to it },
                listOfNotNull(info?.genre, info?.year?.toString()).takeIf { it.isNotEmpty() }?.let { str(R.string.genre_2) to it.joinToString(" · ") },
                str(R.string.length) to formatDuration(durationMs),
                quality?.let { str(R.string.quality) to it },
                gainText?.let { str(R.string.volume) to it },
                str(R.string.source) to if (fromServer) str(R.string.music_server) else str(R.string.this_phone),
            )
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 7.dp)) {
                    Text(k, color = c.onSurfaceVariant, modifier = Modifier.width(112.dp))
                    Text(v, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (k == str(R.string.volume) && levelling) c.primary else c.onSurface)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), color = c.outlineVariant.copy(alpha = 0.4f))
        if (rating != null) DetailAction(Icons.Rounded.StarBorder, str(R.string.rate_2) + dev.jotnar.skald.ui.smart.starsLabel(rating), onRate)
        onMix?.let { DetailAction(Icons.Rounded.Radio, str(R.string.start_mix_from_this_song), it) }
        onAlbum?.let { DetailAction(Icons.Outlined.Album, str(R.string.go_to_album), it) }
        if (fromServer) DetailAction(Icons.AutoMirrored.Rounded.PlaylistAdd, str(R.string.add_to_playlist_2)) { addTo = true }
        Spacer(Modifier.height(24.dp))
    }
}

/** "−3.7 dB" con signo menos tipográfico. */
internal fun dbText(v: Float): String = (if (v > 0) "+" else if (v < 0) "−" else "") + "%.1f dB".format(java.util.Locale.US, kotlin.math.abs(v))

/** 96000 → "96 kHz", 44100 → "44.1 kHz". */
internal fun khz(hz: Int): String = if (hz % 1000 == 0) "${hz / 1000} kHz" else "%.1f kHz".format(java.util.Locale.US, hz / 1000f)

@Composable
private fun DetailAction(icon: ImageVector, label: String, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(label) },
    leadingContent = { Icon(icon, null) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clickable(onClick = onClick).padding(horizontal = 8.dp),
)

/** Botón redondo de la tele: translúcido y blanco con el foco; el principal, del color de la portada. */
@Composable
internal fun TvRound(
    icon: ImageVector, description: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "tvRound")
    Surface(
        onClick = onClick, enabled = enabled, interactionSource = source, shape = RoundedCornerShape(if (main) size * 0.34f else size / 2),
        color = when { focused -> c.onSurface; main -> c.primary; else -> c.onSurface.copy(alpha = 0.08f) },
        contentColor = when { focused -> c.surface; main -> c.onPrimary; else -> tint },
        modifier = modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = description, modifier = Modifier.size(size * 0.5f)) }
    }
}

/** Píldora con icono y texto de la tele (Letra, Cola…): blanca con el foco. */
@Composable
internal fun TvChip(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Surface(onClick = onClick, interactionSource = source, shape = RoundedCornerShape(22.dp),
        color = if (focused) c.onSurface else c.onSurface.copy(alpha = 0.08f), contentColor = if (focused) c.surface else c.onSurface,
        modifier = modifier.height(44.dp)) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp)); Text(label, fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
