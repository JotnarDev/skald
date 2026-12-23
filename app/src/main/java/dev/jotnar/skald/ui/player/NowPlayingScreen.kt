package dev.jotnar.skald.ui.player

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
 * Reproductor de música (lienzo "Now playing · music", aprobado): colores de la portada, portada que
 * "respira" y se desliza al cambiar de canción, favorita, aleatorio y repetir, barra ondulada,
 * controles grandes y Lyrics / Queue / Details abajo. El temporizador y "ir al álbum/artista" están
 * en el menú de la cabecera.
 */
@Composable
fun NowPlayingScreen(
    repo: MusicRepository,
    settings: dev.jotnar.skald.data.settings.SettingsStore,
    onClose: () -> Unit,
    onLyrics: () -> Unit,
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
        val m = MaterialTheme.motionScheme
        val px = with(LocalDensity.current) { 16.dp.toPx() }
        val parts = List(4) { entrance(60L + it * 60L, m.defaultSpatialSpec()) }
        Surface(color = c.surface, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
            if (now == null) { LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); onClose() } /* al girar, el reproductor tarda en reconectarse */; return@Surface }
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
                        Toast.makeText(context, "Couldn't save the rating", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            var menu by remember { mutableStateOf(false) }
            var sleep by remember { mutableStateOf(false) }
            var details by remember { mutableStateOf(false) }
            var addTo by remember { mutableStateOf(false) }
            val sleepLabel = rememberSleepLabel()

            val expanded = dev.jotnar.skald.ui.components.LocalLayout.current.expanded
            var panelTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
            var queueTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
            // Tele (tablero TV · Now playing): portada a la izquierda, controles grandes con foco blanco.
            if (dev.jotnar.skald.ui.components.LocalLayout.current.tv) TvMusicPlayer(
                starred = starred.takeIf { fromServer },
                onStar = { on ->
                    starred = on
                    scope.launch {
                        suspendRunCatching { repo.setStarred(now.id, on) }.onFailure {
                            starred = !on
                            Toast.makeText(context, "Couldn't update favourites", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onLyrics = onLyrics, onQueue = onQueue, onDetails = { details = true }, onSleep = { sleep = true },
                sleepLabel = sleepLabel,
            ) else {
            // Tablet: el reproductor a la izquierda y Up next / Lyrics / Details a la derecha.
            Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val coverMax = if (expanded) (maxHeight - 360.dp).coerceIn(160.dp, 420.dp) else androidx.compose.ui.unit.Dp.Unspecified
            Column(Modifier.fillMaxSize().then(if (expanded) Modifier.padding(horizontal = 40.dp) else Modifier)) {
                // Fase 4: si hay un libro o episodio a medias, la cabecera es el cambio Music | Book.
                val spokenNow by LocalContext.current.graph.spoken.state.collectAsStateWithLifecycle()
                val switcher = rememberQueueSwitcher()
                val other = spokenNow.now
                PlayerHeader(
                    if (now.mixSeed != null) "Playing from mix" else "Playing from album", now.mixSeed ?: now.album, onClose,
                    center = other?.let { o -> { QueueSwitch(music = true, podcast = o.isPodcast, onMusic = {}, onSpoken = { switcher.toSpoken() }) } },
                ) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            now.albumId?.let { id -> DropdownMenuItem(text = { Text("Go to album") }, leadingIcon = { Icon(Icons.Outlined.Album, null) }, onClick = { menu = false; onAlbum(id) }) }
                            now.artistId?.let { id -> DropdownMenuItem(text = { Text("Go to artist") }, leadingIcon = { Icon(Icons.Outlined.Person, null) }, onClick = { menu = false; onArtist(id) }) }
                            if (fromServer && stars != null) DropdownMenuItem(
                                text = { Text("Rate · " + dev.jotnar.skald.ui.smart.starsLabel(stars)) },
                                leadingIcon = { Icon(Icons.Rounded.StarBorder, null) },
                                onClick = { menu = false; rate = true },
                            )
                            if (fromServer) DropdownMenuItem(text = { Text("Add to playlist") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = { menu = false; addTo = true })
                            DropdownMenuItem(
                                text = { Text(sleepLabel?.let { "Sleep timer · $it" } ?: "Sleep timer") },
                                leadingIcon = { Icon(Icons.Outlined.Bedtime, null) },
                                onClick = { menu = false; sleep = true },
                            )
                        }
                    }
                }

                // Portada: crece al sonar, se encoge al pausar; al cambiar de canción se desliza de lado.
                val scale by animateFloatAsState(if (player.isPlaying) 1f else 0.9f, m.slowSpatialSpec(), label = "cover")
                AnimatedContent(
                    now.id to now.cover,
                    transitionSpec = {
                        (slideInHorizontally(m.defaultSpatialSpec()) { it / 3 } + fadeIn(m.defaultEffectsSpec())) togetherWith
                            (slideOutHorizontally(m.defaultSpatialSpec()) { -it / 3 } + fadeOut(m.fastEffectsSpec()))
                    },
                    label = "art",
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                ) { (_, url) ->
                    Cover(
                        url,
                        (if (expanded) Modifier.fillMaxWidth().wrapContentWidth().size(coverMax) else Modifier.fillMaxWidth().aspectRatio(1f)).graphicsLayer { scaleX = scale; scaleY = scale }.shadow(24.dp, RoundedCornerShape(32.dp)),
                        RoundedCornerShape(32.dp),
                    )
                }

                Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 28.dp).rise(parts[0].value, px), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(now, transitionSpec = { fadeIn(m.defaultEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) }, label = "meta", modifier = Modifier.weight(1f)) { n ->
                        Column {
                            Text(
                                n.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight(600)),
                                maxLines = 1, modifier = Modifier.basicMarquee(),
                            )
                            Text(
                                n.artist, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 21.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable(enabled = n.artistId != null) { n.artistId?.let(onArtist) },
                            )
                        }
                    }
                    if (fromServer) Heart(starred) { on ->
                        starred = on
                        scope.launch {
                            suspendRunCatching { repo.setStarred(now.id, on) }.onFailure {
                                starred = !on
                                Toast.makeText(context, "Couldn't update favourites", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    IconButton(onClick = player::toggleShuffle) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = if (player.shuffle) c.primary else c.onSurfaceVariant)
                    }
                    IconButton(onClick = player::cycleRepeat) {
                        Icon(
                            if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) c.primary else c.onSurfaceVariant,
                        )
                    }
                }

                MusicSeek(Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp).rise(parts[1].value, px))

                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.fillMaxWidth().rise(parts[2].value, px),
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkipButton(Icons.Rounded.SkipPrevious, "Previous", player::previous, tint = c.onPrimaryContainer)
                    PlayButton(player.isPlaying, player::toggle)
                    SkipButton(Icons.Rounded.SkipNext, "Next", player::next, tint = c.onPrimaryContainer, enabled = player.hasNext)
                }
                player.error?.let { Text("Playback error: $it", color = c.error, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) }
                Spacer(Modifier.weight(1f))

                if (!expanded) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).rise(parts[3].value, px), horizontalArrangement = Arrangement.SpaceAround) {
                    val pill = c.surfaceContainerHighest
                    ActionPill("Lyrics", onLyrics, c.onSurfaceVariant, pill) { Icon(Icons.Outlined.Lyrics, contentDescription = null) }
                    ActionPill("Queue", onQueue, c.onSurfaceVariant, pill) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) }
                    ActionPill("Details", { details = true }, c.onSurfaceVariant, pill) { Icon(Icons.Outlined.Info, contentDescription = null) }
                }
            }
            }
            if (expanded) Surface(
                color = c.surfaceContainerLow, shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                Column {
                    Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Up next", "Lyrics", "Details").forEachIndexed { i, t ->
                            androidx.compose.material3.FilterChip(selected = panelTab == i, onClick = { panelTab = i }, label = { Text(t) },
                                shape = RoundedCornerShape(18.dp), border = null)
                        }
                    }
                    val musicPrefs by settings.music.collectAsStateWithLifecycle(initialValue = dev.jotnar.skald.data.settings.MusicPrefs())
                    when (panelTab) {
                        0 -> QueueTabs(queueTab, { queueTab = it }, settings, Modifier.fillMaxSize())
                        1 -> LyricsPanel(repo, musicPrefs.lyricsOnline, Modifier.fillMaxSize(), translations, settings)
                        else -> {
                            val startMix = dev.jotnar.skald.ui.music.rememberStartMix()
                            DetailsSheet(
                                now = now, info = info, fromServer = fromServer, durationMs = player.durationMs,
                                levelling = musicPrefs.levelling != dev.jotnar.skald.data.settings.Levelling.Off,
                                onAlbum = now.albumId?.let { id -> { onAlbum(id) } }, onArtist = onArtist,
                                onMix = if (fromServer) ({ startMix(dev.jotnar.skald.ui.music.MixSeed(now.id, now.title, now.artist, first = player.currentTrack())) }) else null,
                                onDismiss = {}, inline = true,
                            )
                        }
                    }
                }
            }
            }

            }
            if (sleep) SleepTimerSheet(chapterEnd = null, spoken = false, onDismiss = { sleep = false })
            if (addTo) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(listOf(now.id)) { addTo = false }
            val musicPrefs by settings.music.collectAsStateWithLifecycle(initialValue = dev.jotnar.skald.data.settings.MusicPrefs())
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
                onDismiss = { details = false },
            )
        }
    }
}

/** Corazón de favorita: rebota al tocarlo. null = todavía no se sabe (o el servidor no respondió). */
@Composable
private fun Heart(starred: Boolean?, onChange: (Boolean) -> Unit) {
    val bounce = remember { Animatable(1f) }
    val m = MaterialTheme.motionScheme
    LaunchedEffect(starred) { if (starred == true) { bounce.snapTo(0.6f); bounce.animateTo(1f, m.fastSpatialSpec()) } }
    IconButton(onClick = { onChange(starred != true) }, enabled = starred != null) {
        Icon(
            if (starred == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (starred == true) "Remove from favourites" else "Add to favourites",
            tint = if (starred == true) FavoriteRed else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
        )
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
    onAlbum: (() -> Unit)?, onArtist: (String) -> Unit, onMix: (() -> Unit)?, onDismiss: () -> Unit, inline: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    var addTo by remember { mutableStateOf(false) }
    if (addTo) dev.jotnar.skald.ui.playlists.AddToPlaylistSheet(listOf(now.id)) { addTo = false }
    val wrap: @Composable (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) -> Unit =
        if (inline) { body -> Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 12.dp, bottom = 16.dp)) { body() } }
        else { body -> ModalBottomSheet(onDismissRequest = onDismiss) { body() } }
    wrap {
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
                    if (levelling) " · levelled" else ""
            }
            val quality = listOfNotNull(
                info?.format?.uppercase(), info?.bitDepth?.let { "$it-bit" }, info?.sampleRate?.let { khz(it) },
                info?.bitRate?.takeIf { info.bitDepth == null }?.let { "$it kbps" },
            ).takeIf { it.isNotEmpty() }?.joinToString(" · ")
            val rows = listOfNotNull(
                ("Album" to now.album).takeIf { now.album.isNotBlank() },
                info?.composer?.let { "Composer" to it },
                listOfNotNull(info?.genre, info?.year?.toString()).takeIf { it.isNotEmpty() }?.let { "Genre" to it.joinToString(" · ") },
                "Length" to formatDuration(durationMs),
                quality?.let { "Quality" to it },
                gainText?.let { "Volume" to it },
                "Source" to if (fromServer) "Music server" else "This phone",
            )
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 7.dp)) {
                    Text(k, color = c.onSurfaceVariant, modifier = Modifier.width(112.dp))
                    Text(v, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (k == "Volume" && levelling) c.primary else c.onSurface)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), color = c.outlineVariant.copy(alpha = 0.4f))
        onMix?.let { DetailAction(Icons.Rounded.Radio, "Start mix from this song", it) }
        onAlbum?.let { DetailAction(Icons.Outlined.Album, "Go to album", it) }
        if (fromServer) DetailAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist") { addTo = true }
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

/**
 * Reproductor de música en la tele: la portada a la izquierda sobre el fondo del color de la portada;
 * a la derecha título, artista y álbum, la barra (◀ ▶ adelanta o atrasa con el mando), aleatorio,
 * anterior, play/pausa (con el foco al abrir), siguiente y repetir; debajo Letra, Cola, Detalles,
 * Me gusta y Temporizador.
 */
@Composable
private fun TvMusicPlayer(
    starred: Boolean?, onStar: (Boolean) -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit, onDetails: () -> Unit, onSleep: () -> Unit, sleepLabel: String?,
) {
    val player = LocalPlayer.current
    val now = player.current ?: return
    val c = MaterialTheme.colorScheme
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { suspendRunCatching { playFocus.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 56.dp), verticalAlignment = Alignment.Top) {
            Cover(now.cover, Modifier.size(300.dp).shadow(24.dp, RoundedCornerShape(28.dp)), RoundedCornerShape(28.dp))
            Column(Modifier.weight(1f).padding(start = 40.dp, top = 16.dp)) {
                Text(now.title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight(700)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(now.artist, fontFamily = GoogleSans, fontSize = 18.sp, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Text(now.album, fontFamily = GoogleSans, fontSize = 15.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                MusicSeek(Modifier.padding(top = 36.dp))
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvRound(Icons.Rounded.Shuffle, "Shuffle", player::toggleShuffle, 48.dp, tint = if (player.shuffle) c.primary else c.onSurfaceVariant)
                    TvRound(Icons.Rounded.SkipPrevious, "Previous", player::previous, 56.dp)
                    TvRound(if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.isPlaying) "Pause" else "Play", player::toggle, 76.dp,
                        main = true, modifier = Modifier.focusRequester(playFocus))
                    TvRound(Icons.Rounded.SkipNext, "Next", player::next, 56.dp, enabled = player.hasNext)
                    TvRound(if (player.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, "Repeat", player::cycleRepeat, 48.dp,
                        tint = if (player.repeatMode != Player.REPEAT_MODE_OFF) c.primary else c.onSurfaceVariant)
                }
                player.error?.let { Text("Playback error: $it", color = c.error, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        Row(Modifier.align(Alignment.BottomStart).padding(start = 60.dp, end = 60.dp, bottom = 36.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TvChip(Icons.Outlined.Lyrics, "Lyrics", onLyrics)
            TvChip(Icons.AutoMirrored.Rounded.QueueMusic, "Up next", onQueue)
            TvChip(Icons.Outlined.Info, "Details", onDetails)
            if (starred != null) TvChip(if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (starred) "Liked" else "Like", { onStar(!starred) })
            Spacer(Modifier.weight(1f))
            TvChip(Icons.Outlined.Bedtime, sleepLabel ?: "Sleep", onSleep)
        }
    }
}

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
internal fun TvChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Surface(onClick = onClick, interactionSource = source, shape = RoundedCornerShape(22.dp),
        color = if (focused) c.onSurface else c.onSurface.copy(alpha = 0.08f), contentColor = if (focused) c.surface else c.onSurface,
        modifier = Modifier.height(44.dp)) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(20.dp)); Text(label, fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(600), modifier = Modifier.padding(start = 8.dp))
        }
    }
}
