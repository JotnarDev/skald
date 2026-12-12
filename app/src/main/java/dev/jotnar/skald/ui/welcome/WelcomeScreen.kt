package dev.jotnar.skald.ui.welcome

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.ui.components.SkaldLogo
import kotlinx.coroutines.delay

/**
 * Primer inicio. Paso 1: el logo entra con un resorte lento y la página se separa del play; después
 * sube el nombre, la frase y el botón. Paso 2: "What do you listen to?" con las fuentes entrando una
 * tras otra. [onDone] recibe las fuentes elegidas.
 */
@Composable
fun WelcomeScreen(onDone: (Sources) -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (fadeIn(motion.defaultEffectsSpec()) +
                    scaleIn(motion.defaultSpatialSpec(), initialScale = 0.94f)) togetherWith
                    (fadeOut(motion.fastEffectsSpec()) +
                        scaleOut(motion.fastSpatialSpec(), targetScale = 1.04f))
            },
            label = "welcome",
        ) { s ->
            if (s == 0) Intro(onStart = { step = 1 }) else SourcePicker(onBack = { step = 0 }, onDone = onDone)
        }
    }
}

/** Valor 0→1 que arranca tras [delayMs] con el resorte [spec]. */
@Composable
private fun entrance(delayMs: Long, spec: FiniteAnimationSpec<Float>): Animatable<Float, *> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(delayMs); a.animateTo(1f, spec) }
    return a
}

/** Aparece subiendo 16 dp y con fundido, siguiendo [p] (0→1, puede pasarse de 1 por el rebote). */
private fun Modifier.rise(p: Float, px: Float) = graphicsLayer {
    alpha = p.coerceIn(0f, 1f)
    translationY = (1f - p) * px
}

@Composable
private fun Intro(onStart: () -> Unit) {
    val m = MaterialTheme.motionScheme
    val logo = entrance(0, m.slowSpatialSpec())
    val peel = entrance(300, m.slowSpatialSpec())
    val name = entrance(1100, m.defaultSpatialSpec())
    val line = entrance(1450, m.defaultSpatialSpec())
    val button = entrance(1900, m.defaultSpatialSpec())
    val px = with(LocalDensity.current) { 16.dp.toPx() }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 32.dp),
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
            style = MaterialTheme.typography.displayLarge,
            modifier = Modifier.padding(top = 28.dp).rise(name.value, px),
        )
        Text(
            "Your music, audiobooks and podcasts, streamed from your own server.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).rise(line.value, px),
        )
        Button(
            onClick = onStart,
            modifier = Modifier.padding(top = 56.dp).height(56.dp).rise(button.value, px),
            contentPadding = ButtonDefaults.contentPaddingFor(56.dp),
        ) {
            Text("Get started", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
        }
    }
}

@Composable
private fun SourcePicker(onBack: () -> Unit, onDone: (Sources) -> Unit) {
    var sources by rememberSaveable(stateSaver = SourcesSaver) { mutableStateOf(Sources()) }
    val m = MaterialTheme.motionScheme
    val px = with(LocalDensity.current) { 16.dp.toPx() }
    val head = entrance(80, m.defaultSpatialSpec())
    val text = entrance(160, m.defaultSpatialSpec())
    val items = listOf(entrance(300, m.defaultSpatialSpec()), entrance(420, m.defaultSpatialSpec()), entrance(540, m.defaultSpatialSpec()))
    val cta = entrance(760, m.defaultSpatialSpec())
    val c = MaterialTheme.colorScheme

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp).padding(top = 32.dp, bottom = 16.dp)) {
        SkaldLogo(Modifier.size(72.dp))
        Text(
            "What do you listen to?",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = 20.dp).rise(head.value, px),
        )
        Text(
            "Pick one or more sources. You can change this later in Settings.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp).rise(text.value, px),
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SourceOption(
                Icons.Rounded.Dns, c.primaryContainer, c.onPrimaryContainer,
                "Music server", "Navidrome, Gonic, Airsonic or any Subsonic server",
                sources.server, RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp), Modifier.rise(items[0].value, px),
            ) { sources = sources.copy(server = it) }
            SourceOption(
                Icons.Rounded.Smartphone, c.secondaryContainer, c.onSecondaryContainer,
                "Music on this phone", "Songs stored on your phone",
                sources.local, RoundedCornerShape(6.dp), Modifier.rise(items[1].value, px),
            ) { sources = sources.copy(local = it) }
            SourceOption(
                Icons.Rounded.AutoStories, c.tertiaryContainer, c.onTertiaryContainer,
                "Audiobookshelf", "Audiobooks and podcasts",
                sources.audiobookshelf, RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp), Modifier.rise(items[2].value, px),
            ) { sources = sources.copy(audiobookshelf = it) }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { onDone(sources) },
            enabled = sources.any,
            modifier = Modifier.fillMaxWidth().height(56.dp).rise(cta.value, px),
        ) { Text("Continue", style = MaterialTheme.typography.titleMedium) }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth().rise(cta.value, px)) { Text("Replay intro") }
    }
}

@Composable
private fun SourceOption(
    icon: ImageVector, container: Color, onContainer: Color,
    title: String, subtitle: String, checked: Boolean,
    shape: RoundedCornerShape, modifier: Modifier, onChange: (Boolean) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth().toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).background(container, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = onContainer) }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
            )
        }
    }
}

private val SourcesSaver = androidx.compose.runtime.saveable.Saver<Sources, List<Boolean>>(
    save = { listOf(it.server, it.local, it.audiobookshelf) },
    restore = { Sources(it[0], it[1], it[2]) },
)
