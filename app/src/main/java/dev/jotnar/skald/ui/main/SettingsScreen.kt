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

/** Ajustes: fuentes y cuentas (con su estado en vivo). Reproducción y sincronización llegan en M3–M4. */
@Composable
fun SettingsScreen(
    graph: AppGraph,
    onBack: () -> Unit,
    onConnectMusic: () -> Unit,
    onConnectAbs: () -> Unit,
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
                "Music on this phone", "Choose folders in M3",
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
