package dev.jotnar.skald.ui.main

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.FilterChip
import dev.jotnar.skald.ui.player.SPEEDS
import dev.jotnar.skald.ui.player.speedLabel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.BuildConfig
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.data.sources.AccountHealth
import dev.jotnar.skald.ui.theme.LocalSkaldColors
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Ajustes: fuentes y cuentas (con su estado en vivo), reproducción, aspecto y modo sin conexión. */
@Composable
fun SettingsScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onConnectMusic: () -> Unit,
    onConnectAbs: () -> Unit,
    onDownloads: () -> Unit,
    onReplayWelcome: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())
    val music by graph.accounts.musicServer.collectAsStateWithLifecycle(initialValue = null)
    val abs by graph.accounts.audiobookshelf.collectAsStateWithLifecycle(initialValue = null)
    var musicHealth by remember { mutableStateOf<AccountHealth>(AccountHealth.Checking) }
    var absHealth by remember { mutableStateOf<AccountHealth>(AccountHealth.Checking) }
    var confirmSignOut by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(music) { music?.let { musicHealth = AccountHealth.Checking; musicHealth = graph.accountService.checkMusicServer(it) } }
    LaunchedEffect(abs) { abs?.let { absHealth = AccountHealth.Checking; absHealth = graph.accountService.checkAudiobookshelf(it) } }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Header("Sources")
            SourceRow(
                Icons.Rounded.Dns, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer,
                "Music server",
                music?.let { "${it.username.ifEmpty { "API key" }} · ${host(it.url)} · ${it.serverType} ${it.serverVersion}" }
                    ?: "Not connected · tap to connect",
                health = music?.let { musicHealth },
                checked = sources.server,
                onToggle = { scope.launch { graph.settings.setSources(sources.copy(server = it)) } },
                onClick = onConnectMusic,
                onSignOut = music?.let { { confirmSignOut = "music" } },
            )
            SourceRow(
                Icons.Rounded.Smartphone, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer,
                "Music on this phone", "Songs saved on this device",
                health = null,
                checked = sources.local,
                onToggle = { scope.launch { graph.settings.setSources(sources.copy(local = it)) } },
                onClick = null, onSignOut = null,
            )
            SourceRow(
                Icons.Rounded.AutoStories, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer,
                "Audiobookshelf",
                abs?.let { "${it.username} · ${host(it.url)} · v${it.serverVersion}" } ?: "Not connected · tap to connect",
                health = abs?.let { absHealth },
                checked = sources.audiobookshelf,
                onToggle = { scope.launch { graph.settings.setSources(sources.copy(audiobookshelf = it)) } },
                onClick = onConnectAbs,
                onSignOut = abs?.let { { confirmSignOut = "abs" } },
            )

            Header("Playback")
            val speed by graph.settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1f)
            var pickSpeed by remember { mutableStateOf(false) }
            ListItem(
                modifier = Modifier.clickable { pickSpeed = true },
                leadingContent = { Icon(Icons.Rounded.Speed, null) },
                supportingContent = { Text("Audiobooks and podcasts · music always plays at 1×") },
                trailingContent = { Text(speedLabel(speed), style = MaterialTheme.typography.labelLarge) },
            ) { Text("Speech speed") }
            ListItem(
                leadingContent = { Icon(Icons.Rounded.Replay10, null) },
                supportingContent = { Text("Back 10 s · forward 30 s, also in the notification") },
            ) { Text("Skip buttons") }
            if (pickSpeed) SpeedDialog(speed, onDismiss = { pickSpeed = false }) { v ->
                pickSpeed = false
                scope.launch { graph.settings.setSpeechSpeed(v) }
            }

            Header("Appearance")
            val wallpaper by graph.settings.wallpaperColors.collectAsStateWithLifecycle(initialValue = false)
            val cover by graph.settings.coverColors.collectAsStateWithLifecycle(initialValue = true)
            ListItem(
                modifier = Modifier.clickable { scope.launch { graph.settings.setWallpaperColors(!wallpaper) } },
                leadingContent = { Icon(Icons.Rounded.Wallpaper, null) },
                supportingContent = { Text("Use your wallpaper colours instead of Skald's") },
                trailingContent = { Switch(checked = wallpaper, onCheckedChange = { scope.launch { graph.settings.setWallpaperColors(it) } }) },
            ) { Text("Wallpaper colours") }
            ListItem(
                modifier = Modifier.clickable { scope.launch { graph.settings.setCoverColors(!cover) } },
                leadingContent = { Icon(Icons.Rounded.Palette, null) },
                supportingContent = { Text("The player, albums and artists take the colours of the cover") },
                trailingContent = { Switch(checked = cover, onCheckedChange = { scope.launch { graph.settings.setCoverColors(it) } }) },
            ) { Text("Colours from cover art") }

            Header("Downloads")
            val groups by graph.downloads.groups.collectAsStateWithLifecycle()
            val context = androidx.compose.ui.platform.LocalContext.current
            ListItem(
                modifier = Modifier.clickable(onClick = onDownloads),
                leadingContent = { Icon(Icons.Rounded.DownloadForOffline, null) },
                supportingContent = {
                    Text(if (groups.isEmpty()) "Nothing downloaded yet"
                    else "${groups.size} item${if (groups.size == 1) "" else "s"} · ${android.text.format.Formatter.formatShortFileSize(context, groups.sumOf { it.bytes })}")
                },
            ) { Text("Downloads") }
            val wifiOnly by graph.settings.downloadWifiOnly.collectAsStateWithLifecycle(initialValue = true)
            ListItem(
                modifier = Modifier.clickable { scope.launch { graph.settings.setDownloadWifiOnly(!wifiOnly) } },
                leadingContent = { Icon(Icons.Rounded.Wifi, null) },
                supportingContent = { Text("Wait for Wi-Fi before downloading") },
                trailingContent = { Switch(checked = wifiOnly, onCheckedChange = { scope.launch { graph.settings.setDownloadWifiOnly(it) } }) },
            ) { Text("Download on Wi-Fi only") }

            Header("Offline")
            val offline by graph.cache.offline.collectAsStateWithLifecycle()
            var waiting by remember { mutableStateOf(0) }
            LaunchedEffect(offline) { waiting = graph.books.pending.all().size }
            ListItem(
                leadingContent = { Icon(if (offline.isEmpty()) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null) },
                supportingContent = {
                    Text(
                        (if (offline.isEmpty()) "Your libraries are saved on this phone, so you can browse them without a connection."
                        else "Showing the saved copy of: ${offline.joinToString { if (it == "music") "music" else "audiobooks and podcasts" }}.") +
                            if (waiting > 0) " $waiting listening position${if (waiting == 1) "" else "s"} will sync when Audiobookshelf is back." else ""
                    )
                },
            ) { Text(if (offline.isEmpty()) "Saved library" else "Offline") }

            Header("About")
            ListItem(supportingContent = { Text("Version ${BuildConfig.VERSION_NAME} · github.com/JotnarDev/skald") }) { Text("Skald") }
            OutlinedButton(onClick = onReplayWelcome, modifier = Modifier.padding(16.dp)) { Text("Show welcome again") }
        }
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
    title = { Text("Speech speed") },
    text = {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            SPEEDS.forEach { v -> FilterChip(selected = v == current, onClick = { onPick(v) }, label = { Text(speedLabel(v)) }) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
)

private fun host(url: String) = url.toHttpUrlOrNull()?.let { if (it.port == 80 || it.port == 443) it.host else "${it.host}:${it.port}" } ?: url

@Composable
private fun Header(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
)

@Composable
private fun SourceRow(
    icon: ImageVector, container: Color, onContainer: Color,
    title: String, subtitle: String, health: AccountHealth?,
    checked: Boolean, onToggle: (Boolean) -> Unit,
    onClick: (() -> Unit)?, onSignOut: (() -> Unit)?,
) {
    val ok = LocalSkaldColors.current.success
    val dot by animateColorAsState(
        when (health) {
            AccountHealth.Online -> ok
            is AccountHealth.Problem -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.outline
        }, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "health",
    )
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        leadingContent = {
            Box(Modifier.size(40.dp).background(container, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = onContainer)
                if (health != null) Box(Modifier.align(Alignment.BottomEnd).size(12.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(2.dp).background(dot, CircleShape))
            }
        },
        supportingContent = {
            Column {
                Text(subtitle)
                (health as? AccountHealth.Problem)?.let { Text(it.message, color = MaterialTheme.colorScheme.error) }
            }
        },
        trailingContent = {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                if (onSignOut != null) IconButton(onClick = onSignOut) { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out") }
                Switch(checked = checked, onCheckedChange = onToggle)
            }
        },
    ) { Text(title) }
}
