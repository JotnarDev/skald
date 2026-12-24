package dev.jotnar.skald.ui.welcome

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.ui.components.SkaldLogo
import dev.jotnar.skald.ui.components.entrance
import dev.jotnar.skald.ui.components.rise
import dev.jotnar.skald.ui.setup.PillButton
import dev.jotnar.skald.ui.setup.SetupBody
import dev.jotnar.skald.ui.setup.morphCorner
import dev.jotnar.skald.ui.setup.pillLabel
import dev.jotnar.skald.ui.setup.pressScale
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import dev.jotnar.skald.ui.theme.LocalSkaldColors

/**
 * Primer inicio (lienzo "Welcome", aprobado). Paso 1: el logo entra con el resorte lento, la página
 * se separa del play y suben el nombre, la frase y el botón. Paso 2: "What do you listen to?" con las
 * fuentes entrando una tras otra. [onDone] recibe las fuentes elegidas.
 */
@Composable
fun WelcomeScreen(onDone: (Sources) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Cada "Replay intro" vuelve a montar la intro para que se repita la animación entera.
    var replays by rememberSaveable { mutableIntStateOf(0) }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = step to replays,
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f)) togetherWith
                    (fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 1.04f))
            },
            label = "welcome",
        ) { (s, _) ->
            if (s == 0) Intro(onStart = { step = 1 })
            else SourcePicker(onReplay = { step = 0; replays++ }, onDone = onDone)
        }
    }
}

@Composable
private fun Intro(onStart: () -> Unit) {
    val m = MaterialTheme.motionScheme
    val c = MaterialTheme.colorScheme
    // Tiempos del lienzo: logo 0 ms, página 300, nombre 1100, frase 1450, botón 1900.
    val logo = entrance(0, m.slowSpatialSpec())
    val peel = entrance(300, m.slowSpatialSpec())
    val name = entrance(1100, m.defaultSpatialSpec())
    val line = entrance(1450, m.defaultSpatialSpec())
    val button = entrance(1900, m.defaultSpatialSpec())
    val px = with(LocalDensity.current) { 16.dp.toPx() }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(start = 32.dp, end = 32.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SkaldLogo(
            Modifier.size(220.dp).graphicsLayer {
                scaleX = 0.2f + 0.8f * logo.value; scaleY = scaleX
                alpha = logo.value.coerceIn(0f, 1f)
            },
            pageShift = 10f * (1f - peel.value),
        )
        Text(
            "Skald",
            style = TextStyle(fontFamily = GoogleSansRounded, fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight(650), letterSpacing = (-1).sp),
            modifier = Modifier.padding(top = 28.dp).rise(name.value, px),
        )
        Text(
            str(R.string.your_music_audiobooks_and_podcasts_streamed),
            style = TextStyle(fontFamily = GoogleSans, fontSize = 17.sp, lineHeight = 25.sp),
            color = c.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).rise(line.value, px),
        )
        PillButton(
            onClick = onStart, accent = c.primary, onAccent = c.onPrimary,
            modifier = Modifier.padding(top = 56.dp).rise(button.value, px),
        ) {
            Text(str(R.string.get_started), style = pillLabel(17), modifier = Modifier.padding(start = 16.dp, end = 8.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.padding(end = 16.dp))
        }
    }
}

@Composable
private fun SourcePicker(onReplay: () -> Unit, onDone: (Sources) -> Unit) {
    var sources by rememberSaveable(stateSaver = SourcesSaver) { mutableStateOf(Sources()) }
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    // Tiempos del lienzo: logo 0, título 80, texto 160, opciones 300/420/540, Continue 760, Replay 860.
    val logo = entrance(0, m.slowSpatialSpec())
    val head = entrance(80, m.defaultSpatialSpec())
    val text = entrance(160, m.defaultSpatialSpec())
    val items = listOf(entrance(300, m.defaultSpatialSpec()), entrance(420, m.defaultSpatialSpec()), entrance(540, m.defaultSpatialSpec()))
    val cta = entrance(760, m.defaultSpatialSpec())
    val replay = entrance(860, m.defaultSpatialSpec())
    val c = MaterialTheme.colorScheme
    val extra = LocalSkaldColors.current

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 12.dp)) {
        SkaldLogo(Modifier.size(72.dp).graphicsLayer {
            scaleX = 0.2f + 0.8f * logo.value; scaleY = scaleX
            alpha = logo.value.coerceIn(0f, 1f)
        })
        Text(
            str(R.string.what_do_you_listen_to),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 20.dp).rise(head.value, px),
        )
        Text(
            str(R.string.pick_one_or_more_sources_you),
            style = SetupBody,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp).rise(text.value, px),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SourceOption(
                Icons.Outlined.Dns, c.primaryContainer, c.onPrimaryContainer,
                str(R.string.music_server), str(R.string.navidrome_gonic_airsonic_or_any_subsonic_2),
                sources.server, top = 24.dp, bottom = 6.dp, Modifier.rise(items[0].value, px),
            ) { sources = sources.copy(server = it) }
            SourceOption(
                Icons.Outlined.Smartphone, extra.phoneContainer, extra.onPhoneContainer,
                str(R.string.music_on_this_phone), str(R.string.songs_stored_on_your_phone),
                sources.local, top = 6.dp, bottom = 6.dp, Modifier.rise(items[1].value, px),
            ) { sources = sources.copy(local = it) }
            SourceOption(
                Icons.Outlined.AutoStories, c.tertiaryContainer, c.onTertiaryContainer,
                "Audiobookshelf", str(R.string.audiobooks_and_podcasts),
                sources.audiobookshelf, top = 6.dp, bottom = 24.dp, Modifier.rise(items[2].value, px),
            ) { sources = sources.copy(audiobookshelf = it) }
        }
        Spacer(Modifier.weight(1f))
        PillButton(
            onClick = { onDone(sources) }, accent = c.primary, onAccent = c.onPrimary, enabled = sources.any,
            modifier = Modifier.fillMaxWidth().rise(cta.value, px),
        ) { Text(str(R.string.continue_label), style = pillLabel(17)) }
        PillButton(
            onClick = onReplay, accent = Color.Transparent, onAccent = c.primary, height = 48.dp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).rise(replay.value, px),
        ) { Text(str(R.string.replay_intro), style = pillLabel(15, 550)) }
    }
}

/**
 * Una fuente: tarjeta agrupada (esquinas grandes fuera, pequeñas entre tarjetas) que al pulsar se
 * encoge y redondea las esquinas pequeñas; la casilla cambia con un pequeño rebote.
 */
@Composable
private fun SourceOption(
    icon: ImageVector, container: Color, onContainer: Color,
    title: String, subtitle: String, checked: Boolean,
    top: Dp, bottom: Dp, modifier: Modifier, onChange: (Boolean) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by pressScale(source)
    val t = morphCorner(top, pressed)
    val b = morphCorner(bottom, pressed)
    val box by animateColorAsState(if (checked) c.primary else c.outline, m.defaultEffectsSpec(), label = "check")
    Surface(
        shape = RoundedCornerShape(t, t, b, b),
        color = c.surfaceContainer,
        modifier = modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .toggleable(value = checked, role = Role.Checkbox, interactionSource = source, indication = androidx.compose.material3.ripple(), onValueChange = onChange),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(container, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = onContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title, fontFamily = GoogleSans, fontSize = 16.sp, fontWeight = FontWeight(550))
                Text(subtitle, fontFamily = GoogleSans, fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant)
            }
            AnimatedContent(
                checked,
                transitionSpec = { scaleIn(m.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(m.fastEffectsSpec()) togetherWith fadeOut(m.fastEffectsSpec()) },
                label = "box",
            ) { on ->
                Icon(if (on) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, contentDescription = null, tint = box)
            }
        }
    }
}

private val SourcesSaver = androidx.compose.runtime.saveable.Saver<Sources, List<Boolean>>(
    save = { listOf(it.server, it.local, it.audiobookshelf) },
    restore = { Sources(it[0], it[1], it[2]) },
)
