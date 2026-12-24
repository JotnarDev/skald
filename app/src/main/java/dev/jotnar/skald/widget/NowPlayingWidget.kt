package dev.jotnar.skald.widget

import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.jotnar.skald.MainActivity
import dev.jotnar.skald.R
import dev.jotnar.skald.playback.PlaybackService

class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NowPlayingWidget()
}

/**
 * Widget "Now playing": portada, título y controles. Tres tamaños: botón (pequeño), barra
 * (4×1) y tarjeta (4×2 o más). Para libros y podcasts los botones son −10 s / +30 s.
 */
class NowPlayingWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, BAR, CARD))

    companion object {
        private val SMALL = DpSize(110.dp, 50.dp)
        private val BAR = DpSize(250.dp, 50.dp)
        private val CARD = DpSize(250.dp, 150.dp)
        const val EXTRA_OPEN_PLAYER = "skald.open.player"
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Un widget recién puesto: se rellena con lo último que sonó.
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, id) { p ->
            if (p[WidgetState.TITLE] != null) p else {
                val s = WidgetState.load(context)
                p.toMutablePreferences().apply {
                    this[WidgetState.TITLE] = s.title; this[WidgetState.SUBTITLE] = s.subtitle
                    this[WidgetState.PLAYING] = false; this[WidgetState.SPOKEN] = s.spoken; this[WidgetState.COVER] = s.coverVersion
                }
            }
        }
        provideContent { GlanceTheme { Content(WidgetState.fromPrefs(currentState<Preferences>())) } }
    }

    @Composable
    private fun Content(s: NowPlaying) {
        val context = LocalContext.current
        val size = LocalSize.current
        val cover = remember(s.coverVersion) {
            if (s.coverVersion == 0L) null else suspendRunCatching { BitmapFactory.decodeFile(WidgetState.coverFile(context).path) }.getOrNull()
        }
        val open = actionStartActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_PLAYER, !s.empty)
        )
        val root = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(24.dp).clickable(open)
        when {
            size.height >= CARD.height -> Column(root.padding(16.dp)) {
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    Cover(cover, 88)
                    Spacer(GlanceModifier.width(14.dp))
                    Titles(s, big = true, modifier = GlanceModifier.defaultWeight())
                }
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                    Controls(s, gap = 22)
                }
            }
            size.width >= BAR.width -> Row(root.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(cover, 48) // Glance da el tamaño mínimo del grupo, no el real: tamaño fijo
                Spacer(GlanceModifier.width(12.dp))
                Titles(s, big = false, modifier = GlanceModifier.defaultWeight())
                Controls(s, gap = 4)
            }
            else -> Row(root.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(cover, 48)
                Spacer(GlanceModifier.defaultWeight())
                PlayButton(s)
            }
        }
    }

    @Composable
    private fun Cover(bitmap: android.graphics.Bitmap?, sizeDp: Int) {
        val m = GlanceModifier.size(sizeDp.dp).cornerRadius((sizeDp / 4).dp)
        if (bitmap != null) Image(ImageProvider(bitmap), contentDescription = null, modifier = m, contentScale = ContentScale.Crop)
        else Box(m.background(GlanceTheme.colors.secondaryContainer), contentAlignment = Alignment.Center) {
            Image(ImageProvider(R.drawable.ic_stat_player), contentDescription = null, modifier = GlanceModifier.size((sizeDp / 2).dp),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer))
        }
    }

    @Composable
    private fun Titles(s: NowPlaying, big: Boolean, modifier: GlanceModifier) {
        Column(modifier) {
            Text(
                if (s.empty) "Skald" else s.title, maxLines = if (big) 2 else 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = if (big) 17.sp else 15.sp, fontWeight = FontWeight.Medium),
            )
            Text(
                if (s.empty) str(R.string.tap_to_resume) else s.subtitle, maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = if (big) 14.sp else 13.sp),
            )
        }
    }

    @Composable
    private fun Controls(s: NowPlaying, gap: Int) {
        if (s.spoken) IconAction(R.drawable.ic_w_back, str(R.string.back_10_seconds), key(KeyEvent.KEYCODE_MEDIA_REWIND))
        else IconAction(R.drawable.ic_w_prev, str(R.string.previous), key(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        Spacer(GlanceModifier.width(gap.dp))
        PlayButton(s)
        Spacer(GlanceModifier.width(gap.dp))
        if (s.spoken) IconAction(R.drawable.ic_w_forward, str(R.string.forward_30_seconds), key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
        else IconAction(R.drawable.ic_w_next, str(R.string.next), key(KeyEvent.KEYCODE_MEDIA_NEXT))
    }

    @Composable
    private fun PlayButton(s: NowPlaying) {
        Box(
            GlanceModifier.size(48.dp).cornerRadius(16.dp).background(GlanceTheme.colors.primary)
                .clickable(key(if (s.playing) KeyEvent.KEYCODE_MEDIA_PAUSE else KeyEvent.KEYCODE_MEDIA_PLAY, foreground = !s.playing))
                .semantics { contentDescription = if (s.playing) str(R.string.pause) else str(R.string.play) },
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(if (s.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play), contentDescription = null,
                modifier = GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary))
        }
    }

    @Composable
    private fun IconAction(icon: Int, label: String, action: Action) {
        Box(GlanceModifier.size(44.dp).cornerRadius(22.dp).clickable(action).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
            Image(ImageProvider(icon), contentDescription = null, modifier = GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface))
        }
    }

    /** Botón multimedia hacia el servicio (igual que los del Bluetooth); ▶ puede arrancarlo y reanudar. */
    @Composable
    private fun key(code: Int, foreground: Boolean = false): Action {
        val context = LocalContext.current
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, PlaybackService::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
        return actionStartService(intent, isForegroundService = foreground)
    }
}
