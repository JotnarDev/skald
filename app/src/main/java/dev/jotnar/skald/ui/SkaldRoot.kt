package dev.jotnar.skald.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.ui.main.MainShell
import dev.jotnar.skald.ui.main.SettingsScreen
import dev.jotnar.skald.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object WelcomeKey : NavKey
@Serializable data object MainKey : NavKey
@Serializable data object SettingsKey : NavKey

/** Navegación de nivel superior (Navigation 3): bienvenida → estructura principal → ajustes. */
@Composable
fun SkaldRoot(graph: AppGraph, onboarded: Boolean) {
    val backStack = rememberNavBackStack(if (onboarded) MainKey else WelcomeKey)
    val scope = rememberCoroutineScope()
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        entryProvider = entryProvider {
            entry<WelcomeKey> {
                WelcomeScreen(onDone = { chosen ->
                    scope.launch { graph.settings.completeOnboarding(chosen) }
                    backStack.clear(); backStack.add(MainKey)
                })
            }
            entry<MainKey> { MainShell(onOpenSettings = { backStack.add(SettingsKey) }) }
            entry<SettingsKey> {
                SettingsScreen(
                    sources = sources,
                    onBack = { backStack.removeAt(backStack.lastIndex) },
                    onReplayWelcome = {
                        scope.launch { graph.settings.resetOnboarding() }
                        backStack.clear(); backStack.add(WelcomeKey)
                    },
                )
            }
        },
    )
}
