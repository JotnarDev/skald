@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.rd

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.core.net.Which
import dev.jotnar.skald.data.downloads.Storage
import dev.jotnar.skald.data.settings.DataPrefs
import dev.jotnar.skald.data.settings.Levelling
import dev.jotnar.skald.data.settings.Listening
import dev.jotnar.skald.data.settings.MusicPrefs
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.data.sources.AccountStore
import dev.jotnar.skald.ui.player.LocalPlayer

/** Una fila de Ajustes con su destino; [sections] abre esas secciones de la pantalla de siempre. */
private data class SettingLink(val icon: ImageVector, val title: String, val subtitle: String, val onClick: () -> Unit)

/**
 * Ajustes del teléfono (tablero RDSettings): buscador, la tarjeta de servidores y grupos que abren
 * cada parte (Playback, Sound, Crossfade & mix; Appearance, Lyrics, Downloads & storage; Replay).
 * Sound abre la consola de sonido.
 */
@Composable
fun RdSettings(graph: AppGraph, onBack: () -> Unit, onSection: (sections: String, title: String) -> Unit, onReplay: () -> Unit, onAutoEq: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val music by graph.accounts.musicServer.collectAsStateWithLifecycle(initialValue = null)
    val abs by graph.accounts.audiobookshelf.collectAsStateWithLifecycle(initialValue = null)
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())
    val routes by graph.routes.routes.collectAsStateWithLifecycle()
    val prefs by graph.settings.music.collectAsStateWithLifecycle(MusicPrefs())
    val listening by graph.settings.listening.collectAsStateWithLifecycle(Listening())
    val eq by graph.eq.state.collectAsStateWithLifecycle()
    val cover by graph.settings.coverColors.collectAsStateWithLifecycle(initialValue = true)
    val data by graph.settings.data.collectAsStateWithLifecycle(DataPrefs())
    val groups by graph.downloads.groups.collectAsStateWithLifecycle()
    var storage by remember { mutableStateOf<Storage?>(null) }
    LaunchedEffect(groups) { storage = graph.downloads.storage() }
    var console by remember { mutableStateOf(false) }
    if (console) RdSoundConsole(graph, onDismiss = { console = false }, onAutoEq = { console = false; onAutoEq() })

    fun where(id: String) = when (routes[id]?.using) { Which.Away -> "connected away"; null -> "connected"; else -> "connected at home" }
    val levelling = when (prefs.levelling) { Levelling.Off -> "no levelling"; Levelling.Auto -> "levelling auto"; else -> "levelling by ${prefs.levelling.name.lowercase()}" }
    val quality = if (data.wifiKbps == 0) "original quality" else "${data.wifiKbps} kbps"
    val groupsList = listOf(
        listOf(
            SettingLink(Icons.Outlined.PlayCircle, "Playback", "Skip ${listening.skipBack} / ${listening.skipForward} s · resume where you left") { onSection("Listening,Sync,Music playback", "Playback") },
            SettingLink(Icons.Outlined.Tune, "Sound", (if (eq.enabled) "Equalizer on" else "Equalizer off") + " · $levelling") { console = true },
            SettingLink(Icons.Outlined.BlurOn, "Crossfade & mix", if (prefs.crossfadeSec == 0) "Off" else "${prefs.crossfadeSec} s") { onSection("Sound", "Crossfade & mix") },
        ),
        listOf(
            SettingLink(Icons.Outlined.Palette, "Appearance", listOfNotNull("Colour from the cover".takeIf { cover }, "pure black".takeIf { prefs.pureBlack }).joinToString(" · ").ifEmpty { "Standard colours" }) { onSection("Appearance", "Appearance") },
            SettingLink(Icons.Outlined.Lyrics, "Lyrics", if (prefs.lyricsOnline) "From your server · LRCLIB on" else "From your server") { onSection("Music playback", "Lyrics") },
            SettingLink(Icons.Outlined.Download, "Downloads & storage", listOfNotNull(storage?.downloads?.takeIf { it > 0 }?.let(::sizeText), quality).joinToString(" · ")) { onSection("Data & storage", "Downloads & storage") },
        ),
        listOf(
            SettingLink(Icons.Outlined.Insights, "Replay", "Counted on this phone", onReplay),
            SettingLink(Icons.Outlined.Backup, "Backup", "Export or import your settings") { onSection("Backup", "Backup") },
            SettingLink(Icons.Outlined.Info, "About", "Version and welcome") { onSection("About", "About") },
        ),
    )
    val query = rememberTextFieldState()
    Surface(color = c.background, contentColor = c.onSurface, modifier = Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            RdBackdrop(LocalPlayer.current.current?.cover, 0.2f)
            val side = rdCenterPad(maxWidth)
            val settingsScroll = rememberScrollState()
            RdStatusScrim(settingsScroll)
            Column(Modifier.fillMaxSize().verticalScroll(settingsScroll).navigationBarsPadding().padding(start = side, end = side, bottom = 24.dp)) {
                RdTopRow(start = 12.dp, leading = { RdIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack) })
                RdH1("Settings")
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().height(52.dp).clip(CircleShape).background(c.s3).padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = c.onv)
                    Box(Modifier.weight(1f)) {
                        if (query.text.isEmpty()) Text("Search settings", style = rd(16), color = c.onv)
                        BasicTextField(query, textStyle = rd(16).copy(color = c.onSurface), cursorBrush = SolidColor(c.primary), lineLimits = TextFieldLineLimits.SingleLine, modifier = Modifier.fillMaxWidth())
                    }
                    if (query.text.isNotEmpty()) RdIconButton(Icons.Rounded.Close, "Clear", { query.clearText() }, size = 40.dp, fg = c.onv)
                }
                val q = query.text.toString().trim()
                if (q.isNotEmpty()) {
                    val hits = groupsList.flatten().filter { it.title.contains(q, true) || it.subtitle.contains(q, true) }
                    if (hits.isEmpty()) Text("Nothing matches “$q”.", style = rd(15), color = c.onv, modifier = Modifier.padding(24.dp))
                    else RdGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) { hits.forEach { l -> Item { LinkRow(l) } } }
                    return@Column
                }
                RdGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    Item {
                        ServerRow(Icons.Rounded.Dns, "Music server",
                            music?.let { "${it.serverType.replaceFirstChar { ch -> ch.uppercase() }} · ${where(AccountStore.MUSIC_ID)}" } ?: "Not connected",
                            music != null && sources.server) { onSection("Sources", "Servers") }
                    }
                    Item {
                        ServerRow(Icons.Rounded.Headphones, "Audiobookshelf",
                            abs?.let { "Books and podcasts · ${where(AccountStore.ABS_ID)}" } ?: "Not connected",
                            abs != null && sources.audiobookshelf) { onSection("Sources", "Servers") }
                    }
                    if (sources.local) Item { ServerRow(Icons.Rounded.Smartphone, "This phone", "Music on this phone", true) { onSection("Sources", "Servers") } }
                }
                groupsList.forEachIndexed { gi, g ->
                    RdGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = if (gi == 0) 22.dp else 14.dp).rdEnter(gi)) { g.forEach { l -> Item { LinkRow(l) } } }
                }
            }
        }
    }
}

@Composable
private fun ServerRow(icon: ImageVector, title: String, subtitle: String, ok: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = c.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = rd(16, 650))
            Text(subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (ok) Icon(Icons.Rounded.CheckCircle, "Connected", Modifier.size(20.dp), tint = Color(0xFF8CD5A0))
        else Icon(Icons.Rounded.ErrorOutline, "Not connected", Modifier.size(20.dp), tint = c.outline)
    }
}

@Composable
private fun LinkRow(l: SettingLink) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(58.dp).clickable(onClick = l.onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(l.icon, null, Modifier.size(22.dp), tint = c.onv)
        Column(Modifier.weight(1f)) {
            Text(l.title, style = rd(16, 600))
            Text(l.subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.outline)
    }
}
