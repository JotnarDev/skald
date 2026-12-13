package dev.jotnar.skald

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.ui.SkaldRoot
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.components.LocalDownloads
import dev.jotnar.skald.ui.player.PlayerConnection
import dev.jotnar.skald.ui.theme.SkaldTheme

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection
    /** Sube cada vez que el widget pide abrir el reproductor. */
    private var openPlayer by androidx.compose.runtime.mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as SkaldApplication).graph
        player = PlayerConnection(this)
        handleVoice(intent)
        handleWidget(intent)
        var ready = false
        // El splash del sistema se queda hasta saber si es el primer inicio (lectura de DataStore, milisegundos).
        splash.setKeepOnScreenCondition { !ready }
        setContent {
            val wallpaper by graph.settings.wallpaperColors.collectAsStateWithLifecycle(initialValue = false)
            val coverColors by graph.settings.coverColors.collectAsStateWithLifecycle(initialValue = true)
            val music by graph.settings.music.collectAsStateWithLifecycle(initialValue = null)
            SkaldTheme(wallpaper = wallpaper, coverColors = coverColors, pureBlack = music?.pureBlack == true) {
                val onboarded by graph.settings.onboarded.collectAsStateWithLifecycle(initialValue = null)
                LaunchedEffect(onboarded) { if (onboarded != null) ready = true }
                CompositionLocalProvider(LocalPlayer provides player, LocalDownloads provides graph.downloads, dev.jotnar.skald.ui.playlists.LocalMusic provides graph.music) {
                    onboarded?.let { dev.jotnar.skald.ui.components.ProvideWindowLayout { SkaldRoot(graph, onboarded = it, openPlayer = openPlayer) } }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleVoice(intent); handleWidget(intent) }

    private fun handleWidget(intent: Intent?) {
        if (intent?.getBooleanExtra(dev.jotnar.skald.widget.NowPlayingWidget.EXTRA_OPEN_PLAYER, false) == true) {
            openPlayer++
            intent.removeExtra(dev.jotnar.skald.widget.NowPlayingWidget.EXTRA_OPEN_PLAYER)
        }
    }

    private fun handleVoice(intent: Intent?) {
        if (intent?.action == MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            player.playFromSearch(intent.getStringExtra(SearchManager.QUERY).orEmpty())
            intent.action = null
        }
    }

    override fun onStart() { super.onStart(); player.connect() }
    override fun onStop() { player.release(); super.onStop() }
}
