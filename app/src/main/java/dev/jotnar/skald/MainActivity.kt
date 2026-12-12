package dev.jotnar.skald

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jotnar.skald.ui.SkaldRoot
import dev.jotnar.skald.ui.theme.SkaldTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as SkaldApplication).graph
        var ready = false
        // El splash del sistema se queda hasta saber si es el primer inicio (lectura de DataStore, milisegundos).
        splash.setKeepOnScreenCondition { !ready }
        setContent {
            SkaldTheme {
                val onboarded by graph.settings.onboarded.collectAsStateWithLifecycle(initialValue = null)
                LaunchedEffect(onboarded) { if (onboarded != null) ready = true }
                onboarded?.let { SkaldRoot(graph, onboarded = it) }
            }
        }
    }
}
