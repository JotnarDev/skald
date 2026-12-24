package dev.jotnar.skald.ui.player

import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Public
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jotnar.skald.data.music.LOCAL
import dev.jotnar.skald.data.music.Lyrics
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.ui.components.Cover
import dev.jotnar.skald.ui.music.CenteredLoading
import dev.jotnar.skald.ui.music.formatDuration
import dev.jotnar.skald.ui.theme.CoverTheme
import dev.jotnar.skald.ui.theme.GoogleSans
import dev.jotnar.skald.ui.theme.GoogleSansRounded
import kotlinx.coroutines.launch

/** Tamaños de letra que alterna el botón "Text size". */
private val LYRIC_SIZES = listOf(0.85f, 1f, 1.2f)

/** Solo la letra (sin cabecera ni controles), para el panel del reproductor en tablet y tele. */
@Composable
fun LyricsPanel(
    repo: MusicRepository, online: Boolean, modifier: Modifier = Modifier,
    translations: dev.jotnar.skald.data.music.TranslationSource? = null, settings: dev.jotnar.skald.data.settings.SettingsStore? = null,
    /** false (reproductor de la tele): las líneas no se pueden elegir y el mando no se pierde en ellas. */
    interactive: Boolean = true,
) {
    val player = LocalPlayer.current
    val now = player.current ?: return
    val durationMs = player.durationMs
    val lyrics by produceState<Result<Lyrics?>?>(null, now.id, online) {
        value = suspendRunCatching { repo.lyrics(now.id, now.title, now.artist, now.album, durationMs, online) }
    }
    val tr = rememberTranslation(translations, settings, now.artist, now.album, now.title)
    Box(modifier) {
        val l = lyrics?.getOrNull()
        when (val r = lyrics) {
            null -> CenteredLoading()
            else -> if (l == null) Text(
                if (r.isFailure) str(R.string.couldnt_load_the_lyrics) else str(R.string.no_lyrics_for_this_song),
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center),
            ) else LyricLines(l, LYRIC_SIZES[0], translation = tr.shown, interactive = interactive)
        }
        // La letra vino de fuera: se dice de dónde.
        l?.source?.let { Text(str(R.string.from_3, it), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.TopEnd)) }
    }
}

@Composable
fun LyricLines(l: Lyrics, scaleText: Float, start: androidx.compose.ui.unit.Dp = 28.dp, translation: dev.jotnar.skald.data.music.Translation? = null, interactive: Boolean = true) {
    val player = LocalPlayer.current
    val c = MaterialTheme.colorScheme
    val m = MaterialTheme.motionScheme
    val pairing = remember(l, translation) { translation?.pair(l) }
    val position by player.rememberPosition(150)
    val current by remember(l) { derivedStateOf { if (!l.synced) -1 else l.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= position + 250 } } }
    val list = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // La línea actual se queda a un cuarto de la altura: se ven las dos anteriores y las siguientes.
        val lead = with(LocalDensity.current) { (maxHeight * 0.26f).roundToPx() }
        LaunchedEffect(current) { if (current >= 0) list.animateScrollToItem(current, -lead) }
        LazyColumn(state = list, contentPadding = PaddingValues(start = start, end = start, top = 28.dp, bottom = maxHeight * 0.7f), modifier = Modifier.fillMaxSize()) {
            itemsIndexed(l.lines) { i, line ->
                val active = l.synced && i == current
                val past = l.synced && current >= 0 && i < current
                val color by animateColorAsState(
                    when { active -> Color.White; past -> c.onSurfaceVariant.copy(alpha = 0.6f); else -> c.onSurfaceVariant },
                    m.defaultEffectsSpec(), label = "c",
                )
                // La línea actual pasa de 24 a 30 sp (el texto se recoloca, no se monta sobre las demás).
                val grow by animateFloatAsState(if (active) 1f else 0f, m.defaultSpatialSpec(), label = "s")
                val under = pairing?.under?.getOrNull(i)
                androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().then(if (interactive) Modifier.clickable(enabled = line.startMs != null) { line.startMs?.let(player::seekTo) } else Modifier).padding(bottom = 18.dp)) {
                    Text(
                        line.text.ifBlank { "♪" },
                        fontFamily = GoogleSansRounded,
                        fontSize = ((24 + 6 * grow) * scaleText).sp, lineHeight = ((32 + 6 * grow) * scaleText).sp,
                        fontWeight = FontWeight(if (active) 700 else 600),
                        color = color,
                    )
                    // Traducción de Music Tags: más pequeña y en el color secundario; con la línea activa se ilumina también.
                    if (under != null) {
                        val tColor by animateColorAsState(
                            when { active -> Color.White.copy(alpha = 0.78f); past -> c.onSurfaceVariant.copy(alpha = 0.45f); else -> c.onSurfaceVariant.copy(alpha = 0.8f) },
                            m.defaultEffectsSpec(), label = "t",
                        )
                        Text(
                            under, fontFamily = GoogleSansRounded,
                            fontSize = ((16 + 2 * grow) * scaleText).sp, lineHeight = ((22 + 2 * grow) * scaleText).sp,
                            fontWeight = FontWeight(if (active) 600 else 500), color = tColor,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
            // Sin pareja línea a línea (letra sin tiempos que no cuadra): la traducción entera, aparte.
            pairing?.block?.let { block ->
                item(key = "translation") {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                        Text("${translation?.language} translation", fontFamily = GoogleSans, fontSize = (14 * scaleText).sp, lineHeight = (18 * scaleText).sp,
                            fontWeight = FontWeight(650), color = c.primary)
                        Text(block, fontFamily = GoogleSansRounded, fontSize = (18 * scaleText).sp, lineHeight = (27 * scaleText).sp,
                            fontWeight = FontWeight(500), color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}


/** La traducción de lo que suena y si se enseña (interruptor "Show translation", recordado entre canciones). */
class TranslationState(val translation: dev.jotnar.skald.data.music.Translation?, val show: Boolean, val toggle: () -> Unit) {
    /** Hay traducción de verdad (no vacía ni en el mismo idioma): solo entonces aparece el botón. */
    val available: Boolean get() = translation?.usable == true
    /** Lo que se pasa a [LyricLines]. */
    val shown: dev.jotnar.skald.data.music.Translation? get() = translation?.takeIf { show && it.usable }
}

/** Lo guardado al instante y luego lo que diga Music Tags; si falla o no hay, la letra queda como siempre. */
@Composable
fun rememberTranslation(
    source: dev.jotnar.skald.data.music.TranslationSource?,
    settings: dev.jotnar.skald.data.settings.SettingsStore?,
    artist: String, album: String, title: String,
): TranslationState {
    val t by produceState<dev.jotnar.skald.data.music.Translation?>(null, source, artist, album, title) {
        value = null
        if (source == null) return@produceState
        value = source.cached(artist, album, title)
        source.fetch(artist, album, title)?.let { value = it }
    }
    val flow = remember(settings) { settings?.showTranslation ?: kotlinx.coroutines.flow.flowOf(true) }
    val show by flow.collectAsState(initial = true)
    val scope = rememberCoroutineScope()
    return TranslationState(t, show) { scope.launch { settings?.setShowTranslation(!show) } }
}
