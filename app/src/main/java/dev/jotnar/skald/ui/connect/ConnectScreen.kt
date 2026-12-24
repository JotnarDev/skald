package dev.jotnar.skald.ui.connect

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width

import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material.icons.outlined.Home
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.settings.AbsShow
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.setup.KeystoreNote
import dev.jotnar.skald.ui.setup.PillButton
import dev.jotnar.skald.ui.setup.SetupBody
import dev.jotnar.skald.ui.setup.SetupHeader
import dev.jotnar.skald.ui.setup.StepIcon
import dev.jotnar.skald.ui.setup.pillLabel
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.LocalSkaldColors
import dev.jotnar.skald.ui.theme.SkaldShapes
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * Conectar un servidor de música (Subsonic) o Audiobookshelf (lienzo "Connect music server" y
 * "Connect Audiobookshelf", aprobados). Índigo para la música y ámbar para Audiobookshelf. Todo entra
 * escalonado (60 ms); "Test" se transforma en el indicador de carga y luego en una marca; un error
 * sacude la tarjeta de estado. [step]/[total] = paso de la configuración inicial (0 fuera de ella).
 * [absShow] solo para Audiobookshelf: qué bibliotecas mostrar.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConnectScreen(
    vm: ConnectViewModel,
    onBack: (() -> Unit)?,
    step: Int,
    total: Int,
    absShow: AbsShow?,
    onAbsShow: (AbsShow) -> Unit,
    onDone: () -> Unit,
) {
    val music = vm.kind == ServerKind.Music
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val accent = if (music) c.primary else c.tertiary
    val onAccent = if (music) c.onPrimary else c.onTertiary
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    val focus = LocalFocusManager.current
    val parts = List(9) { entrance(80L + it * 60L, m.defaultSpatialSpec()) }
    var showSecret by rememberSaveable { mutableStateOf(false) }
    val state = vm.state
    val working = state is ConnectState.Working
    val proceed = { focus.clearFocus(); vm.proceed(onDone) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent, focusedLabelColor = accent, cursorColor = accent,
        unfocusedBorderColor = c.outline, unfocusedLabelColor = c.onSurfaceVariant,
    )

    // En la tele el teclado ocupa la pantalla: hacerle hueco sube y baja el formulario sin parar (temblor).
    val tv = dev.jotnar.skald.ui.components.LocalLayout.current.tv
    androidx.compose.runtime.CompositionLocalProvider(LocalTvKeyboard provides tv) {
    Surface(color = c.background, modifier = Modifier.fillMaxSize()) {
        val intro: @Composable ColumnScope.() -> Unit = {
                SetupHeader(onBack, step, total, accent)
                if (total == 0) Spacer(Modifier.height(20.dp))
                StepIcon(
                    if (music) Icons.Outlined.LibraryMusic else Icons.Outlined.AutoStories,
                    if (music) c.primaryContainer else c.tertiaryContainer,
                    if (music) c.onPrimaryContainer else c.onTertiaryContainer,
                )
                Text(
                    if (music) str(R.string.connect_a_music_server) else str(R.string.connect_audiobookshelf),
                    style = MaterialTheme.typography.headlineLarge,
                    modifier = Modifier.padding(top = 20.dp).rise(parts[0].value, px),
                )
                Text(
                    if (music) str(R.string.navidrome_gonic_airsonic_or_any_subsonic)
                    else str(R.string.audiobooks_and_podcasts_with_your_progress),
                    style = SetupBody,
                    color = c.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).rise(parts[1].value, px),
                )

        }
        val fields: @Composable ColumnScope.() -> Unit = {
                val port = if (music) 4533 else 13378
                AddressField(
                    value = vm.url, onChange = { vm.url = it; vm.edited() },
                    label = str(R.string.home_address), placeholder = "http://192.168.1.10:$port", icon = Icons.Outlined.Home,
                    probe = vm.homeProbe, enabled = !working, colors = fieldColors,
                    modifier = Modifier.padding(top = 20.dp).rise(parts[2].value, px),
                )
                AddressField(
                    value = vm.away, onChange = { vm.away = it; vm.edited() },
                    label = str(R.string.away_address_optional), placeholder = "http://100.64.0.1:$port", icon = Icons.Outlined.VpnLock,
                    probe = vm.awayProbe, enabled = !working, colors = fieldColors,
                    modifier = Modifier.padding(top = 20.dp).rise(parts[2].value, px),
                )
                if (music) {
                    MethodToggle(
                        apiKey = vm.useApiKey, enabled = !working,
                        onChange = { vm.useApiKey = it; vm.edited() },
                        modifier = Modifier.padding(top = 20.dp).rise(parts[3].value, px),
                    )
                }
                AnimatedVisibility(
                    visible = !vm.useApiKey,
                    enter = expandVertically(m.defaultSpatialSpec()) + fadeIn(m.defaultEffectsSpec()),
                    exit = shrinkVertically(m.fastSpatialSpec()) + fadeOut(m.fastEffectsSpec()),
                ) {
                    OutlinedTextField(
                        value = vm.username,
                        onValueChange = { vm.username = it; vm.edited() },
                        label = { Text(str(R.string.username)) },
                        singleLine = true,
                        enabled = !working,
                        shape = SkaldShapes.field,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(showKeyboardOnFocus = !LocalTvKeyboard.current, imeAction = ImeAction.Next, autoCorrectEnabled = false),
                        modifier = Modifier.fillMaxWidth().padding(top = 20.dp).rise(parts[4].value, px)
                            .semantics { contentType = ContentType.Username },
                    )
                }
                // Borrar el secreto al conectar no cuenta como edición (si no, se perdería el "Connected").
                LaunchedEffect(vm) { snapshotFlow { vm.secret.text.toString() }.drop(1).filter { it.isNotEmpty() }.collect { vm.edited() } }
                OutlinedSecureTextField(
                    state = vm.secret,
                    label = { Text(if (vm.useApiKey) str(R.string.api_key) else str(R.string.password)) },
                    enabled = !working,
                    shape = SkaldShapes.field,
                    colors = fieldColors,
                    textObfuscationMode = if (showSecret) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showSecret) str(R.string.hide) else str(R.string.show),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(showKeyboardOnFocus = !LocalTvKeyboard.current, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                    onKeyboardAction = { if (vm.canContinue) proceed() },
                    modifier = Modifier.fillMaxWidth().padding(top = 20.dp).rise(parts[5].value, px)
                        .semantics { contentType = ContentType.Password },
                )
                AnimatedVisibility(
                vm.editing && vm.secret.text.isEmpty() && state !is ConnectState.Connected,
                modifier = Modifier.rise(parts[6].value, px),
            ) {
                    Text(
                        str(if (vm.useApiKey) R.string.saved_key_hidden else R.string.saved_password_hidden),
                        fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp,
                        color = c.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                    )
                }

                StatusCard(state, Modifier.padding(top = 20.dp))

                if (!music && absShow != null) {
                    LibrariesCard(absShow, accent, onAbsShow, Modifier.padding(top = 20.dp).rise(parts[6].value, px))
                }
                Spacer(Modifier.height(20.dp))
        }
        val footer: @Composable ColumnScope.() -> Unit = {
                KeystoreNote(Modifier.rise(parts[7].value, px))
                Row(Modifier.rise(parts[8].value, px), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(
                        onClick = { focus.clearFocus(); vm.test() }, accent = accent, onAccent = onAccent, outlined = true,
                        enabled = vm.canSubmit || state is ConnectState.Connected || (working && !vm.proceeding),
                        modifier = Modifier.weight(1f),
                    ) { color ->
                        val shown = when {
                            working && !vm.proceeding -> 1
                            state is ConnectState.Connected -> 2
                            else -> 0
                        }
                        ButtonMorph(shown, str(R.string.test), 550, color)
                    }
                    PillButton(
                        onClick = proceed, accent = accent, onAccent = onAccent,
                        enabled = vm.canContinue || (working && vm.proceeding),
                        modifier = Modifier.weight(2f),
                    ) { color ->
                        val shown = when {
                            working && vm.proceeding -> 1
                            vm.proceeding && state is ConnectState.Connected -> 2
                            else -> 0
                        }
                        ButtonMorph(shown, if (total > 0) str(R.string.continue_label) else str(R.string.save), 600, color)
                    }
                }
        }
        // Tele (tablero TV · Connect server): explicación a la izquierda y los campos a la derecha; el
        // teclado de la tele solo sale al pulsar OK en un campo, y el formulario no se mueve.
        if (tv) Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 24.dp)) {
            Column(Modifier.width(330.dp).verticalScroll(rememberScrollState())) { intro() }
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 40.dp).verticalScroll(rememberScrollState())) {
                fields()
                footer()
            }
        } else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
                intro()
                fields()
            }

            // Pie fijo: nota del cifrado y botones (suben con el teclado).
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) { footer() }
        }
    }

    }
    if (state is ConnectState.ConfirmCleartext) {
        AlertDialog(
            onDismissRequest = vm::dismissCleartext,
            icon = { Icon(Icons.Rounded.ErrorOutline, contentDescription = null) },
            title = { Text(str(R.string.unencrypted_connection)) },
            text = {
                Text(
                    str(R.string.is_not_on_your_local_network, state.host) +
                        str(R.string.your_password_and_music_would_travel)
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmCleartext) { Text(str(R.string.connect_anyway)) } },
            dismissButton = { TextButton(onClick = vm::dismissCleartext) { Text(str(R.string.cancel)) } },
        )
    }
}

/**
 * Una dirección del servidor: icono (casa o VPN) y, a la derecha, si responde y cuánto tarda. Se
 * prueba sola al dejar de escribir.
 */
@Composable
private fun AddressField(
    value: String, onChange: (String) -> Unit, label: String, placeholder: String, icon: ImageVector,
    probe: dev.jotnar.skald.core.net.Probe?, enabled: Boolean, colors: androidx.compose.material3.TextFieldColors, modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val ok = LocalSkaldColors.current.success
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) }, placeholder = { Text(placeholder) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = {
            AnimatedContent(probe, transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.8f)) togetherWith fadeOut() }, label = "probe") { p ->
                when {
                    p == null -> Spacer(Modifier.width(1.dp))
                    p.ok -> Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = str(R.string.reachable), tint = ok, modifier = Modifier.size(18.dp))
                        Text("${p.ms} ms", fontFamily = GoogleSans, fontSize = 12.sp, color = ok, modifier = Modifier.padding(start = 4.dp))
                    }
                    else -> Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = c.outline, modifier = Modifier.size(18.dp))
                        Text(str(R.string.no_reply), fontFamily = GoogleSans, fontSize = 12.sp, color = c.outline, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        },
        singleLine = true, enabled = enabled, shape = SkaldShapes.field, colors = colors,
        keyboardOptions = KeyboardOptions(showKeyboardOnFocus = !LocalTvKeyboard.current, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next, autoCorrectEnabled = false),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Texto → indicador de carga → marca (Motion: "Connect / test server", resorte rápido). */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ButtonMorph(shown: Int, label: String, weight: Int, color: Color) {
    val m = MaterialTheme.motionScheme
    AnimatedContent(
        shown,
        transitionSpec = { (scaleIn(m.fastSpatialSpec(), initialScale = 0.5f) + fadeIn(m.fastEffectsSpec())) togetherWith fadeOut(m.fastEffectsSpec()) },
        contentAlignment = Alignment.Center,
        label = "morph",
    ) { s ->
        when (s) {
            1 -> LoadingIndicator(Modifier.size(32.dp), color = color)
            2 -> Icon(Icons.Rounded.Done, contentDescription = str(R.string.connected), tint = color)
            else -> Text(label, style = pillLabel(16, weight), maxLines = 1)
        }
    }
}

/** "Username & password" / "API key": la píldora seleccionada se desliza con el resorte rápido. */
@Composable
private fun MethodToggle(apiKey: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).background(c.surfaceContainer, RoundedCornerShape(22.dp)).padding(4.dp),
    ) {
        val half = (maxWidth - 4.dp) / 2
        val x by animateDpAsState(if (apiKey) half + 4.dp else 0.dp, m.fastSpatialSpec(), label = "seg")
        Box(Modifier.offset(x = x).width(half).fillMaxHeight().background(c.primary, RoundedCornerShape(18.dp)))
        Row(Modifier.fillMaxSize().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(str(R.string.username_password), str(R.string.api_key)).forEachIndexed { i, label ->
                val selected = apiKey == (i == 1)
                val color by animateColorAsState(if (selected) c.onPrimary else c.onSurfaceVariant, m.defaultEffectsSpec(), label = "segText")
                Box(
                    Modifier.weight(1f).fillMaxHeight().background(Color.Transparent, RoundedCornerShape(18.dp))
                        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onChange(i == 1) }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = color, fontFamily = GoogleSans, fontSize = 14.sp, fontWeight = FontWeight(if (selected) 650 else 550), maxLines = 1)
                }
            }
        }
    }
}

/** Bibliotecas de Audiobookshelf que se muestran; siempre queda al menos una. */
@Composable
private fun LibrariesCard(show: AbsShow, accent: Color, onChange: (AbsShow) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    Surface(color = c.surfaceContainer, shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Text(str(R.string.libraries_to_show), fontFamily = GoogleSans, fontSize = 13.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp))
            LibraryRow(str(R.string.audiobooks), Icons.Outlined.Headphones, show.books, accent, enabled = !show.books || show.podcasts) { onChange(show.copy(books = it)) }
            LibraryRow(str(R.string.podcasts), Icons.Outlined.Podcasts, show.podcasts, accent, enabled = !show.podcasts || show.books) { onChange(show.copy(podcasts = it)) }
        }
    }
}

@Composable
private fun LibraryRow(label: String, icon: ImageVector, checked: Boolean, accent: Color, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val tint by animateColorAsState(if (checked) accent else c.outline, m.defaultEffectsSpec(), label = "lib")
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AnimatedContent(
            checked,
            transitionSpec = { scaleIn(m.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(m.fastEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) },
            label = "libBox",
        ) { on -> Icon(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = tint) }
        Text(label, fontFamily = GoogleSans, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Icon(icon, contentDescription = null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp))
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
    val motion = MaterialTheme.motionScheme
    val c = MaterialTheme.colorScheme
    AnimatedVisibility(
        visible = state is ConnectState.Failed || state is ConnectState.Connected,
        enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.9f),
        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        modifier = modifier.graphicsLayer { translationX = shake.value },
    ) {
        // Mantiene el último estado visible mientras sale.
        var last by remember { mutableStateOf(state) }
        if (state is ConnectState.Failed || state is ConnectState.Connected) last = state
        AnimatedContent(
            last,
            transitionSpec = { (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.fastSpatialSpec(), initialScale = 0.9f)) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "status",
        ) { s ->
            when (s) {
                is ConnectState.Connected -> StatusRow(Icons.Rounded.CheckCircle, str(R.string.connected), s.summary, c.surfaceContainer, LocalSkaldColors.current.success, c.onSurface)
                is ConnectState.Failed -> StatusRow(Icons.Rounded.ErrorOutline, str(R.string.couldnt_connect), s.message, c.errorContainer, c.onErrorContainer, c.onErrorContainer)
                else -> Spacer(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: String, detail: String, container: Color, iconTint: Color, text: Color) {
    Surface(color = container, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = iconTint)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight(550), color = text)
                Text(detail, fontFamily = GoogleSans, fontSize = 14.sp, lineHeight = 20.sp, color = if (text == MaterialTheme.colorScheme.onSurface) MaterialTheme.colorScheme.onSurfaceVariant else text)
            }
        }
    }
}

/** En la tele, el teclado sale al pulsar OK en un campo, no al pasar por él con el mando. */
private val LocalTvKeyboard = androidx.compose.runtime.compositionLocalOf { false }
