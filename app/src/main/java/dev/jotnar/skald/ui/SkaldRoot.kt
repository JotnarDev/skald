package dev.jotnar.skald.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import dev.jotnar.skald.AppGraph
import dev.jotnar.skald.data.settings.Sources
import dev.jotnar.skald.ui.connect.ConnectScreen
import dev.jotnar.skald.ui.connect.ConnectViewModel
import dev.jotnar.skald.ui.connect.ServerKind
import dev.jotnar.skald.ui.main.MainShell
import dev.jotnar.skald.ui.main.SettingsScreen
import dev.jotnar.skald.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object WelcomeKey : NavKey
@Serializable data object MainKey : NavKey
@Serializable data object SettingsKey : NavKey
/** [setup] = parte de la configuración inicial: muestra "Skip for now" y sigue al siguiente paso. */
@Serializable data class ConnectKey(val kind: ServerKind, val setup: Boolean) : NavKey

/** Navegación de nivel superior (Navigation 3). */
@Composable
fun SkaldRoot(graph: AppGraph, onboarded: Boolean) {
    val backStack = rememberNavBackStack(if (onboarded) MainKey else WelcomeKey)
    val scope = rememberCoroutineScope()
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())

    /** Siguiente paso de la configuración inicial después de [after] (null = recién salido de la bienvenida). */
    fun nextSetupStep(after: ServerKind?, chosen: Sources) {
        val next = when {
            after == null && chosen.server -> ConnectKey(ServerKind.Music, setup = true)
            after != ServerKind.Audiobookshelf && chosen.audiobookshelf -> ConnectKey(ServerKind.Audiobookshelf, setup = true)
            else -> MainKey
        }
        if (next == MainKey) backStack.resetTo(MainKey) else backStack.add(next)
    }

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        entryProvider = entryProvider {
            entry<WelcomeKey> {
                WelcomeScreen(onDone = { chosen ->
                    scope.launch { graph.settings.completeOnboarding(chosen) }
                    nextSetupStep(after = null, chosen)
                })
            }
            entry<MainKey> { MainShell(onOpenSettings = { backStack.add(SettingsKey) }) }
            entry<SettingsKey> {
                SettingsScreen(
                    graph = graph,
                    onBack = { backStack.removeAt(backStack.lastIndex) },
                    onConnectMusic = { backStack.add(ConnectKey(ServerKind.Music, setup = false)) },
                    onConnectAbs = { backStack.add(ConnectKey(ServerKind.Audiobookshelf, setup = false)) },
                    onReplayWelcome = {
                        scope.launch { graph.settings.resetOnboarding() }
                        backStack.resetTo(WelcomeKey)
                    },
                )
            }
            entry<ConnectKey> { key ->
                val vm = viewModel(key = key.kind.name) { ConnectViewModel(key.kind, graph.accountService, graph.accounts) }
                val finish: () -> Unit = {
                    if (key.setup) nextSetupStep(after = key.kind, sources)
                    else { backStack.removeAt(backStack.lastIndex) }
                }
                ConnectScreen(
                    vm = vm,
                    onBack = { backStack.removeAt(backStack.lastIndex) },
                    onSkip = if (key.setup) finish else null,
                    onDone = finish,
                )
            }
        },
    )
}

private fun NavBackStack<NavKey>.resetTo(key: NavKey) { clear(); add(key) }
