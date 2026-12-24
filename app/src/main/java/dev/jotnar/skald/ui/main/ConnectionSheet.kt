package dev.jotnar.skald.ui.main

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.material.icons.outlined.LockOpen
import dev.jotnar.skald.core.net.ServerUrl
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.core.net.Probe
import dev.jotnar.skald.core.net.Route
import dev.jotnar.skald.core.net.ServerRoutes.Companion.hostPort
import dev.jotnar.skald.core.net.Which
import dev.jotnar.skald.data.sources.AddressMode
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.LocalSkaldColors

/** Línea de la tarjeta de Ajustes: por qué dirección se llega ahora ("Home · 192.168.1.10:4533"). */
fun routeLine(route: Route?, fallback: String): Pair<String, ImageVector?> {
    if (route?.away == null) return fallback to null
    return if (route.using == Which.Away) str(R.string.away, route.away.hostPort()) to Icons.Outlined.VpnLock
    else str(R.string.home, route.home.hostPort()) to Icons.Outlined.Home
}

/**
 * Hoja "Connection" (lienzo "Settings · connection sheet", aprobado): automático o una dirección
 * fija, el estado de cada una, "Check now" y "Edit addresses". El menú ⋮ guarda apagar y cerrar sesión.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSheet(
    icon: ImageVector, container: Color, onContainer: Color, subtitle: String,
    route: Route?, onMode: (AddressMode) -> Unit, onCheck: () -> Unit, onEdit: () -> Unit,
    onDismiss: () -> Unit, menu: @Composable (close: () -> Unit) -> Unit,
    /** La cuenta entra con la contraseña apenas disfrazada (servidores Subsonic antiguos). */
    legacyAuth: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val mode = route?.mode ?: AddressMode.Auto
    val hasAway = route?.away != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(container, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = onContainer)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(str(R.string.connection), style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight(600)))
                    Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    var open by remember { mutableStateOf(false) }
                    IconButton(onClick = { open = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = str(R.string.more)) }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
                }
            }
            Text(str(R.string.use), fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(600), color = c.primary, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 6.dp))
            ModeRow(Icons.Rounded.SwapHoriz, str(R.string.automatic), str(R.string.home_when_it_answers_away_otherwise), mode == AddressMode.Auto, enabled = true, status = null) { onMode(AddressMode.Auto) }
            ModeRow(
                Icons.Outlined.Home, str(R.string.home_address), route?.home?.hostPort() ?: "—", mode == AddressMode.Home, enabled = hasAway,
                status = route?.let { status(it.homeProbe, it.using == Which.Home, it.checking) },
            ) { onMode(AddressMode.Home) }
            ModeRow(
                Icons.Outlined.VpnLock, str(R.string.away_address), route?.away?.hostPort() ?: str(R.string.not_set_add_one_in_edit), mode == AddressMode.Away, enabled = hasAway,
                status = route?.takeIf { hasAway }?.let { status(it.awayProbe, it.using == Which.Away, it.checking) },
            ) { onMode(AddressMode.Away) }
            cleartextWarning(route, legacyAuth)?.let { warning ->
                Row(
                    Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp).fillMaxWidth().background(c.errorContainer, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null, tint = c.onErrorContainer, modifier = Modifier.size(18.dp))
                    Text(warning, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onErrorContainer)
                }
            }
            Row(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 14.dp).fillMaxWidth().background(c.surface, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Info, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(
                    str(R.string.skald_checks_both_when_you_open),
                    fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant,
                )
            }
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onCheck, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text(str(R.string.check_now), fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(550))
                }
                Button(onClick = onEdit, modifier = Modifier.weight(1f).height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary)) {
                    Text(str(R.string.edit_addresses), fontFamily = GoogleSans, fontSize = 15.sp, fontWeight = FontWeight(600))
                }
            }
        }
    }
}

private data class Status(val text: String, val ok: Boolean)

private fun status(p: Probe?, inUse: Boolean, checking: Boolean): Status? = when {
    p == null && checking -> Status(str(R.string.checking), false)
    p == null -> null
    p.ok && inUse -> Status(str(R.string.in_use_ms, p.ms), true)
    p.ok -> Status(str(R.string.reachable_ms, p.ms), true)
    else -> Status(str(R.string.no_reply), false)
}

@Composable
private fun ModeRow(icon: ImageVector, title: String, subtitle: String, selected: Boolean, enabled: Boolean, status: Status?, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) c.secondaryContainer.copy(alpha = 0.55f) else Color.Transparent, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "mode")
    Row(
        Modifier.padding(horizontal = 8.dp).fillMaxWidth().background(bg, RoundedCornerShape(16.dp))
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, colors = RadioButtonDefaults.colors(selectedColor = c.primary), modifier = Modifier.padding(start = 8.dp))
        Spacer(Modifier.width(14.dp))
        Icon(icon, contentDescription = null, tint = if (enabled) c.onSurfaceVariant else c.outline)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, fontFamily = GoogleSans, fontSize = 16.sp, lineHeight = 21.sp, color = if (enabled) c.onSurface else c.outline)
            Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AnimatedContent(status, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "status") { s ->
            if (s != null) Row(Modifier.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val color = if (s.ok) LocalSkaldColors.current.success else c.outline
                Box(Modifier.size(8.dp).background(color, CircleShape))
                Text(s.text, fontFamily = GoogleSans, fontSize = 12.sp, color = color, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Qué avisar de la dirección en uso: http fuera de la red de casa o la VPN, o el acceso antiguo sin HTTPS. */
internal fun cleartextWarning(route: Route?, legacyAuth: Boolean): String? {
    val url = route?.active ?: return null
    return when {
        url.isHttps -> null
        legacyAuth -> str(R.string.not_encrypted_and_this_server_only)
        ServerUrl.needsCleartextWarning(url) -> str(R.string.not_encrypted_anyone_on_the_way)
        else -> null
    }
}
