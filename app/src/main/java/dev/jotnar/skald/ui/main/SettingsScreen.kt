@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.main

import androidx.compose.material.icons.outlined.SmartButton
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.jotnar.skald.ui.sound.label
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.plural
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.TravelExplore
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.BlurLinear
import androidx.compose.material.icons.outlined.Album
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import dev.jotnar.skald.data.settings.Levelling
import dev.jotnar.skald.data.settings.MusicPrefs
import dev.jotnar.skald.data.settings.DataPrefs
import dev.jotnar.skald.data.downloads.Storage
import dev.jotnar.skald.ui.offline.AheadDialog
import dev.jotnar.skald.ui.offline.CacheLimitDialog
import dev.jotnar.skald.ui.offline.QualityDialog
import dev.jotnar.skald.ui.offline.StorageCard
import dev.jotnar.skald.ui.offline.aheadText
import dev.jotnar.skald.ui.offline.mbText
import dev.jotnar.skald.ui.offline.qualityText
import androidx.compose.material.icons.outlined.SignalCellularAlt
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.WifiLock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import dev.jotnar.skald.data.settings.CarView
import dev.jotnar.skald.data.settings.PlayerCover
import dev.jotnar.skald.data.settings.SeriesView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.BuildConfig
import dev.jotnar.skald.data.settings.LocalOptions
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.data.sources.AccountHealth
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.data.settings.Listening
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.RadioButton
import androidx.compose.ui.graphics.graphicsLayer
import dev.jotnar.skald.ui.player.speedText
import dev.jotnar.skald.ui.setup.morphCorner
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.LocalSkaldColors
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Ajustes (lienzo "Settings & accounts", aprobado): fuentes en tarjetas agrupadas con su estado en
 * vivo (tocar una abre sus opciones: editar, encender/apagar, cerrar sesión), reproducción,
 * sincronización, aspecto, descargas y "acerca de". Las secciones entran escalonadas.
 */
@Composable
fun SettingsScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onConnectMusic: () -> Unit,
    onConnectAbs: () -> Unit,
    onLocalOptions: () -> Unit,
    onDownloads: () -> Unit,
    onReplayWelcome: () -> Unit,
    onEqualizer: () -> Unit = {},
    onDevices: () -> Unit = {},
    onHomeSections: () -> Unit = {},
    /** Teléfono: solo estas secciones (separadas por comas) y este título. */
    only: String? = null,
    title: String = str(R.string.settings),
) {
    val shown = only?.split(",")?.map { it.trim() }?.toSet()
    fun show(section: String) = shown == null || section in shown
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    val parts = List(8) { entrance(40L + it * 60L, m.defaultSpatialSpec()) }
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())
    val local by graph.settings.localOptions.collectAsStateWithLifecycle(initialValue = LocalOptions())
    val music by graph.accounts.musicServer.collectAsStateWithLifecycle(initialValue = null)
    val abs by graph.accounts.audiobookshelf.collectAsStateWithLifecycle(initialValue = null)
    var musicHealth by remember { mutableStateOf<AccountHealth>(AccountHealth.Checking) }
    var absHealth by remember { mutableStateOf<AccountHealth>(AccountHealth.Checking) }
    var confirmSignOut by remember { mutableStateOf<String?>(null) }
    var pickSpeed by remember { mutableStateOf(false) }
    var pickSkip by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(music) { music?.let { musicHealth = AccountHealth.Checking; musicHealth = graph.accountService.checkMusicServer(it) } }
    LaunchedEffect(abs) { abs?.let { absHealth = AccountHealth.Checking; absHealth = graph.accountService.checkAudiobookshelf(it) } }
    fun setSources(s: Sources) { scope.launch { graph.settings.setSources(s) } }
    val routes by graph.routes.routes.collectAsStateWithLifecycle()
    val musicRoute = routes[dev.jotnar.skald.data.sources.AccountStore.MUSIC_ID]
    val absRoute = routes[dev.jotnar.skald.data.sources.AccountStore.ABS_ID]
    var sheet by remember { mutableStateOf<String?>(null) }
    var dataDialog by remember { mutableStateOf<String?>(null) }
    var pickNoInfo by remember { mutableStateOf(false) }

    Surface(color = c.background, modifier = Modifier.fillMaxSize()) {
        // Tablet: columna centrada de 760 dp, como la pantalla de Ajustes nueva.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = dev.jotnar.skald.ui.rd.rdCenterPad(maxWidth)
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = side)) {
            Row(Modifier.height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = str(R.string.back)) }
            }
            Text(
                title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight(600)),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp).rise(parts[0].value, px),
            )

            // Fuentes
            if (show("Sources")) {
            Section(str(R.string.section_sources), Modifier.rise(parts[1].value, px))
            Column(Modifier.rise(parts[1].value, px), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SourceCard(
                    Icons.Outlined.LibraryMusic, c.primaryContainer, c.onPrimaryContainer,
                    title = music?.serverType?.replaceFirstChar { it.uppercase() } ?: str(R.string.music_server),
                    line1 = music?.let { "${it.username.ifEmpty { str(R.string.api_key) }} · v${it.serverVersion.substringBefore(' ')}" } ?: str(R.string.not_connected),
                    line2 = music?.let { routeLine(musicRoute, host(it.url)).first },
                    line2Icon = routeLine(musicRoute, "").second,
                    problem = (musicHealth as? AccountHealth.Problem)?.message.takeIf { music != null && sources.server },
                    status = { HealthStatus(if (music == null) null else musicHealth, on = sources.server) },
                    top = 24.dp, bottom = 6.dp,
                    onClickDirect = if (music == null) onConnectMusic else ({ sheet = "music" }),
                ) { }
                SourceCard(
                    Icons.Outlined.AutoStories, c.tertiaryContainer, c.onTertiaryContainer,
                    title = "Audiobookshelf",
                    line1 = abs?.let { "${it.username} · v${it.serverVersion}" } ?: str(R.string.not_connected),
                    line2 = abs?.let { routeLine(absRoute, host(it.url)).first },
                    line2Icon = routeLine(absRoute, "").second,
                    problem = (absHealth as? AccountHealth.Problem)?.message.takeIf { abs != null && sources.audiobookshelf },
                    status = { HealthStatus(if (abs == null) null else absHealth, on = sources.audiobookshelf) },
                    top = 6.dp, bottom = 6.dp,
                    onClickDirect = if (abs == null) onConnectAbs else ({ sheet = "abs" }),
                ) { }
                val extra = LocalSkaldColors.current
                SourceCard(
                    Icons.Outlined.Smartphone, extra.phoneContainer, extra.onPhoneContainer,
                    title = str(R.string.this_phone), line1 = str(R.string.local_music), line2 = folderLabel(local), problem = null,
                    status = { Text(if (sources.local) str(R.string.on) else str(R.string.off), fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant) },
                    top = 6.dp, bottom = 24.dp, onClickDirect = null,
                ) { close ->
                    MenuItem(Icons.Outlined.Folder, str(R.string.folder_and_options)) { close(); onLocalOptions() }
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.local) str(R.string.turn_off) else str(R.string.turn_on)) { close(); setSources(sources.copy(local = !sources.local)) }
                }
            }
            }

            // Escucha (lienzo "Settings · listening + skip picker", aprobado)
            val speed by graph.settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1f)
            val listening by graph.settings.listening.collectAsStateWithLifecycle(Listening())
            val setListening = { f: (Listening) -> Listening -> scope.launch { graph.settings.setListening(f) }; Unit }
            if (show("Listening")) {
            Column(Modifier.rise(parts[2].value, px)) {
                Section(str(R.string.section_listening))
                SettingRow(Icons.Rounded.Replay, str(R.string.skip_back), str(R.string.audiobooks_and_podcasts), value = "${listening.skipBack} s", onClick = { pickSkip = "back" })
                SettingRow(Icons.Rounded.Replay, str(R.string.skip_forward), str(R.string.audiobooks_and_podcasts), value = "${listening.skipForward} s", onClick = { pickSkip = "forward" }, mirrorIcon = true)
                SettingRow(Icons.Outlined.Speed, str(R.string.default_speed), str(R.string.books_without_their_own_speed), value = speedText(speed), onClick = { pickSpeed = true })
                SwitchRow(Icons.Outlined.ContentCut, str(R.string.skip_silence), str(R.string.default_for_new_books), listening.silence, { on -> setListening { it.copy(silence = on) } })
                SwitchRow(Icons.Outlined.RecordVoiceOver, str(R.string.voice_boost), str(R.string.default_for_new_books), listening.boost, { on -> setListening { it.copy(boost = on) } })
                SwitchRow(Icons.Outlined.Vibration, str(R.string.shake_to_add_time), str(R.string.while_the_sleep_timer_fades_out), listening.shake, { on -> setListening { it.copy(shake = on) } })
            }
            }
            pickSkip?.let { which ->
                val back = which == "back"
                SkipDialog(
                    back = back, current = if (back) listening.skipBack else listening.skipForward,
                    onDismiss = { pickSkip = null },
                ) { v -> pickSkip = null; setListening { if (back) it.copy(skipBack = v) else it.copy(skipForward = v) } }
            }

            // Sincronización
            val offline by graph.cache.offline.collectAsStateWithLifecycle()
            var waiting by remember { mutableIntStateOf(0) }
            LaunchedEffect(offline) { waiting = graph.books.pending.all().size }
            if (show("Sync")) {
            Column(Modifier.rise(parts[3].value, px)) {
                Section(str(R.string.section_sync))
                SettingRow(Icons.Outlined.Sync, str(R.string.progress_sync), str(R.string.saved_to_audiobookshelf_while_you_listen), value = str(R.string.every_15_s))
                SettingRow(
                    Icons.Outlined.CloudOff, str(R.string.when_offline),
                    str(R.string.keep_progress_here_and_sync_later) + if (waiting > 0) str(R.string.waiting, waiting) else "",
                    value = str(R.string.on),
                )
                SettingRow(
                    Icons.Outlined.CloudDone, if (offline.isEmpty()) str(R.string.saved_library) else str(R.string.offline),
                    if (offline.isEmpty()) str(R.string.your_libraries_are_saved_on_this)
                    else str(R.string.showing_saved_copy, offline.joinToString { str(if (it == "music") R.string.offline_music else R.string.offline_spoken) }),
                )
            }
            }

            // Música (lienzo "Settings · volume levelling, lyrics online, pure black", aprobado)
            val musicPrefs by graph.settings.music.collectAsStateWithLifecycle(initialValue = MusicPrefs())
            val setMusic = { f: (MusicPrefs) -> MusicPrefs -> scope.launch { graph.settings.setMusic(f) }; Unit }
            // Sonido (lienzo "Settings · Sound", aprobado; bit-perfect queda fuera por ahora)
            val eqState by graph.eq.state.collectAsStateWithLifecycle()
            if (show("Sound")) {
            Column(Modifier.rise(parts[4].value, px)) {
                Section(str(R.string.section_sound))
                SettingRow(
                    Icons.Outlined.GraphicEq, str(R.string.equalizer),
                    if (eqState.enabled) str(R.string.on_2, eqState.selectedPreset.name, eqState.selectedPreset.source?.let { " ($it)" } ?: "") else str(R.string.off),
                    onClick = onEqualizer,
                )
                SettingRow(
                    Icons.Outlined.Devices, str(R.string.sound_by_device),
                    when (val n = eqState.devices.size) { 0 -> str(R.string.switches_when_you_connect); 1 -> str(R.string.t_1_output_switches_when_you_connect); else -> str(R.string.outputs_switches_when_you_connect, n) },
                    onClick = onDevices,
                )
                SettingRow(Icons.Outlined.BlurLinear, str(R.string.crossfade), str(R.string.songs_blend_into_each_other), value = if (musicPrefs.crossfadeSec == 0) str(R.string.off) else "${musicPrefs.crossfadeSec} s")
                var fade by remember(musicPrefs.crossfadeSec) { mutableFloatStateOf(musicPrefs.crossfadeSec.toFloat()) }
                androidx.compose.material3.Slider(
                    value = fade, onValueChange = { fade = it }, valueRange = 0f..12f, steps = 11,
                    onValueChangeFinished = { val v = fade.toInt(); setMusic { it.copy(crossfadeSec = v) } },
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp),
                )
                if (musicPrefs.crossfadeSec > 0) SwitchRow(Icons.Outlined.Album, str(R.string.keep_albums_gapless), str(R.string.no_crossfade_when_an_album_plays), musicPrefs.gaplessAlbums) { on -> setMusic { it.copy(gaplessAlbums = on) } }
            }
            }

            if (show("Music playback")) {
            Column(Modifier.rise(parts[4].value, px)) {
                Section(str(R.string.section_music_playback))
                SettingRow(Icons.Outlined.Equalizer, str(R.string.volume_levelling), str(R.string.uses_replaygain_so_songs_play_at))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Levelling.entries.forEachIndexed { i, l ->
                        SegmentedButton(
                            selected = musicPrefs.levelling == l, onClick = { setMusic { it.copy(levelling = l) } },
                            shape = SegmentedButtonDefaults.itemShape(i, Levelling.entries.size),
                        ) { Text(l.label) }
                    }
                }
                Text(
                    when (musicPrefs.levelling) {
                        Levelling.Off -> str(R.string.songs_play_as_they_are)
                        Levelling.Track -> str(R.string.every_song_at_the_same_loudness)
                        Levelling.Album -> str(R.string.keeps_the_loud_and_quiet_songs)
                        Levelling.Auto -> str(R.string.auto_album_gain_when_an_album)
                    },
                    fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
                )
                if (musicPrefs.levelling != Levelling.Off) SettingRow(
                    Icons.AutoMirrored.Outlined.VolumeDown, str(R.string.songs_without_levelling_info), str(R.string.lowered_so_they_dont_jump_out),
                    value = if (musicPrefs.noInfoDb == 0) str(R.string.as_they_are) else "−${-musicPrefs.noInfoDb} dB", onClick = { pickNoInfo = true },
                )
                SwitchRow(Icons.Outlined.Lyrics, str(R.string.find_lyrics_online), str(R.string.when_your_server_has_none_lrclib), musicPrefs.lyricsOnline) { on -> setMusic { it.copy(lyricsOnline = on) } }
            }
            }

            // Aspecto
            val wallpaper by graph.settings.wallpaperColors.collectAsStateWithLifecycle(initialValue = false)
            val cover by graph.settings.coverColors.collectAsStateWithLifecycle(initialValue = true)
            if (show("Appearance")) {
            Column(Modifier.rise(parts[4].value, px)) {
                Section(str(R.string.section_appearance))
                if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow(Icons.Outlined.Wallpaper, str(R.string.wallpaper_colours), str(R.string.use_your_wallpaper_colours_instead_of), wallpaper) { scope.launch { graph.settings.setWallpaperColors(it) } }
                SwitchRow(Icons.Outlined.Palette, str(R.string.colours_from_cover_art), str(R.string.the_player_albums_and_artists_take), cover) { scope.launch { graph.settings.setCoverColors(it) } }
                SwitchRow(Icons.Outlined.Contrast, str(R.string.pure_black), str(R.string.black_background_for_oled_screens), musicPrefs.pureBlack) { on -> setMusic { it.copy(pureBlack = on) } }
                if (dev.jotnar.skald.ui.rd.isPhone()) {
                    SettingRow(Icons.Outlined.Dashboard, str(R.string.home_sections), str(R.string.home_sections_how), onClick = onHomeSections)
                    val playerCover by graph.settings.playerCover.collectAsStateWithLifecycle(initialValue = PlayerCover.Fill)
                    SettingRow(Icons.Outlined.Fullscreen, str(R.string.player_cover), str(R.string.player_cover_how))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        PlayerCover.entries.forEachIndexed { i, v ->
                            SegmentedButton(
                                selected = playerCover == v, onClick = { scope.launch { graph.settings.setPlayerCover(v) } },
                                shape = SegmentedButtonDefaults.itemShape(i, PlayerCover.entries.size),
                            ) { Text(str(when (v) { PlayerCover.Fill -> R.string.cover_fill; PlayerCover.Whole -> R.string.cover_whole })) }
                        }
                    }
                    val seriesView by graph.settings.seriesView.collectAsStateWithLifecycle(initialValue = SeriesView.Grid)
                    SettingRow(Icons.Outlined.CollectionsBookmark, str(R.string.series_view), str(R.string.series_view_how))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        SeriesView.entries.forEachIndexed { i, v ->
                            SegmentedButton(
                                selected = seriesView == v, onClick = { scope.launch { graph.settings.setSeriesView(v) } },
                                shape = SegmentedButtonDefaults.itemShape(i, SeriesView.entries.size),
                            ) { Text(str(when (v) { SeriesView.Grid -> R.string.series_grid; SeriesView.Fan -> R.string.series_fan })) }
                        }
                    }
                    val carView by graph.settings.carView.collectAsStateWithLifecycle(initialValue = CarView.Auto)
                    SettingRow(Icons.Outlined.DirectionsCar, str(R.string.car_view), str(R.string.car_view_how_android_auto_shows))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        CarView.entries.forEachIndexed { i, v ->
                            SegmentedButton(
                                selected = carView == v, onClick = { scope.launch { graph.settings.setCarView(v) } },
                                shape = SegmentedButtonDefaults.itemShape(i, CarView.entries.size),
                            ) { Text(str(when (v) { CarView.Auto -> R.string.car_view_auto; CarView.Grid -> R.string.car_view_grid; CarView.List -> R.string.car_view_list })) }
                        }
                    }
                    val chapterProgress by graph.settings.chapterProgress.collectAsStateWithLifecycle(initialValue = true)
                    SwitchRow(Icons.Outlined.Timelapse, str(R.string.progress_by_chapter), str(R.string.progress_by_chapter_how), chapterProgress) { on -> scope.launch { graph.settings.setChapterProgress(on) } }
                }
                // Logos de artistas (TheAudioDB): si se sube uno que faltaba, se vuelve a buscar sin esperar 30 días.
                var logos by remember { mutableStateOf<Pair<Int, Int>?>(null) }
                LaunchedEffect(Unit) { logos = graph.logos.counts() }
                val missing = logos?.second ?: 0
                val logosOn by graph.settings.artistLogos.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.TravelExplore, str(R.string.find_artist_logos_online), str(R.string.sends_the_artists_name_to_theaudiodb), logosOn) { on -> scope.launch { graph.settings.setArtistLogos(on) } }
                if (logosOn) SettingRow(
                    Icons.Outlined.Image, str(R.string.artist_logos),
                    str(R.string.from_theaudiodb) + (logos?.let { (found, none) -> str(R.string.found, found) + if (none > 0) str(R.string.without_one, none) else "" } ?: ""),
                    trailing = {
                        TextButton(enabled = missing > 0, onClick = {
                            scope.launch {
                                val n = graph.logos.forgetMissing()
                                logos = graph.logos.counts()
                                Toast.makeText(context, plural(R.plurals.look_again, n), Toast.LENGTH_SHORT).show()
                            }
                        }) { Text(str(R.string.look_again)) }
                    },
                )
                // Music Tags (editor de etiquetas del servidor): resumen, años, país y logo del artista.
                val tagger by graph.settings.taggerUrl.collectAsStateWithLifecycle(initialValue = "")
                var taggerDialog by remember { mutableStateOf(false) }
                // Se vuelve a preguntar al cerrar el diálogo, por si cambió la dirección o el token.
                var accepted by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(tagger, taggerDialog) { if (!taggerDialog) accepted = graph.eddaAccepts() }
                SettingRow(
                    Icons.Outlined.Info, str(R.string.artist_info_music_tags),
                    if (accepted == false) str(R.string.music_tags_asks_for_an_access)
                    else str(R.string.summary_years_country_and_logo) + tagger.ifBlank { str(R.string.same_server_as_navidrome_port_4541) },
                    onClick = { taggerDialog = true },
                )
                val showMissing by graph.settings.showMissingAlbums.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.LibraryMusic, str(R.string.show_missing_albums_on_artist_pages), str(R.string.albums_and_eps_you_dont_have), showMissing) { scope.launch { graph.settings.setShowMissingAlbums(it) } }
                if (taggerDialog) {
                    var text by remember { mutableStateOf(tagger) }
                    val bad = text.isNotBlank() && dev.jotnar.skald.data.music.ArtistInfoSource.parse(text) == null
                    var token by remember { mutableStateOf<String?>(null) } // null: aún leyendo el guardado
                    LaunchedEffect(Unit) { token = graph.eddaToken.get() }
                    val badToken = !dev.jotnar.skald.data.music.EddaToken.valid(token.orEmpty())
                    AlertDialog(
                        onDismissRequest = { taggerDialog = false },
                        title = { Text(str(R.string.music_tags_address)) },
                        text = {
                            Column {
                                Text(str(R.string.where_skald_reads_the_artist_info), style = MaterialTheme.typography.bodyMedium)
                                androidx.compose.material3.OutlinedTextField(
                                    text, { text = it }, singleLine = true, isError = bad, placeholder = { Text("http://192.168.1.10:4541") },
                                    supportingText = { if (bad) Text(str(R.string.that_doesnt_look_like_an_address)) },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
                                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                                )
                                androidx.compose.material3.OutlinedTextField(
                                    token.orEmpty(), { token = it }, singleLine = true, enabled = token != null, isError = badToken,
                                    label = { Text(str(R.string.access_token)) },
                                    supportingText = { Text(if (badToken) str(R.string.a_token_has_no_spaces_or) else str(R.string.only_if_music_tags_has_a)) },
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
                                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(enabled = !bad && !badToken, onClick = {
                                // El diálogo se cierra al terminar de guardar: así la comprobación ya ve lo nuevo.
                                scope.launch {
                                    graph.settings.setTaggerUrl(text)
                                    token?.let { graph.eddaToken.set(it) }
                                    taggerDialog = false
                                }
                            }) { Text(str(R.string.save)) }
                        },
                        dismissButton = { TextButton(onClick = { taggerDialog = false }) { Text(str(R.string.cancel)) } },
                    )
                }
            }
            }

            // Datos y almacenamiento (lienzo "Settings · data & storage", aprobado)
            val wifiOnly by graph.settings.downloadWifiOnly.collectAsStateWithLifecycle(initialValue = true)
            val data by graph.settings.data.collectAsStateWithLifecycle(initialValue = DataPrefs())
            val groups by graph.downloads.groups.collectAsStateWithLifecycle()
            var storage by remember { mutableStateOf<Storage?>(null) }
            LaunchedEffect(groups, data.cacheMb, dataDialog) { storage = graph.downloads.storage() }
            if (show("Data & storage")) {
            Column(Modifier.rise(parts[5].value, px)) {
                Section(str(R.string.section_data_storage))
                StorageCard(storage, onClick = onDownloads)
                SettingRow(Icons.Outlined.Wifi, str(R.string.streaming_on_wi_fi), str(R.string.music_from_your_server), value = qualityText(data.wifiKbps), onClick = { dataDialog = "wifi" })
                SettingRow(Icons.Outlined.SignalCellularAlt, str(R.string.streaming_on_mobile_data),
                    if (data.mobileKbps > 0) str(R.string.your_server_converts_it_on_the) else str(R.string.music_from_your_server),
                    value = qualityText(data.mobileKbps), onClick = { dataDialog = "mobile" })
                SettingRow(Icons.Outlined.FastForward, str(R.string.get_ahead), str(R.string.saved_while_you_listen_for_tunnels),
                    value = aheadText(data.aheadSongs, data.aheadMinutes), onClick = { dataDialog = "ahead" })
                SettingRow(Icons.Outlined.Storage, str(R.string.cache_limit), str(R.string.oldest_is_cleared_first_downloads_never), value = mbText(data.cacheMb), onClick = { dataDialog = "limit" })
                SettingRow(Icons.Outlined.DeleteSweep, str(R.string.clear_cache), str(R.string.downloads_stay),
                    value = storage?.let { android.text.format.Formatter.formatShortFileSize(context, it.cache) },
                    onClick = { scope.launch { graph.downloads.clearCache(); clearCovers(context); storage = graph.downloads.storage() } })
                SwitchRow(Icons.Outlined.WifiLock, str(R.string.download_on_wi_fi_only), str(R.string.includes_automatic_downloads), wifiOnly) { scope.launch { graph.settings.setDownloadWifiOnly(it) } }
            }
            }

            // Acerca de
            // Copia de ajustes (lienzo "Backup · export / import", aprobado)
            if (show("Backup")) {
            Column(Modifier.rise(parts[6].value, px)) {
                val backup = remember { dev.jotnar.skald.data.backup.BackupService(graph) }
                var importText by remember { mutableStateOf<String?>(null) }
                val exporter = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")) { uri ->
                    uri ?: return@rememberLauncherForActivityResult
                    scope.launch {
                        val ok = suspendRunCatching {
                            val text = backup.export()
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } }
                        }.isSuccess
                        Toast.makeText(context, if (ok) str(R.string.settings_exported) else str(R.string.couldnt_save_the_file), Toast.LENGTH_SHORT).show()
                    }
                }
                val importer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
                    uri ?: return@rememberLauncherForActivityResult
                    scope.launch {
                        importText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            suspendRunCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
                        }
                        if (importText == null) Toast.makeText(context, str(R.string.couldnt_read_the_file), Toast.LENGTH_SHORT).show()
                    }
                }
                Section(str(R.string.section_backup))
                SettingRow(Icons.Outlined.FileUpload, str(R.string.export_settings), str(R.string.save_a_file_with_your_settings), onClick = {
                    exporter.launch("skald-settings-${java.time.LocalDate.now()}.json")
                })
                SettingRow(Icons.Outlined.FileDownload, str(R.string.import_settings), str(R.string.from_a_file_exported_by_skald), onClick = {
                    importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                })
                Text(
                    str(R.string.includes_server_addresses_and_user_names),
                    fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp, bottom = 4.dp),
                )
                importText?.let { text ->
                    AlertDialog(
                        onDismissRequest = { importText = null },
                        title = { Text(str(R.string.import_these_settings)) },
                        text = { Text(str(R.string.they_replace_your_current_settings_equalizer)) },
                        confirmButton = {
                            TextButton(onClick = {
                                importText = null
                                scope.launch {
                                    val missing = backup.import(text)
                                    Toast.makeText(
                                        context,
                                        when {
                                            missing == null -> str(R.string.that_isnt_a_skald_settings_file)
                                            missing.isEmpty() -> str(R.string.settings_imported)
                                            else -> str(R.string.settings_imported_connect_to_sign_in, missing.joinToString(str(R.string.and)))
                                        },
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }) { Text(str(R.string.import_label)) }
                        },
                        dismissButton = { TextButton(onClick = { importText = null }) { Text(str(R.string.cancel)) } },
                    )
                }
            }
            }

            if (show("About")) {
            Column(Modifier.rise(parts[6].value, px)) {
                Section(str(R.string.section_about))
                SettingRow(Icons.Outlined.Info, "Skald", str(R.string.version_github_com_jotnardev_skald, BuildConfig.VERSION_NAME))
                val updateCheck by graph.settings.updateCheck.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.Update, str(R.string.check_for_new_versions), str(R.string.asks_github_once_a_day_nothing), updateCheck) { on -> scope.launch { graph.settings.setUpdateCheck(on) } }
                SettingRow(Icons.Outlined.Replay, str(R.string.show_welcome_again), str(R.string.choose_your_sources_again_accounts_stay), onClick = onReplayWelcome)
                SupportCard(canOpen = dev.jotnar.skald.ui.rd.isPhone())
                Section(str(R.string.works_with_skald))
                SettingRow(Icons.Outlined.LibraryMusic, str(R.string.organize_with_edda), str(R.string.organize_with_edda_how), value = str(R.string.soon))
                // La isla es cosa de móviles y tablets; en la TV no tiene sentido.
                if (dev.jotnar.skald.ui.rd.isPhone()) {
                    val links = LocalUriHandler.current
                    SettingRow(Icons.Outlined.SmartButton, "Material Island", str(R.string.material_island_how),
                        onClick = { runCatching { links.openUri("https://jotnardev.github.io/material-island/") } })
                }
            }
            }
            Spacer(Modifier.height(24.dp))
        }
        }
    }

    if (pickNoInfo) {
        val m by graph.settings.music.collectAsStateWithLifecycle(initialValue = MusicPrefs())
        var choice by remember { mutableIntStateOf(m.noInfoDb) }
        AlertDialog(
            onDismissRequest = { pickNoInfo = false },
            title = { Text(str(R.string.songs_without_levelling_info)) },
            text = {
                Column {
                    Text(str(R.string.most_levelled_songs_end_up_a),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    listOf(0, -3, -6, -9).forEach { v ->
                        Row(Modifier.fillMaxWidth().height(48.dp).clickable { choice = v }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = choice == v, onClick = { choice = v })
                            Text(if (v == 0) str(R.string.as_they_are) else "−${-v} dB", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickNoInfo = false; scope.launch { graph.settings.setMusic { it.copy(noInfoDb = choice) } } }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickNoInfo = false }) { Text(str(R.string.cancel)) } },
        )
    }
    dataDialog?.let { which ->
        val data by graph.settings.data.collectAsStateWithLifecycle(initialValue = DataPrefs())
        val close = { dataDialog = null }
        when (which) {
            "wifi", "mobile" -> QualityDialog(which == "mobile", if (which == "mobile") data.mobileKbps else data.wifiKbps, close) { k ->
                close(); scope.launch { graph.settings.setData { if (which == "mobile") it.copy(mobileKbps = k) else it.copy(wifiKbps = k) } }
            }
            "ahead" -> AheadDialog(data.aheadSongs, data.aheadMinutes, close) { songs, min ->
                close(); scope.launch { graph.settings.setData { it.copy(aheadSongs = songs, aheadMinutes = min) } }
            }
            "limit" -> CacheLimitDialog(data.cacheMb, close) { mb -> close(); scope.launch { graph.settings.setData { it.copy(cacheMb = mb) } } }
        }
    }
    if (pickSpeed) {
        val speed by graph.settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1f)
        SpeedDialog(speed, onDismiss = { pickSpeed = false }) { v -> pickSpeed = false; scope.launch { graph.settings.setSpeechSpeed(v) } }
    }
    sheet?.let { which ->
        val isMusic = which == "music"
        val acct = if (isMusic) music else abs
        if (acct == null) { sheet = null; return@let }
        ConnectionSheet(
            icon = if (isMusic) Icons.Outlined.LibraryMusic else Icons.Outlined.AutoStories,
            container = if (isMusic) c.primaryContainer else c.tertiaryContainer,
            onContainer = if (isMusic) c.onPrimaryContainer else c.onTertiaryContainer,
            subtitle = if (isMusic) str(R.string.text, music?.serverType?.replaceFirstChar { it.uppercase() } ?: str(R.string.music_server), music?.username?.ifEmpty { str(R.string.api_key) }) else "Audiobookshelf · ${abs?.username}",
            route = if (isMusic) musicRoute else absRoute,
            onMode = { mode -> scope.launch { graph.accountService.setAddressMode(isMusic, mode) } },
            onCheck = { scope.launch { graph.routes.check(if (isMusic) dev.jotnar.skald.data.sources.AccountStore.MUSIC_ID else dev.jotnar.skald.data.sources.AccountStore.ABS_ID) } },
            onEdit = { sheet = null; if (isMusic) onConnectMusic() else onConnectAbs() },
            onDismiss = { sheet = null },
            legacyAuth = isMusic && music?.legacyAuth == true,
            menu = { close ->
                if (isMusic) {
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.server) str(R.string.turn_off) else str(R.string.turn_on)) { close(); setSources(sources.copy(server = !sources.server)) }
                    MenuItem(Icons.AutoMirrored.Rounded.Logout, str(R.string.sign_out)) { close(); sheet = null; confirmSignOut = "music" }
                } else {
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.audiobookshelf) str(R.string.turn_off) else str(R.string.turn_on)) { close(); setSources(sources.copy(audiobookshelf = !sources.audiobookshelf)) }
                    MenuItem(Icons.AutoMirrored.Rounded.Logout, str(R.string.sign_out)) { close(); sheet = null; confirmSignOut = "abs" }
                }
            },
        )
    }
    confirmSignOut?.let { which ->
        AlertDialog(
            onDismissRequest = { confirmSignOut = null },
            title = { Text(str(R.string.sign_out_2)) },
            text = { Text(if (which == "music") str(R.string.skald_will_forget_this_music_server) else str(R.string.skald_will_sign_out_of_audiobookshelf)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = null
                    scope.launch { if (which == "music") graph.accountService.signOutMusicServer() else graph.accountService.signOutAudiobookshelf() }
                }) { Text(str(R.string.sign_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = null }) { Text(str(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SpeedDialog(current: Float, onDismiss: () -> Unit, onPick: (Float) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(str(R.string.default_speed)) },
    text = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DEFAULT_SPEEDS.forEach { v -> FilterChip(selected = v == current, onClick = { onPick(v) }, label = { Text(speedText(v)) }) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(str(R.string.close)) } },
)

private val DEFAULT_SPEEDS = listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

/** Elegir cuánto salta "atrás" (5–30 s) o "adelante" (10–60 s). */
@Composable
private fun SkipDialog(back: Boolean, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var choice by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Replay, null, Modifier.graphicsLayer { if (!back) scaleX = -1f }) },
        title = { Text(if (back) str(R.string.skip_back) else str(R.string.skip_forward)) },
        text = {
            Column {
                Text(str(R.string.player_notification_headphones_and_car), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp))
                (if (back) listOf(5, 10, 15, 30) else listOf(10, 15, 30, 45, 60)).forEach { v ->
                    Row(Modifier.fillMaxWidth().height(48.dp).clickable { choice = v }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = choice == v, onClick = { choice = v })
                        Text("$v seconds", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(choice) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str(R.string.cancel)) } },
    )
}

private fun host(url: String) = url.toHttpUrlOrNull()?.let { if (it.port == 80 || it.port == 443) it.host else "${it.host}:${it.port}" } ?: url

private fun folderLabel(o: LocalOptions): String {
    val f = o.folder.trimEnd('/')
    return if (f.isEmpty()) str(R.string.all_folders) else str(R.string.internal_storage, f)
}

@Composable
private fun Section(text: String, modifier: Modifier = Modifier) = Text(
    text, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(600), color = MaterialTheme.colorScheme.primary,
    modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp).semantics { heading() },
)

/** Estado de una cuenta: punto y texto (Online, Checking…, Problem, Off, Connect). */
@Composable
private fun HealthStatus(health: AccountHealth?, on: Boolean) {
    val c = MaterialTheme.colorScheme
    val ok = LocalSkaldColors.current.success
    val (label, color) = when {
        health == null -> str(R.string.connect) to c.primary
        !on -> str(R.string.off) to c.onSurfaceVariant
        health == AccountHealth.Online -> str(R.string.online) to ok
        health is AccountHealth.Problem -> str(R.string.problem) to c.error
        else -> str(R.string.checking_2) to c.onSurfaceVariant
    }
    val tint by animateColorAsState(color, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "health")
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (health != null && on) Box(Modifier.padding(end = 4.dp).size(8.dp).background(tint, CircleShape))
        AnimatedContent(label, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "status") {
            Text(it, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = tint)
        }
    }
}

/**
 * Tarjeta de una fuente (grupo con esquinas grandes fuera y pequeñas entre tarjetas). Se encoge y
 * redondea al pulsar; tocarla abre su menú, o [onClickDirect] si no hay cuenta todavía.
 */
@Composable
private fun SourceCard(
    icon: ImageVector, container: Color, onContainer: Color,
    title: String, line1: String, line2: String?, problem: String?,
    line2Icon: ImageVector? = null,
    status: @Composable () -> Unit,
    top: Dp, bottom: Dp,
    onClickDirect: (() -> Unit)?,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by pressScale(source)
    val t = morphCorner(top, pressed)
    val b = morphCorner(bottom, pressed)
    var open by remember { mutableStateOf(false) }
    Box(Modifier.padding(horizontal = 16.dp)) {
        Surface(
            onClick = { onClickDirect?.invoke() ?: run { open = true } },
            shape = RoundedCornerShape(t, t, b, b), color = c.surfaceContainer, interactionSource = source,
            modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale },
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).background(container, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = onContainer)
                }
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(line1, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    line2?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            line2Icon?.let { i -> Icon(i, contentDescription = null, tint = c.outline, modifier = Modifier.padding(end = 4.dp).size(14.dp)) }
                            AnimatedContent(it, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "route") { t ->
                                Text(t, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 15.sp, color = c.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    problem?.let { Text(it, fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 15.sp, color = c.error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                status()
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
    }
}

@Composable
private fun MenuItem(icon: ImageVector, label: String, onClick: () -> Unit) =
    DropdownMenuItem(text = { Text(label) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)

/** Fila de ajuste: icono, título y explicación, y a la derecha su valor o un control. */
private const val KOFI = "ko-fi.com/jotnardev"

/** Apoyo en Ko-fi. En la TV no suele haber navegador: se enseña la dirección en vez del botón. */
@Composable
private fun SupportCard(canOpen: Boolean) {
    val c = MaterialTheme.colorScheme
    val links = LocalUriHandler.current
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()
            .background(c.tertiaryContainer, RoundedCornerShape(28.dp)).padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalCafe, contentDescription = null, tint = c.onTertiaryContainer, modifier = Modifier.size(28.dp))
            Column(Modifier.padding(start = 14.dp)) {
                Text(str(R.string.support_skald), fontFamily = GoogleSans, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight(700), color = c.onTertiaryContainer)
                Text(str(R.string.support_skald_how), fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onTertiaryContainer)
            }
        }
        if (canOpen) Button(
            // Sin navegador en el aparato, abrir el enlace lanzaría una excepción.
            onClick = { runCatching { links.openUri("https://$KOFI") } },
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.tertiary, contentColor = c.onTertiary),
        ) {
            Text(str(R.string.support_on_kofi), fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(700))
            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 8.dp).size(18.dp))
        } else Text(KOFI, fontFamily = GoogleSans, fontSize = 18.sp, fontWeight = FontWeight(700), color = c.onTertiaryContainer, modifier = Modifier.padding(top = 14.dp))
    }
}

/** Las carátulas guardadas (las de la app y las del coche): se vuelven a pedir al servidor. */
private suspend fun clearCovers(context: android.content.Context) {
    val images = coil3.SingletonImageLoader.get(context)
    images.memoryCache?.clear()
    withContext(Dispatchers.IO) {
        images.diskCache?.clear()
        dev.jotnar.skald.playback.ArtworkCache.clear(context.cacheDir)
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector, title: String, subtitle: String,
    value: String? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    mirrorIcon: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.graphicsLayer { if (mirrorIcon) scaleX = -1f })
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 20.sp)
            Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
        }
        value?.let { Text(it, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, color = c.onSurfaceVariant) }
        trailing?.invoke()
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(icon, title, subtitle, onClick = { onChange(!checked) }, trailing = { Switch(checked = checked, onCheckedChange = onChange) })
