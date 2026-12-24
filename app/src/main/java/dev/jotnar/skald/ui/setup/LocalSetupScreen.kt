package dev.jotnar.skald.ui.setup

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.jotnar.skald.data.music.LocalMusicSource
import dev.jotnar.skald.data.settings.LocalOptions
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.LocalSkaldColors

/**
 * "Music on this phone" (lienzo aprobado): carpeta que se lee, letras .lrc/.txt, mezclar con el
 * servidor y ocultar audios cortos. Cada cambio se guarda al momento. "Finish" pide el permiso de
 * audio si falta y termina la configuración.
 */
@Composable
fun LocalSetupScreen(options: LocalOptions, onChange: (LocalOptions) -> Unit, onBack: (() -> Unit)?, onFinish: () -> Unit, finishLabel: String = str(R.string.finish)) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    val parts = List(7) { entrance(80L + it * 60L, m.defaultSpatialSpec()) }
    val extra = LocalSkaldColors.current

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val resolver = context.contentResolver
            suspendRunCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            // Se suelta el permiso de la carpeta anterior.
            options.tree?.takeIf { it != uri.toString() }?.let { old ->
                suspendRunCatching { resolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            }
            onChange(options.copy(folder = LocalMusicSource.folderOf(uri), tree = uri.toString()))
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onFinish() }
    val finish = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED) onFinish()
        else permission.launch(Manifest.permission.READ_MEDIA_AUDIO)
    }

    Surface(color = c.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                SetupHeader(onBack, step = 0, total = 0, accent = c.primary)
                StepIcon(Icons.Outlined.Smartphone, extra.phoneContainer, extra.onPhoneContainer, Modifier.padding(top = 20.dp))
                Text(
                    str(R.string.music_on_this_phone),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.padding(top = 20.dp).rise(parts[0].value, px),
                )
                Text(
                    str(R.string.choose_the_folder_where_you_keep),
                    style = SetupBody, color = c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp).rise(parts[1].value, px),
                )
                FolderCard(options, onChange = {
                    val music = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Music")
                    pick.launch(music)
                }, Modifier.padding(top = 24.dp).rise(parts[2].value, px))
                Column(Modifier.padding(top = 12.dp)) {
                    Toggle(str(R.string.read_lyrics_files), str(R.string.lrc_and_txt_files_next_to), options.lyrics, Modifier.rise(parts[3].value, px)) {
                        onChange(options.copy(lyrics = it))
                    }
                    Toggle(str(R.string.show_in_one_library), str(R.string.mix_phone_and_server_music_in), options.mixed, Modifier.rise(parts[4].value, px)) {
                        onChange(options.copy(mixed = it))
                    }
                    Toggle(str(R.string.skip_short_audio), str(R.string.hide_voice_notes_and_ringtones_under), options.skipShort, Modifier.rise(parts[5].value, px)) {
                        onChange(options.copy(skipShort = it))
                    }
                }
                Spacer(Modifier.padding(top = 20.dp))
            }
            PillButton(
                onClick = finish, accent = c.primary, onAccent = c.onPrimary,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp).rise(parts[6].value, px),
            ) { Text(finishLabel, style = pillLabel(17)) }
        }
    }
}

/** Carpeta elegida y "Change"; el nombre cambia deslizándose cuando se elige otra. */
@Composable
private fun FolderCard(options: LocalOptions, onChange: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val extra = LocalSkaldColors.current
    val trimmed = options.folder.trimEnd('/')
    val sd = options.tree?.let { suspendRunCatching { DocumentsContract.getTreeDocumentId(Uri.parse(it)) }.getOrNull() }
        ?.let { !it.startsWith("primary:") } ?: false
    val volume = if (sd) str(R.string.sd_card) else str(R.string.internal_storage_2)
    val name = trimmed.substringAfterLast('/').ifEmpty { volume }
    val path = if (trimmed.isEmpty()) str(R.string.all_folders) else "$volume/$trimmed"
    Surface(color = c.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = extra.onPhoneContainer, modifier = Modifier.size(28.dp))
            AnimatedContent(
                name to path,
                transitionSpec = { (slideInVertically(m.defaultSpatialSpec()) { it / 2 } + fadeIn(m.defaultEffectsSpec())) togetherWith (slideOutVertically(m.fastSpatialSpec()) { -it / 2 } + fadeOut(m.fastEffectsSpec())) },
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                label = "folder",
            ) { (n, p) ->
                Column {
                    Text(n, fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p, fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            PillButton(onClick = onChange, accent = c.primary, onAccent = c.onPrimary, outlined = true, height = 40.dp, hPadding = 16.dp) {
                Text(str(R.string.change), style = pillLabel(14, 550))
            }
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, fontFamily = GoogleSans, fontSize = 16.sp)
            Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
