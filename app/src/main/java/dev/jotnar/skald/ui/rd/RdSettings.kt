@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.ui.rd

import androidx.compose.foundation.layout.heightIn
import dev.jotnar.skald.ui.sound.label
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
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

    fun where(id: String) = when (routes[id]?.using) { Which.Away -> str(R.string.connected_away); null -> str(R.string.connected_2); else -> str(R.string.connected_at_home) }
    val levelling = when (prefs.levelling) { Levelling.Off -> str(R.string.no_levelling); Levelling.Auto -> str(R.string.levelling_auto); else -> str(R.string.levelling_by, prefs.levelling.label.lowercase()) }
    val quality = if (data.wifiKbps == 0) str(R.string.original_quality) else "${data.wifiKbps} kbps"
    val groupsList = listOf(
        listOf(
            SettingLink(Icons.Outlined.PlayCircle, str(R.string.playback), str(R.string.skip_s_resume_where_you_left, listening.skipBack, listening.skipForward)) { onSection("Listening,Sync,Music playback", str(R.string.playback)) },
            SettingLink(Icons.Outlined.Tune, str(R.string.sound), (if (eq.enabled) str(R.string.equalizer_on) else str(R.string.equalizer_off)) + " · $levelling") { console = true },
            SettingLink(Icons.Outlined.BlurOn, str(R.string.crossfade_mix), if (prefs.crossfadeSec == 0) str(R.string.off) else "${prefs.crossfadeSec} s") { onSection("Sound", str(R.string.crossfade_mix)) },
        ),
        listOf(
            SettingLink(Icons.Outlined.Palette, str(R.string.appearance), listOfNotNull(str(R.string.colour_from_the_cover).takeIf { cover }, str(R.string.pure_black_2).takeIf { prefs.pureBlack }).joinToString(" · ").ifEmpty { str(R.string.standard_colours) }) { onSection("Appearance", str(R.string.appearance)) },
            SettingLink(Icons.Outlined.Lyrics, str(R.string.lyrics), if (prefs.lyricsOnline) str(R.string.from_your_server_lrclib_on) else str(R.string.from_your_server)) { onSection("Music playback", str(R.string.lyrics)) },
            SettingLink(Icons.Outlined.Download, str(R.string.downloads_storage), listOfNotNull(storage?.downloads?.takeIf { it > 0 }?.let(::sizeText), quality).joinToString(" · ")) { onSection("Data & storage", str(R.string.downloads_storage)) },
        ),
        listOf(
            SettingLink(Icons.Outlined.Insights, str(R.string.replay), str(R.string.counted_on_this_phone), onReplay),
            SettingLink(Icons.Outlined.Backup, str(R.string.backup), str(R.string.export_or_import_your_settings)) { onSection("Backup", str(R.string.backup)) },
            SettingLink(Icons.Outlined.Info, str(R.string.about), str(R.string.version_and_welcome)) { onSection("About", str(R.string.about)) },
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
                RdTopRow(start = 12.dp, leading = { RdIconButton(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back), onBack) })
                RdH1(str(R.string.settings))
                Row(
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().height(52.dp).clip(CircleShape).background(c.s3).padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(22.dp), tint = c.onv)
                    Box(Modifier.weight(1f)) {
                        if (query.text.isEmpty()) Text(str(R.string.search_settings), style = rd(16), color = c.onv)
                        BasicTextField(query, textStyle = rd(16).copy(color = c.onSurface), cursorBrush = SolidColor(c.primary), lineLimits = TextFieldLineLimits.SingleLine, modifier = Modifier.fillMaxWidth())
                    }
                    if (query.text.isNotEmpty()) RdIconButton(Icons.Rounded.Close, str(R.string.clear), { query.clearText() }, size = 40.dp, fg = c.onv)
                }
                val q = query.text.toString().trim()
                if (q.isNotEmpty()) {
                    val hits = groupsList.flatten().filter { it.title.contains(q, true) || it.subtitle.contains(q, true) }
                    if (hits.isEmpty()) Text(str(R.string.nothing_matches, q), style = rd(15), color = c.onv, modifier = Modifier.padding(24.dp))
                    else RdGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) { hits.forEach { l -> Item { LinkRow(l) } } }
                    return@Column
                }
                RdGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    Item {
                        ServerRow(Icons.Rounded.Dns, str(R.string.music_server),
                            music?.let { "${it.serverType.replaceFirstChar { ch -> ch.uppercase() }} · ${where(AccountStore.MUSIC_ID)}" } ?: str(R.string.not_connected),
                            music != null && sources.server) { onSection("Sources", str(R.string.servers)) }
                    }
                    Item {
                        ServerRow(Icons.Rounded.Headphones, "Audiobookshelf",
                            abs?.let { str(R.string.books_and_podcasts, where(AccountStore.ABS_ID)) } ?: str(R.string.not_connected),
                            abs != null && sources.audiobookshelf) { onSection("Sources", str(R.string.servers)) }
                    }
                    if (sources.local) Item { ServerRow(Icons.Rounded.Smartphone, str(R.string.this_phone), str(R.string.music_on_this_phone), true) { onSection("Sources", str(R.string.servers)) } }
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
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, Modifier.size(24.dp), tint = c.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = rd(16, 650))
            Text(subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (ok) Icon(Icons.Rounded.CheckCircle, str(R.string.connected), Modifier.size(20.dp), tint = Color(0xFF8CD5A0))
        else Icon(Icons.Rounded.ErrorOutline, str(R.string.not_connected), Modifier.size(20.dp), tint = c.outline)
    }
}

@Composable
private fun LinkRow(l: SettingLink) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(onClick = l.onClick).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(l.icon, null, Modifier.size(22.dp), tint = c.onv)
        Column(Modifier.weight(1f)) {
            Text(l.title, style = rd(16, 600))
            Text(l.subtitle, style = rd(13), color = c.onv, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), tint = c.outline)
    }
}
