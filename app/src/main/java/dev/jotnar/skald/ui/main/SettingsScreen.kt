@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.main

import androidx.compose.material.icons.outlined.Update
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
import androidx.compose.material.icons.outlined.Image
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
    /** Teléfono: solo estas secciones (separadas por comas) y este título. */
    only: String? = null,
    title: String = "Settings",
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
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            }
            Text(
                title, style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight(600)),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp).rise(parts[0].value, px),
            )

            // Fuentes
            if (show("Sources")) {
            Section("Sources", Modifier.rise(parts[1].value, px))
            Column(Modifier.rise(parts[1].value, px), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SourceCard(
                    Icons.Outlined.LibraryMusic, c.primaryContainer, c.onPrimaryContainer,
                    title = music?.serverType?.replaceFirstChar { it.uppercase() } ?: "Music server",
                    line1 = music?.let { "${it.username.ifEmpty { "API key" }} · v${it.serverVersion.substringBefore(' ')}" } ?: "Not connected",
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
                    line1 = abs?.let { "${it.username} · v${it.serverVersion}" } ?: "Not connected",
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
                    title = "This phone", line1 = "Local music", line2 = folderLabel(local), problem = null,
                    status = { Text(if (sources.local) "On" else "Off", fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant) },
                    top = 6.dp, bottom = 24.dp, onClickDirect = null,
                ) { close ->
                    MenuItem(Icons.Outlined.Folder, "Folder and options") { close(); onLocalOptions() }
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.local) "Turn off" else "Turn on") { close(); setSources(sources.copy(local = !sources.local)) }
                }
            }
            }

            // Escucha (lienzo "Settings · listening + skip picker", aprobado)
            val speed by graph.settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1f)
            val listening by graph.settings.listening.collectAsStateWithLifecycle(Listening())
            val setListening = { f: (Listening) -> Listening -> scope.launch { graph.settings.setListening(f) }; Unit }
            if (show("Listening")) {
            Column(Modifier.rise(parts[2].value, px)) {
                Section("Listening")
                SettingRow(Icons.Rounded.Replay, "Skip back", "Audiobooks and podcasts", value = "${listening.skipBack} s", onClick = { pickSkip = "back" })
                SettingRow(Icons.Rounded.Replay, "Skip forward", "Audiobooks and podcasts", value = "${listening.skipForward} s", onClick = { pickSkip = "forward" }, mirrorIcon = true)
                SettingRow(Icons.Outlined.Speed, "Default speed", "Books without their own speed", value = speedText(speed), onClick = { pickSpeed = true })
                SwitchRow(Icons.Outlined.ContentCut, "Skip silence", "Default for new books", listening.silence, { on -> setListening { it.copy(silence = on) } })
                SwitchRow(Icons.Outlined.RecordVoiceOver, "Voice boost", "Default for new books", listening.boost, { on -> setListening { it.copy(boost = on) } })
                SwitchRow(Icons.Outlined.Vibration, "Shake to add time", "While the sleep timer fades out", listening.shake, { on -> setListening { it.copy(shake = on) } })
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
                Section("Sync")
                SettingRow(Icons.Outlined.Sync, "Progress sync", "Saved to Audiobookshelf while you listen", value = "Every 15 s")
                SettingRow(
                    Icons.Outlined.CloudOff, "When offline",
                    "Keep progress here and sync later" + if (waiting > 0) " · $waiting waiting" else "",
                    value = "On",
                )
                SettingRow(
                    Icons.Outlined.CloudDone, if (offline.isEmpty()) "Saved library" else "Offline",
                    if (offline.isEmpty()) "Your libraries are saved on this phone, so you can browse them without a connection."
                    else "Showing the saved copy of ${offline.joinToString { if (it == "music") "music" else "audiobooks and podcasts" }}.",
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
                Section("Sound")
                SettingRow(
                    Icons.Outlined.GraphicEq, "Equalizer",
                    if (eqState.enabled) "On · ${eqState.selectedPreset.name}${eqState.selectedPreset.source?.let { " ($it)" } ?: ""}" else "Off",
                    onClick = onEqualizer,
                )
                SettingRow(
                    Icons.Outlined.Devices, "Sound by device",
                    when (val n = eqState.devices.size) { 0 -> "Switches when you connect"; 1 -> "1 output · switches when you connect"; else -> "$n outputs · switches when you connect" },
                    onClick = onDevices,
                )
                SettingRow(Icons.Outlined.BlurLinear, "Crossfade", "Songs blend into each other", value = if (musicPrefs.crossfadeSec == 0) "Off" else "${musicPrefs.crossfadeSec} s")
                var fade by remember(musicPrefs.crossfadeSec) { mutableFloatStateOf(musicPrefs.crossfadeSec.toFloat()) }
                androidx.compose.material3.Slider(
                    value = fade, onValueChange = { fade = it }, valueRange = 0f..12f, steps = 11,
                    onValueChangeFinished = { val v = fade.toInt(); setMusic { it.copy(crossfadeSec = v) } },
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp),
                )
                if (musicPrefs.crossfadeSec > 0) SwitchRow(Icons.Outlined.Album, "Keep albums gapless", "No crossfade when an album plays in order", musicPrefs.gaplessAlbums) { on -> setMusic { it.copy(gaplessAlbums = on) } }
            }
            }

            if (show("Music playback")) {
            Column(Modifier.rise(parts[4].value, px)) {
                Section("Music playback")
                SettingRow(Icons.Outlined.Equalizer, "Volume levelling", "Uses ReplayGain so songs play at the same loudness")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Levelling.entries.forEachIndexed { i, l ->
                        SegmentedButton(
                            selected = musicPrefs.levelling == l, onClick = { setMusic { it.copy(levelling = l) } },
                            shape = SegmentedButtonDefaults.itemShape(i, Levelling.entries.size),
                        ) { Text(l.name) }
                    }
                }
                Text(
                    when (musicPrefs.levelling) {
                        Levelling.Off -> "Songs play as they are"
                        Levelling.Track -> "Every song at the same loudness"
                        Levelling.Album -> "Keeps the loud and quiet songs of an album as they were mixed"
                        Levelling.Auto -> "Auto: album gain when an album plays in order, track gain otherwise"
                    },
                    fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
                )
                if (musicPrefs.levelling != Levelling.Off) SettingRow(
                    Icons.AutoMirrored.Outlined.VolumeDown, "Songs without levelling info", "Lowered so they don't jump out",
                    value = if (musicPrefs.noInfoDb == 0) "As they are" else "−${-musicPrefs.noInfoDb} dB", onClick = { pickNoInfo = true },
                )
                SwitchRow(Icons.Outlined.Lyrics, "Find lyrics online", "When your server has none · LRCLIB", musicPrefs.lyricsOnline) { on -> setMusic { it.copy(lyricsOnline = on) } }
            }
            }

            // Aspecto
            val wallpaper by graph.settings.wallpaperColors.collectAsStateWithLifecycle(initialValue = false)
            val cover by graph.settings.coverColors.collectAsStateWithLifecycle(initialValue = true)
            if (show("Appearance")) {
            Column(Modifier.rise(parts[4].value, px)) {
                Section("Appearance")
                if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow(Icons.Outlined.Wallpaper, "Wallpaper colours", "Use your wallpaper colours instead of Skald's", wallpaper) { scope.launch { graph.settings.setWallpaperColors(it) } }
                SwitchRow(Icons.Outlined.Palette, "Colours from cover art", "The player, albums and artists take the colours of the cover", cover) { scope.launch { graph.settings.setCoverColors(it) } }
                SwitchRow(Icons.Outlined.Contrast, "Pure black", "Black background for OLED screens", musicPrefs.pureBlack) { on -> setMusic { it.copy(pureBlack = on) } }
                // Logos de artistas (TheAudioDB): si se sube uno que faltaba, se vuelve a buscar sin esperar 30 días.
                var logos by remember { mutableStateOf<Pair<Int, Int>?>(null) }
                LaunchedEffect(Unit) { logos = graph.logos.counts() }
                val missing = logos?.second ?: 0
                val logosOn by graph.settings.artistLogos.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.TravelExplore, "Find artist logos online", "Sends the artist's name to TheAudioDB", logosOn) { on -> scope.launch { graph.settings.setArtistLogos(on) } }
                if (logosOn) SettingRow(
                    Icons.Outlined.Image, "Artist logos",
                    "From TheAudioDB" + (logos?.let { (found, none) -> " · $found found" + if (none > 0) " · $none without one" else "" } ?: ""),
                    trailing = {
                        TextButton(enabled = missing > 0, onClick = {
                            scope.launch {
                                val n = graph.logos.forgetMissing()
                                logos = graph.logos.counts()
                                Toast.makeText(context, "Skald will look again for $n artist${if (n == 1) "" else "s"} when you open them", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Look again") }
                    },
                )
                // Music Tags (editor de etiquetas del servidor): resumen, años, país y logo del artista.
                val tagger by graph.settings.taggerUrl.collectAsStateWithLifecycle(initialValue = "")
                var taggerDialog by remember { mutableStateOf(false) }
                // Se vuelve a preguntar al cerrar el diálogo, por si cambió la dirección o el token.
                var accepted by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(tagger, taggerDialog) { if (!taggerDialog) accepted = graph.eddaAccepts() }
                SettingRow(
                    Icons.Outlined.Info, "Artist info (Music Tags)",
                    if (accepted == false) "Music Tags asks for an access token. Tap to add it."
                    else "Summary, years, country and logo · " + tagger.ifBlank { "same server as Navidrome, port 4541" },
                    onClick = { taggerDialog = true },
                )
                val showMissing by graph.settings.showMissingAlbums.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.LibraryMusic, "Show missing albums on artist pages", "Albums and EPs you don't have yet, from MusicBrainz via Music Tags", showMissing) { scope.launch { graph.settings.setShowMissingAlbums(it) } }
                if (taggerDialog) {
                    var text by remember { mutableStateOf(tagger) }
                    val bad = text.isNotBlank() && dev.jotnar.skald.data.music.ArtistInfoSource.parse(text) == null
                    var token by remember { mutableStateOf<String?>(null) } // null: aún leyendo el guardado
                    LaunchedEffect(Unit) { token = graph.eddaToken.get() }
                    val badToken = !dev.jotnar.skald.data.music.EddaToken.valid(token.orEmpty())
                    AlertDialog(
                        onDismissRequest = { taggerDialog = false },
                        title = { Text("Music Tags address") },
                        text = {
                            Column {
                                Text("Where Skald reads the artist info and logos you write in Music Tags. Leave it empty to use the Navidrome server on port 4541.", style = MaterialTheme.typography.bodyMedium)
                                androidx.compose.material3.OutlinedTextField(
                                    text, { text = it }, singleLine = true, isError = bad, placeholder = { Text("http://192.168.1.10:4541") },
                                    supportingText = { if (bad) Text("That doesn't look like an address") },
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
                                    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                                )
                                androidx.compose.material3.OutlinedTextField(
                                    token.orEmpty(), { token = it }, singleLine = true, enabled = token != null, isError = badToken,
                                    label = { Text("Access token") },
                                    supportingText = { Text(if (badToken) "A token has no spaces or accents" else "Only if Music Tags has a login: its EDDA_API_TOKEN") },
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
                            }) { Text("Save") }
                        },
                        dismissButton = { TextButton(onClick = { taggerDialog = false }) { Text("Cancel") } },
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
                Section("Data & storage")
                StorageCard(storage, onClick = onDownloads)
                SettingRow(Icons.Outlined.Wifi, "Streaming on Wi-Fi", "Music from your server", value = qualityText(data.wifiKbps), onClick = { dataDialog = "wifi" })
                SettingRow(Icons.Outlined.SignalCellularAlt, "Streaming on mobile data",
                    if (data.mobileKbps > 0) "Your server converts it on the fly" else "Music from your server",
                    value = qualityText(data.mobileKbps), onClick = { dataDialog = "mobile" })
                SettingRow(Icons.Outlined.FastForward, "Get ahead", "Saved while you listen, for tunnels and dead zones",
                    value = aheadText(data.aheadSongs, data.aheadMinutes), onClick = { dataDialog = "ahead" })
                SettingRow(Icons.Outlined.Storage, "Cache limit", "Oldest is cleared first; downloads never are", value = mbText(data.cacheMb), onClick = { dataDialog = "limit" })
                SettingRow(Icons.Outlined.DeleteSweep, "Clear cache", "Downloads stay",
                    value = storage?.let { android.text.format.Formatter.formatShortFileSize(context, it.cache) },
                    onClick = { scope.launch { graph.downloads.clearCache(); storage = graph.downloads.storage() } })
                SwitchRow(Icons.Outlined.WifiLock, "Download on Wi-Fi only", "Includes automatic downloads", wifiOnly) { scope.launch { graph.settings.setDownloadWifiOnly(it) } }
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
                        Toast.makeText(context, if (ok) "Settings exported" else "Couldn't save the file", Toast.LENGTH_SHORT).show()
                    }
                }
                val importer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
                    uri ?: return@rememberLauncherForActivityResult
                    scope.launch {
                        importText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            suspendRunCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
                        }
                        if (importText == null) Toast.makeText(context, "Couldn't read the file", Toast.LENGTH_SHORT).show()
                    }
                }
                Section("Backup")
                SettingRow(Icons.Outlined.FileUpload, "Export settings", "Save a file with your settings", onClick = {
                    exporter.launch("skald-settings-${java.time.LocalDate.now()}.json")
                })
                SettingRow(Icons.Outlined.FileDownload, "Import settings", "From a file exported by Skald", onClick = {
                    importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                })
                Text(
                    "Includes server addresses and user names, the equalizer and sound by device, your settings, queues and smart lists. Never passwords or tokens, and no downloads.",
                    fontFamily = GoogleSans, fontSize = 12.sp, lineHeight = 17.sp, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(start = 60.dp, end = 20.dp, bottom = 4.dp),
                )
                importText?.let { text ->
                    AlertDialog(
                        onDismissRequest = { importText = null },
                        title = { Text("Import these settings?") },
                        text = { Text("They replace your current settings, equalizer and queues. Your accounts and downloads stay as they are.") },
                        confirmButton = {
                            TextButton(onClick = {
                                importText = null
                                scope.launch {
                                    val missing = backup.import(text)
                                    Toast.makeText(
                                        context,
                                        when {
                                            missing == null -> "That isn't a Skald settings file"
                                            missing.isEmpty() -> "Settings imported"
                                            else -> "Settings imported. Connect ${missing.joinToString(" and ")} to sign in"
                                        },
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }) { Text("Import") }
                        },
                        dismissButton = { TextButton(onClick = { importText = null }) { Text("Cancel") } },
                    )
                }
            }
            }

            if (show("About")) {
            Column(Modifier.rise(parts[6].value, px)) {
                Section("About")
                SettingRow(Icons.Outlined.Info, "Skald", "Version ${BuildConfig.VERSION_NAME} · github.com/JotnarDev/skald")
                val updateCheck by graph.settings.updateCheck.collectAsStateWithLifecycle(initialValue = true)
                SwitchRow(Icons.Outlined.Update, "Check for new versions", "Asks GitHub once a day; nothing is installed by itself", updateCheck) { on -> scope.launch { graph.settings.setUpdateCheck(on) } }
                SettingRow(Icons.Outlined.Replay, "Show welcome again", "Choose your sources again; accounts stay signed in", onClick = onReplayWelcome)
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
            title = { Text("Songs without levelling info") },
            text = {
                Column {
                    Text("Most levelled songs end up a few dB quieter, so songs without the info are lowered to match.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
                    listOf(0, -3, -6, -9).forEach { v ->
                        Row(Modifier.fillMaxWidth().height(48.dp).clickable { choice = v }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = choice == v, onClick = { choice = v })
                            Text(if (v == 0) "As they are" else "−${-v} dB", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickNoInfo = false; scope.launch { graph.settings.setMusic { it.copy(noInfoDb = choice) } } }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickNoInfo = false }) { Text("Cancel") } },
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
            subtitle = if (isMusic) "${music?.serverType?.replaceFirstChar { it.uppercase() } ?: "Music server"} · ${music?.username?.ifEmpty { "API key" }}" else "Audiobookshelf · ${abs?.username}",
            route = if (isMusic) musicRoute else absRoute,
            onMode = { mode -> scope.launch { graph.accountService.setAddressMode(isMusic, mode) } },
            onCheck = { scope.launch { graph.routes.check(if (isMusic) dev.jotnar.skald.data.sources.AccountStore.MUSIC_ID else dev.jotnar.skald.data.sources.AccountStore.ABS_ID) } },
            onEdit = { sheet = null; if (isMusic) onConnectMusic() else onConnectAbs() },
            onDismiss = { sheet = null },
            legacyAuth = isMusic && music?.legacyAuth == true,
            menu = { close ->
                if (isMusic) {
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.server) "Turn off" else "Turn on") { close(); setSources(sources.copy(server = !sources.server)) }
                    MenuItem(Icons.AutoMirrored.Rounded.Logout, "Sign out") { close(); sheet = null; confirmSignOut = "music" }
                } else {
                    MenuItem(Icons.Outlined.PowerSettingsNew, if (sources.audiobookshelf) "Turn off" else "Turn on") { close(); setSources(sources.copy(audiobookshelf = !sources.audiobookshelf)) }
                    MenuItem(Icons.AutoMirrored.Rounded.Logout, "Sign out") { close(); sheet = null; confirmSignOut = "abs" }
                }
            },
        )
    }
    confirmSignOut?.let { which ->
        AlertDialog(
            onDismissRequest = { confirmSignOut = null },
            title = { Text("Sign out?") },
            text = { Text(if (which == "music") "Skald will forget this music server and its saved password." else "Skald will sign out of Audiobookshelf and forget the session.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = null
                    scope.launch { if (which == "music") graph.accountService.signOutMusicServer() else graph.accountService.signOutAudiobookshelf() }
                }) { Text("Sign out") }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SpeedDialog(current: Float, onDismiss: () -> Unit, onPick: (Float) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Default speed") },
    text = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DEFAULT_SPEEDS.forEach { v -> FilterChip(selected = v == current, onClick = { onPick(v) }, label = { Text(speedText(v)) }) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
)

private val DEFAULT_SPEEDS = listOf(0.75f, 0.9f, 1f, 1.1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

/** Elegir cuánto salta "atrás" (5–30 s) o "adelante" (10–60 s). */
@Composable
private fun SkipDialog(back: Boolean, current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var choice by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Replay, null, Modifier.graphicsLayer { if (!back) scaleX = -1f }) },
        title = { Text(if (back) "Skip back" else "Skip forward") },
        text = {
            Column {
                Text("Player, notification, headphones and car", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun host(url: String) = url.toHttpUrlOrNull()?.let { if (it.port == 80 || it.port == 443) it.host else "${it.host}:${it.port}" } ?: url

private fun folderLabel(o: LocalOptions): String {
    val f = o.folder.trimEnd('/')
    return if (f.isEmpty()) "All folders" else "Internal storage/$f"
}

@Composable
private fun Section(text: String, modifier: Modifier = Modifier) = Text(
    text, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight(600), color = MaterialTheme.colorScheme.primary,
    modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
)

/** Estado de una cuenta: punto y texto (Online, Checking…, Problem, Off, Connect). */
@Composable
private fun HealthStatus(health: AccountHealth?, on: Boolean) {
    val c = MaterialTheme.colorScheme
    val ok = LocalSkaldColors.current.success
    val (label, color) = when {
        health == null -> "Connect" to c.primary
        !on -> "Off" to c.onSurfaceVariant
        health == AccountHealth.Online -> "Online" to ok
        health is AccountHealth.Problem -> "Problem" to c.error
        else -> "Checking" to c.onSurfaceVariant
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
