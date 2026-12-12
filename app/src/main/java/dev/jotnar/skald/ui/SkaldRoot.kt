package dev.jotnar.skald.ui

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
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
import dev.jotnar.skald.ui.music.AlbumScreen
import dev.jotnar.skald.ui.music.AlbumViewModel
import dev.jotnar.skald.ui.music.ArtistScreen
import dev.jotnar.skald.ui.music.ArtistViewModel
import dev.jotnar.skald.ui.music.LibraryViewModel
import dev.jotnar.skald.ui.music.MusicScreen
import dev.jotnar.skald.ui.player.LyricsScreen
import dev.jotnar.skald.ui.player.MiniPlayer
import dev.jotnar.skald.ui.player.NowPlayingScreen
import dev.jotnar.skald.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object WelcomeKey : NavKey
@Serializable data object MainKey : NavKey
@Serializable data object SettingsKey : NavKey
/** [setup] = parte de la configuración inicial: muestra "Skip for now" y sigue al siguiente paso. */
@Serializable data class ConnectKey(val kind: ServerKind, val setup: Boolean) : NavKey
@Serializable data class AlbumKey(val id: String) : NavKey
@Serializable data class ArtistKey(val id: String) : NavKey
@Serializable data object NowPlayingKey : NavKey
@Serializable data object LyricsKey : NavKey

/** Navegación de nivel superior (Navigation 3). */
@Composable
fun SkaldRoot(graph: AppGraph, onboarded: Boolean) {
    val backStack = rememberNavBackStack(if (onboarded) MainKey else WelcomeKey)
    val scope = rememberCoroutineScope()
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())
    val server by graph.music.server.collectAsStateWithLifecycle()
    val m = MaterialTheme.motionScheme
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }

    fun nextSetupStep(after: ServerKind?, chosen: Sources) {
        val next = when {
            after == null && chosen.server -> ConnectKey(ServerKind.Music, setup = true)
            after != ServerKind.Audiobookshelf && chosen.audiobookshelf -> ConnectKey(ServerKind.Audiobookshelf, setup = true)
            else -> MainKey
        }
        if (next == MainKey) backStack.resetTo(MainKey) else backStack.add(next)
    }

    fun open(key: NavKey) {
        // Desde el reproductor, ir a un álbum/artista cierra antes el reproductor.
        while (backStack.lastOrNull() is NowPlayingKey || backStack.lastOrNull() is LyricsKey) backStack.removeAt(backStack.lastIndex)
        backStack.add(key)
    }
    val mini: @Composable () -> Unit = { MiniPlayer(onOpen = { backStack.add(NowPlayingKey) }) }
    val slideUp = NavDisplay.transitionSpec {
        slideInVertically(m.defaultSpatialSpec<IntOffset>()) { it } togetherWith ExitTransition.KeepUntilTransitionsFinished
    } + NavDisplay.popTransitionSpec {
        fadeIn(tween(0)) togetherWith slideOutVertically(m.fastSpatialSpec<IntOffset>()) { it }
    }

    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        transitionSpec = {
            (slideInHorizontally(m.defaultSpatialSpec<IntOffset>()) { it / 3 } + fadeIn(m.defaultEffectsSpec())) togetherWith
                (slideOutHorizontally(m.defaultSpatialSpec<IntOffset>()) { -it / 6 } + fadeOut(m.fastEffectsSpec()))
        },
        popTransitionSpec = {
            (slideInHorizontally(m.defaultSpatialSpec<IntOffset>()) { -it / 6 } + fadeIn(m.defaultEffectsSpec())) togetherWith
                (slideOutHorizontally(m.defaultSpatialSpec<IntOffset>()) { it / 3 } + fadeOut(m.fastEffectsSpec()))
        },
        entryProvider = entryProvider {
            entry<WelcomeKey> {
                WelcomeScreen(onDone = { chosen ->
                    scope.launch { graph.settings.completeOnboarding(chosen) }
                    nextSetupStep(after = null, chosen)
                })
            }
            entry<MainKey> {
                val library = viewModel { LibraryViewModel(graph.music) }
                MainShell(
                    onOpenSettings = { backStack.add(SettingsKey) },
                    miniPlayer = mini,
                    music = { padding ->
                        MusicScreen(
                            vm = library,
                            serverConnected = server != null && sources.server,
                            localEnabled = sources.local,
                            onAlbum = { open(AlbumKey(it)) },
                            onArtist = { open(ArtistKey(it)) },
                            contentPadding = padding,
                        )
                    },
                )
            }
            entry<AlbumKey> { key ->
                val vm = viewModel(key = key.id) { AlbumViewModel(graph.music, key.id) }
                AlbumScreen(vm, onBack = back, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<ArtistKey> { key ->
                val vm = viewModel(key = key.id) { ArtistViewModel(graph.music, key.id) }
                ArtistScreen(vm, onBack = back, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<NowPlayingKey>(metadata = slideUp) {
                NowPlayingScreen(
                    onClose = back,
                    onLyrics = { backStack.add(LyricsKey) },
                    onArtist = { open(ArtistKey(it)) },
                    onAlbum = { open(AlbumKey(it)) },
                )
            }
            entry<LyricsKey>(metadata = slideUp) { LyricsScreen(graph.music, onClose = back) }
            entry<SettingsKey> {
                SettingsScreen(
                    graph = graph,
                    onBack = back,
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
                ConnectScreen(vm = vm, onBack = back, onSkip = if (key.setup) finish else null, onDone = finish)
            }
        },
    )
}

private fun NavBackStack<NavKey>.resetTo(key: NavKey) { clear(); add(key) }
