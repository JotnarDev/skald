package dev.jotnar.skald.ui.connect

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.ui.components.SkaldLogo
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.theme.LocalSkaldColors
import dev.jotnar.skald.ui.theme.SkaldShapes

/**
 * Conectar un servidor de música (Subsonic) o Audiobookshelf. Los campos entran escalonados; un error
 * sacude la tarjeta de estado; al conectar se ve la confirmación y se sigue con [onDone].
 * [onSkip] solo aparece durante la configuración inicial.
 */
@Composable
fun ConnectScreen(vm: ConnectViewModel, onBack: (() -> Unit)?, onSkip: (() -> Unit)?, onDone: () -> Unit) {
    val music = vm.kind == ServerKind.Music
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    val focus = LocalFocusManager.current
    val parts = List(7) { entrance(60L + it * 70L, m.defaultSpatialSpec()) }
    var showSecret by rememberSaveable { mutableStateOf(false) }
    val state = vm.state
    val working = state is ConnectState.Working
    val submit = { focus.clearFocus(); vm.connect(onDone = onDone) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(bottom = 16.dp),
        ) {
            SkaldLogo(Modifier.size(56.dp).rise(parts[0].value, px))
            Text(
                if (music) "Connect a music server" else "Connect Audiobookshelf",
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.padding(top = 16.dp).rise(parts[0].value, px),
            )
            Text(
                if (music) "Navidrome, Gonic, Airsonic or any Subsonic-compatible server."
                else "Your audiobooks and podcasts, with progress synced to the server.",
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp).rise(parts[1].value, px),
            )

            if (music) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 16.dp).rise(parts[2].value, px)) {
                    // Etiquetas cortas y de una línea: con "Username & password" el botón saltaba a dos
                    // líneas, crecía más que el otro y se le cortaban las esquinas.
                    listOf("Password", "API key").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = vm.useApiKey == (i == 1),
                            onClick = { vm.useApiKey = i == 1; vm.edited() },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                            enabled = !working,
                        ) { Text(label, maxLines = 1, softWrap = false) }
                    }
                }
            }

            OutlinedTextField(
                value = vm.url,
                shape = SkaldShapes.field,
                onValueChange = { vm.url = it; vm.edited() },
                label = { Text("Server address") },
                placeholder = { Text(if (music) "http://192.168.1.10:4533" else "http://192.168.1.10:13378") },
                singleLine = true,
                enabled = !working,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().rise(parts[3].value, px),
            )
            AnimatedVisibility(
                visible = !vm.useApiKey,
                enter = expandVertically(m.defaultSpatialSpec()) + fadeIn(m.defaultEffectsSpec()),
                exit = shrinkVertically(m.fastSpatialSpec()) + fadeOut(m.fastEffectsSpec()),
            ) {
                OutlinedTextField(
                    value = vm.username,
                    shape = SkaldShapes.field,
                    onValueChange = { vm.username = it; vm.edited() },
                    label = { Text("Username") },
                    singleLine = true,
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).rise(parts[4].value, px)
                        .semantics { contentType = ContentType.Username },
                )
            }
            LaunchedEffect(vm) { snapshotFlow { vm.secret.text.toString() }.drop(1).collect { vm.edited() } }
            OutlinedSecureTextField(
                state = vm.secret,
                shape = SkaldShapes.field,
                label = { Text(if (vm.useApiKey) "API key" else "Password") },
                enabled = !working,
                textObfuscationMode = if (showSecret) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                trailingIcon = {
                    IconButton(onClick = { showSecret = !showSecret }) {
                        Icon(
                            if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showSecret) "Hide" else "Show",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                onKeyboardAction = { if (vm.canSubmit) submit() },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).rise(parts[5].value, px)
                    .semantics { contentType = ContentType.Password },
            )
            if (vm.editing && vm.secret.text.isEmpty()) {
                Text(
                    "Saved accounts never show their ${if (vm.useApiKey) "key" else "password"}. Enter it again to reconnect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            StatusCard(state, Modifier.padding(top = 20.dp))

            Spacer(Modifier.height(32.dp))
            Button(
                onClick = submit,
                enabled = vm.canSubmit,
                modifier = Modifier.fillMaxWidth().height(56.dp).rise(parts[6].value, px),
            ) {
                AnimatedContent(working, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "btn") { w ->
                    if (w) LoadingIndicator(Modifier.size(32.dp), color = c.onPrimary)
                    else Text(if (vm.editing) "Reconnect" else "Connect", style = MaterialTheme.typography.titleMedium)
                }
            }
            if (onSkip != null) {
                TextButton(onClick = onSkip, enabled = !working, modifier = Modifier.fillMaxWidth().rise(parts[6].value, px)) {
                    Text("Skip for now")
                }
            }
        }
    }

    if (state is ConnectState.ConfirmCleartext) {
        AlertDialog(
            onDismissRequest = vm::dismissCleartext,
            icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) },
            title = { Text("Unencrypted connection") },
            text = {
                Text(
                    "${state.host} is not on your local network or VPN, and the address uses http. " +
                        "Your password and music would travel unencrypted. Use https if the server supports it."
                )
            },
            confirmButton = { TextButton(onClick = { vm.connect(cleartextConfirmed = true, onDone = onDone) }) { Text("Connect anyway") } },
            dismissButton = { TextButton(onClick = vm::dismissCleartext) { Text("Cancel") } },
        )
    }
}

@Composable
private fun StatusCard(state: ConnectState, modifier: Modifier) {
    val shake = remember { Animatable(0f) }
    val failedAttempt = (state as? ConnectState.Failed)?.attempt
    LaunchedEffect(failedAttempt) {
        if (failedAttempt != null) {
            shake.snapTo(24f)
            shake.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 900f))
        }
    }
    val ok = LocalSkaldColors.current.success
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = state.takeIf { it is ConnectState.Failed || it is ConnectState.Connected },
        transitionSpec = {
            (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.9f)) togetherWith
                fadeOut(motion.fastEffectsSpec())
        },
        modifier = modifier.graphicsLayer { translationX = shake.value },
        label = "status",
    ) { s ->
        when (s) {
            is ConnectState.Failed -> StatusRow(Icons.Rounded.ErrorOutline, s.message, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            is ConnectState.Connected -> StatusRow(Icons.Rounded.CheckCircle, "Connected · ${s.summary}", MaterialTheme.colorScheme.surfaceContainerHigh, ok)
            else -> Spacer(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun StatusRow(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, container: Color, content: Color) {
    Surface(color = container, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
            Icon(icon, contentDescription = null, tint = content)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = if (content == MaterialTheme.colorScheme.onErrorContainer) content else MaterialTheme.colorScheme.onSurface)
        }
    }
}
