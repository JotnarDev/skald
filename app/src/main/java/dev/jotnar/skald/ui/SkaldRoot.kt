package dev.jotnar.skald.ui

import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.size
import dev.jotnar.skald.R
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Refresh
import dev.jotnar.skald.ui.setup.LocalSetupScreen
import dev.jotnar.skald.data.settings.LocalOptions
import dev.jotnar.skald.data.settings.AbsShow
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.luminance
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
import dev.jotnar.skald.ui.home.HomeScreen
import dev.jotnar.skald.ui.home.HomeSources
import dev.jotnar.skald.ui.home.HomeViewModel
import dev.jotnar.skald.ui.main.SettingsScreen
import dev.jotnar.skald.ui.music.AlbumScreen
import dev.jotnar.skald.ui.music.AlbumViewModel
import dev.jotnar.skald.ui.music.ArtistScreen
import dev.jotnar.skald.ui.music.ArtistViewModel
import dev.jotnar.skald.ui.music.LibraryViewModel
import dev.jotnar.skald.ui.music.MusicScreen
import dev.jotnar.skald.data.books.Chapter
import dev.jotnar.skald.ui.books.BookDetailScreen
import dev.jotnar.skald.ui.books.BookDetailViewModel
import dev.jotnar.skald.ui.books.BooksScreen
import dev.jotnar.skald.ui.books.BooksViewModel
import dev.jotnar.skald.ui.books.PodcastDetailScreen
import dev.jotnar.skald.ui.books.PodcastDetailViewModel
import dev.jotnar.skald.ui.books.PodcastsScreen
import dev.jotnar.skald.ui.books.PodcastsViewModel
import dev.jotnar.skald.ui.player.LocalPlayer
import dev.jotnar.skald.ui.player.QueueScreen
import dev.jotnar.skald.ui.search.SearchScreen
import dev.jotnar.skald.ui.downloads.DownloadsScreen
import dev.jotnar.skald.ui.downloads.DownloadsViewModel
import dev.jotnar.skald.ui.search.SearchViewModel
import dev.jotnar.skald.ui.player.SpokenPlayer
import androidx.compose.runtime.produceState
import dev.jotnar.skald.ui.player.MiniPlayer
import dev.jotnar.skald.ui.player.NowPlayingScreen
import dev.jotnar.skald.ui.welcome.WelcomeScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object WelcomeKey : NavKey
@Serializable data object MainKey : NavKey
@Serializable data object SettingsKey : NavKey
@Serializable data object HomeSectionsKey : NavKey
/** [setup] = parte de la configuración inicial: muestra "Skip for now" y sigue al siguiente paso. */
/** [step]/[total]: paso de la configuración inicial ("Step 1 of 2"); 0 fuera de ella. */
@Serializable data class ConnectKey(val kind: ServerKind, val setup: Boolean, val step: Int = 0, val total: Int = 0) : NavKey
/** Música del teléfono: paso de la configuración inicial ([setup]) o desde Ajustes. */
@Serializable data class LocalSetupKey(val setup: Boolean = true) : NavKey
@Serializable data class AlbumKey(val id: String) : NavKey
@Serializable data class ArtistKey(val id: String) : NavKey
@Serializable data object NowPlayingKey : NavKey
@Serializable data class BookKey(val id: String) : NavKey
@Serializable data class SeriesKey(val id: String) : NavKey
@Serializable data class PodcastKey(val id: String) : NavKey
@Serializable data object QueueKey : NavKey
@Serializable data object EqKey : NavKey
/** Teléfono: una parte de Ajustes (secciones separadas por comas). */
@Serializable data class SettingsSectionKey(val sections: String, val title: String) : NavKey
@Serializable data object DevicesKey : NavKey
@Serializable data object SearchKey : NavKey
@Serializable data object DownloadsKey : NavKey
@Serializable data class PlaylistKey(val id: String) : NavKey
@Serializable data class SmartListKey(val id: String) : NavKey
/** Un mix de Inicio: sus canciones se vuelven a calcular en su pantalla. */
@Serializable data class MixKey(val id: String, val title: String, val subtitle: String, val cover: String?) : NavKey
@Serializable data object ReplayKey : NavKey
@Serializable data object ReplayStoryKey : NavKey
/** Teléfono: una fila de la pestaña Música (Artists, Albums, Songs…). */
@Serializable data class MusicListKey(val section: String) : NavKey
@Serializable data class SmartEditKey(val list: dev.jotnar.skald.data.smart.SmartList, val isNew: Boolean) : NavKey

/** Navegación de nivel superior (Navigation 3). */
@Composable
fun SkaldRoot(graph: AppGraph, onboarded: Boolean, openPlayer: Int = 0) {
    val backStack = rememberNavBackStack(if (onboarded) MainKey else WelcomeKey)
    val scope = rememberCoroutineScope()
    val sources by graph.settings.sources.collectAsStateWithLifecycle(initialValue = Sources())
    val server by graph.music.server.collectAsStateWithLifecycle()
    val absLibrary by graph.books.library.collectAsStateWithLifecycle()
    val localOptions by graph.settings.localOptions.collectAsStateWithLifecycle(initialValue = LocalOptions())
    val absShow by graph.settings.absShow.collectAsStateWithLifecycle(initialValue = AbsShow())
    val player = LocalPlayer.current
    val back: () -> Unit = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val phone = dev.jotnar.skald.ui.rd.isPhone()
    // Tablet: el reproductor se abre en un panel a la derecha y lo de detrás sigue usable (como Voxtrona).
    val layout = dev.jotnar.skald.ui.components.LocalLayout.current
    // Solo con sitio para las dos cosas (tablet en horizontal); en vertical se abre a pantalla completa.
    val wide = layout.expanded && !layout.tv
    var sidePlayer by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val showPlayer: () -> Unit = { if (wide) sidePlayer = true else backStack.add(NowPlayingKey) }
    // Al girar: el panel pasa a pantalla completa y al revés.
    LaunchedEffect(wide) {
        if (!wide && sidePlayer) { sidePlayer = false; if (backStack.lastOrNull() !is NowPlayingKey) backStack.add(NowPlayingKey) }
        if (wide && backStack.lastOrNull() is NowPlayingKey) { backStack.removeAt(backStack.lastIndex); sidePlayer = true }
    }
    // Con una espera: al girar, lo que suena tarda un momento en volver y el panel no debe cerrarse.
    if (player.current == null && sidePlayer) LaunchedEffect(Unit) { kotlinx.coroutines.delay(1500); sidePlayer = false }

    // Configuración inicial: servidor de música → Audiobookshelf → música del teléfono → inicio.
    fun setupSteps(chosen: Sources): List<NavKey> {
        val connects = listOfNotNull(ServerKind.Music.takeIf { chosen.server }, ServerKind.Audiobookshelf.takeIf { chosen.audiobookshelf })
        return connects.mapIndexed { i, k -> ConnectKey(k, setup = true, step = i + 1, total = connects.size) } +
            listOfNotNull(LocalSetupKey().takeIf { chosen.local })
    }
    fun nextSetupStep(current: NavKey?, chosen: Sources) {
        val steps = setupSteps(chosen)
        val next = if (current == null) steps.firstOrNull() else steps.getOrNull(steps.indexOf(current) + 1)
        if (next == null) backStack.resetTo(MainKey) else backStack.add(next)
    }

    fun open(key: NavKey) {
        // Desde el reproductor, ir a un álbum/artista cierra antes el reproductor.
        while (backStack.lastOrNull().let { it is NowPlayingKey || it is QueueKey }) backStack.removeAt(backStack.lastIndex)
        backStack.add(key)
    }
    // Teléfono: barra plegada (pestaña actual, mini reproductor y buscar) en las pantallas de detalle.
    val toMain: () -> Unit = { while (backStack.size > 1 && backStack.last() !is MainKey) backStack.removeAt(backStack.lastIndex) }
    val detailBar: @Composable () -> Unit = {
        dev.jotnar.skald.ui.rd.RdDetailBar(dev.jotnar.skald.ui.rd.rdTab(tab), onNavigation = toMain,
            onSearch = { if (backStack.lastOrNull() !is SearchKey) open(SearchKey) }, onOpenPlayer = showPlayer)
    }
    val mini: @Composable () -> Unit = {
        if (phone) detailBar() else MiniPlayer(onOpen = showPlayer, onQueue = { backStack.add(QueueKey) })
    }
    // Tocar el widget abre el reproductor (si hay algo cargado y ya se pasó la bienvenida).
    LaunchedEffect(openPlayer) {
        if (openPlayer > 0 && backStack.lastOrNull() !is NowPlayingKey && backStack.firstOrNull() is MainKey) showPlayer()
    }
    // Hojas que suben (reproductor, cola, letra, capítulos); el resto se empuja de lado.
    val slideUp = NavDisplay.transitionSpec { sheetUp() } + NavDisplay.popTransitionSpec { sheetDown() } +
        NavDisplay.predictivePopTransitionSpec { _ -> sheetDown() }

    val playerCover by graph.settings.playerCover.collectAsStateWithLifecycle(dev.jotnar.skald.data.settings.PlayerCover.Fill)

    // Teléfono: toda la app toma los colores de lo que suena (lienzo §17).
    val baseDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    androidx.compose.runtime.CompositionLocalProvider(dev.jotnar.skald.ui.rd.LocalPlayerCover provides playerCover) {
    dev.jotnar.skald.ui.theme.CoverTheme(player.current?.cover.takeIf { phone }, dark = baseDark, style = com.materialkolor.PaletteStyle.TonalSpot) {
    androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).fillMaxHeight()) {
    // Con el panel abierto, la barra de abajo no repite el mini reproductor.
    androidx.compose.runtime.CompositionLocalProvider(dev.jotnar.skald.ui.rd.LocalSidePlayerOpen provides (wide && sidePlayer)) {
    @OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
    androidx.compose.animation.SharedTransitionLayout {
    androidx.compose.runtime.CompositionLocalProvider(dev.jotnar.skald.ui.components.LocalSharedScope provides this.takeIf { phone && !wide }) {
    NavDisplay(
        backStack = backStack,
        onBack = back,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator(), remember { depthDecorator() }),
        transitionSpec = { push() },
        popTransitionSpec = { pop() },
        predictivePopTransitionSpec = { _ -> pop() },
        entryProvider = entryProvider {
            entry<WelcomeKey> {
                WelcomeScreen(onDone = { chosen ->
                    scope.launch { graph.settings.completeOnboarding(chosen) }
                    nextSetupStep(current = null, chosen)
                })
            }
            entry<MainKey> {
                val library = viewModel { LibraryViewModel(graph.music) }
                val absConnected = absLibrary != null && sources.audiobookshelf
                // Audiobookshelf rechazó la sesión: aviso "Sign in again" encima de Inicio, Audiobooks y Podcasts.
                val signedOut by graph.books.signedOut.collectAsStateWithLifecycle()
                val signInAgain: @Composable (@Composable () -> Unit) -> Unit = { content ->
                    androidx.compose.foundation.layout.Column {
                        if (signedOut && absConnected) dev.jotnar.skald.ui.books.SignInAgainCard({ backStack.add(ConnectKey(ServerKind.Audiobookshelf, setup = false)) })
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { content() }
                    }
                }
                val offline by graph.cache.offline.collectAsStateWithLifecycle()
                val homeVm = viewModel(key = "home") { HomeViewModel(graph.music, graph.books, graph.history, graph.settings) }
                val booksVm = viewModel(key = "books" + (absLibrary?.account?.id ?: "")) { BooksViewModel(graph.books, graph.settings) }
                val podcastsVm = viewModel(key = "podcasts" + (absLibrary?.account?.id ?: "")) { PodcastsViewModel(graph.books, graph.settings) }
                val replayVm = viewModel(key = "replay") { dev.jotnar.skald.ui.rd.ReplayViewModel(graph.replay, graph.books, absConnected) }
                MainShell(
                    selectedTab = tab, onSelectTab = { tab = it },
                    tabActions = { tab ->
                        if (tab == 2 && absConnected) dev.jotnar.skald.ui.books.BookSortButton(booksVm)
                        if (tab == 3 && absConnected) androidx.compose.material3.IconButton(onClick = podcastsVm::refresh) {
                            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Refresh, contentDescription = str(R.string.refresh))
                        }
                    },
                    onOpenSettings = { backStack.add(SettingsKey) },
                    onDownloads = { backStack.add(DownloadsKey) },
                    onSearch = { backStack.add(SearchKey) },
                    offline = offline.isNotEmpty(),
                    showBooks = absShow.books,
                    showPodcasts = absShow.podcasts,
                    onOpenPlayer = showPlayer,
                    home = { padding, selectTab -> signInAgain {
                        val update by graph.updates.available.collectAsStateWithLifecycle(initialValue = null)
                        LaunchedEffect(Unit) { graph.updates.check() }
                        val dismissUpdate: () -> Unit = { update?.let { u -> scope.launch { graph.updates.dismiss(u) } } }
                        if (phone) {
                            val plays by graph.replay.plays.collectAsStateWithLifecycle()
                            val summary = remember(plays, replayVm.spoken) { replayVm.summary(plays, dev.jotnar.skald.data.replay.ReplayPeriod.Month) }
                            val homeLayout by graph.settings.homeLayout.collectAsStateWithLifecycle(dev.jotnar.skald.data.settings.HomeLayout())
                            dev.jotnar.skald.ui.rd.RdHome(
                                vm = homeVm,
                                sources = HomeSources(server = server != null && sources.server, local = sources.local, abs = absConnected),
                                replay = summary, offline = offline.isNotEmpty(),
                                onAlbum = { open(AlbumKey(it)) }, onBook = { open(BookKey(it)) }, onPodcast = { open(PodcastKey(it)) },
                                onBooksTab = { selectTab(2) }, onMusicTab = { selectTab(1) },
                                onSettings = { backStack.add(SettingsKey) }, onReplay = { backStack.add(ReplayKey) },
                                onMix = { open(MixKey(it.id, it.title, it.subtitle, it.cover)) },
                                contentPadding = padding,
                                update = update, onDismissUpdate = dismissUpdate,
                                layout = homeLayout,
                            )
                        } else HomeScreen(
                            update = update, onDismissUpdate = dismissUpdate,
                            vm = homeVm,
                            sources = HomeSources(server = server != null && sources.server, local = sources.local, abs = absConnected),
                            onAlbum = { open(AlbumKey(it)) },
                            onMusicTab = { selectTab(1) },
                            onBook = { open(BookKey(it)) },
                            onPodcast = { open(PodcastKey(it)) },
                            onPodcastsTab = { selectTab(3) },
                            onOpenPlayer = showPlayer,
                            onSettings = { backStack.add(SettingsKey) },
                            onDownloads = { backStack.add(DownloadsKey) },
                            contentPadding = padding,
                        )
                    } },
                    music = { padding ->
                        if (phone) {
                            val smartState by graph.smart.state.collectAsStateWithLifecycle()
                            var newSmart by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                            if (newSmart) dev.jotnar.skald.ui.smart.NewSmartSheet({ newSmart = false }) { newSmart = false; open(SmartEditKey(it, isNew = true)) }
                            dev.jotnar.skald.ui.rd.RdMusicTab(
                                vm = library, serverConnected = server != null && sources.server, localEnabled = sources.local,
                                smartLists = smartState.lists, offline = offline.isNotEmpty(),
                                onSection = { open(MusicListKey(it)) }, onDownloads = { backStack.add(DownloadsKey) }, onSettings = { backStack.add(SettingsKey) },
                                onPlaylist = { open(PlaylistKey(it)) }, onSmart = { open(SmartListKey(it)) }, onNewSmart = { newSmart = true },
                                contentPadding = padding,
                            )
                            return@MainShell
                        }
                        // Tele: biblioteca a pantalla completa y el álbum en su propia pantalla.
                        MusicScreen(
                            vm = library,
                            serverConnected = server != null && sources.server,
                            localEnabled = sources.local,
                            mixed = localOptions.mixed,
                            onAlbum = { open(AlbumKey(it)) },
                            onArtist = { open(ArtistKey(it)) },
                            onPlaylist = { open(PlaylistKey(it)) },
                            contentPadding = padding,
                            onSmart = { open(SmartListKey(it)) },
                            onNewSmart = { open(SmartEditKey(it, isNew = true)) },
                        )
                    },
                    books = { padding ->
                        if (phone) signInAgain {
                            val seriesView by graph.settings.seriesView.collectAsStateWithLifecycle(dev.jotnar.skald.data.settings.SeriesView.Grid)
                            dev.jotnar.skald.ui.rd.RdBooksTab(booksVm, absConnected, offline.isNotEmpty(), onBook = { open(BookKey(it)) }, contentPadding = padding, seriesView = seriesView, onSeries = { open(SeriesKey(it)) })
                        }
                        else signInAgain { BooksScreen(booksVm, absConnected, onBook = { open(BookKey(it)) }, contentPadding = padding) }
                    },
                    podcasts = { padding ->
                        if (phone) signInAgain {
                            dev.jotnar.skald.ui.rd.RdPodcastsTab(offline.isNotEmpty(), podcastsVm::refresh, { p -> PodcastsScreen(podcastsVm, absConnected, onPodcast = { open(PodcastKey(it)) }, contentPadding = p) }, padding)
                        } else signInAgain { PodcastsScreen(podcastsVm, absConnected, onPodcast = { open(PodcastKey(it)) }, contentPadding = padding) }
                    },
                )
            }
            entry<SeriesKey> { key ->
                val vm = viewModel(key = "series:" + key.id) { BooksViewModel(graph.books, graph.settings) }
                dev.jotnar.skald.ui.rd.RdSeries(vm, key.id, onBack = back, onBook = { open(BookKey(it)) }, bar = detailBar)
            }
            entry<BookKey> { key ->
                val vm = viewModel(key = key.id) { BookDetailViewModel(graph.books, graph.settings, key.id) }
                BookDetailScreen(vm, onBack = back, bottomBar = mini)
            }
            entry<PodcastKey> { key ->
                val vm = viewModel(key = key.id) { PodcastDetailViewModel(graph.books, graph.settings, key.id, graph.offline) }
                PodcastDetailScreen(vm, onBack = back, bottomBar = mini)
            }
            entry<AlbumKey> { key ->
                val vm = viewModel(key = key.id) { AlbumViewModel(graph.music, key.id, graph.albumFacts) }
                if (phone) dev.jotnar.skald.ui.rd.RdAlbum(vm, onBack = back, onArtist = { open(ArtistKey(it)) }, onAlbum = { open(AlbumKey(it)) }, bar = mini)
                else AlbumScreen(vm, onBack = back, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<PlaylistKey> { key ->
                val vm = viewModel(key = "pl" + key.id) { dev.jotnar.skald.ui.playlists.PlaylistViewModel(graph.music, key.id, graph.offline) }
                dev.jotnar.skald.ui.playlists.PlaylistScreen(vm, onBack = back, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<SmartListKey> { key ->
                val vm = viewModel(key = "smart" + key.id) { dev.jotnar.skald.ui.smart.SmartListViewModel(graph.music, graph.smart, key.id) }
                dev.jotnar.skald.ui.smart.SmartListScreen(vm, onBack = back, onEdit = { open(SmartEditKey(it, isNew = false)) },
                    onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<MixKey> { key ->
                val day = java.time.LocalDate.now().toEpochDay()
                val vm = viewModel(key = "mix" + key.id + day) {
                    dev.jotnar.skald.ui.smart.SmartListViewModel(
                        graph.music, graph.smart, key.id,
                        preset = dev.jotnar.skald.data.smart.SmartList(id = key.id, name = key.title),
                        fixed = { fresh ->
                            val songs = graph.music.songIndex(if (fresh) 0 else dev.jotnar.skald.ui.home.SUGGESTIONS_AGE, fromDisk = !fresh)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                dev.jotnar.skald.data.music.suggest(songs, System.currentTimeMillis(), day).mixes.firstOrNull { it.id == key.id }?.tracks.orEmpty()
                            }
                        },
                        subtitle = key.subtitle,
                    )
                }
                dev.jotnar.skald.ui.smart.SmartListScreen(
                    vm, onBack = back, onEdit = {}, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini,
                    header = { m ->
                        androidx.compose.foundation.layout.Box(m, contentAlignment = androidx.compose.ui.Alignment.Center) {
                            dev.jotnar.skald.ui.components.Cover(key.cover, androidx.compose.ui.Modifier.size(180.dp), androidx.compose.foundation.shape.RoundedCornerShape(32.dp))
                        }
                    },
                )
            }
            entry<SmartEditKey> { key ->
                dev.jotnar.skald.ui.smart.SmartEditScreen(key.list, key.isNew, onClose = back) { id ->
                    // Al crear: se cambia el editor por la lista; al editar se vuelve a ella.
                    backStack.removeAt(backStack.lastIndex)
                    if (key.isNew) open(SmartListKey(id))
                }
            }
            entry<ArtistKey> { key ->
                val vm = viewModel(key = key.id) { ArtistViewModel(graph.music, key.id, graph.logos, graph.artistInfo, graph.discography, graph.settings.showMissingAlbums) }
                if (phone) dev.jotnar.skald.ui.rd.RdArtist(vm, onBack = back, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bar = mini)
                else ArtistScreen(vm, onBack = back, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini)
            }
            entry<NowPlayingKey>(metadata = slideUp) {
                val playing = LocalPlayer.current.current
                if (phone && playing?.isSpoken == true) dev.jotnar.skald.ui.rd.RdBookPlayer(
                    graph, rememberChapters(graph), onClose = back,
                    onOpenItem = playing.absItemId?.let { id -> { open(if (playing.isPodcast) PodcastKey(id) else BookKey(id)) } },
                    onAutoEq = { backStack.add(EqKey) },
                ) else if (phone) dev.jotnar.skald.ui.rd.RdMusicPlayer(
                    graph, onClose = back, onArtist = { open(ArtistKey(it)) }, onAlbum = { open(AlbumKey(it)) }, onAutoEq = { backStack.add(EqKey) },
                ) else if (playing?.isSpoken == true) SpokenPlayer(
                    graph = graph,
                    chapters = rememberChapters(graph),
                    onClose = back,
                    onOpenItem = playing.absItemId?.let { id -> { open(if (playing.isPodcast) PodcastKey(id) else BookKey(id)) } },
                    onQueue = { backStack.add(QueueKey) },
                ) else NowPlayingScreen(
                    repo = graph.music,
                    settings = graph.settings,
                    onClose = back,
                    onQueue = { backStack.add(QueueKey) },
                    onArtist = { open(ArtistKey(it)) },
                    onAlbum = { open(AlbumKey(it)) },
                    translations = graph.translations,
                )
            }
            entry<SearchKey> {
                val vm = viewModel(key = "search") {
                    SearchViewModel(graph.music, graph.books, graph.settings,
                        server = server != null && sources.server, local = sources.local, abs = absLibrary != null && sources.audiobookshelf,
                        recent = if (phone) graph.recentSearches else null, replay = graph.replay, genreLook = graph.genreCards)
                }
                if (phone) dev.jotnar.skald.ui.rd.RdSearch(
                    vm, onBack = back,
                    onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) },
                    onBook = { open(BookKey(it)) }, onPodcast = { open(PodcastKey(it)) },
                    onGenre = { open(MusicListKey("genre:$it")) }, bar = mini,
                ) else SearchScreen(
                    vm, onBack = back,
                    onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) },
                    onBook = { open(BookKey(it)) }, onPodcast = { open(PodcastKey(it)) },
                    bottomBar = mini,
                )
            }
            entry<DownloadsKey> {
                val vm = viewModel(key = "downloads") { DownloadsViewModel(graph.books, graph.settings) }
                DownloadsScreen(
                    vm, graph.downloads, graph.offlineRules, onBack = back,
                    onOpen = { g ->
                        when (g.kind) {
                            "album" -> g.openId?.let { open(AlbumKey(it)) }
                            "book" -> g.openId?.let { open(BookKey(it)) }
                            "playlist" -> g.openId?.let { open(PlaylistKey(it)) }
                            else -> g.openId?.let { open(PodcastKey(it)) }
                        }
                    },
                    bottomBar = mini,
                    library = graph.libraryDownload.takeIf { dev.jotnar.skald.ui.rd.isPhone() && ((server != null && sources.server) || (absLibrary != null && sources.audiobookshelf)) },
                    wifiOnly = graph.settings.downloadWifiOnly.collectAsStateWithLifecycle(true).value,
                )
            }
            entry<MusicListKey> { key ->
                val back2 = back
                val serverOn = server != null && sources.server
                when (key.section) {
                    "artists", "albums", "favorites", "local" -> {
                        val vm = viewModel(key = "lib-" + key.section) { LibraryViewModel(graph.music) }
                        androidx.compose.runtime.LaunchedEffect(Unit) { if (key.section == "local") vm.changeFilter(dev.jotnar.skald.data.music.SourceFilter.Local) }
                        dev.jotnar.skald.ui.rd.RdSectionScreen(
                            when (key.section) { "artists" -> str(R.string.artists); "albums" -> str(R.string.albums); "favorites" -> str(R.string.favourites); else -> str(R.string.on_this_phone) }, back2, detailBar,
                        ) { p ->
                            MusicScreen(
                                vm = vm, serverConnected = serverOn && key.section != "local", localEnabled = sources.local, mixed = localOptions.mixed,
                                onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, onPlaylist = { open(PlaylistKey(it)) },
                                contentPadding = p, onSmart = { open(SmartListKey(it)) }, onNewSmart = { open(SmartEditKey(it, isNew = true)) },
                                only = if (key.section == "local") "albums" else key.section,
                            )
                        }
                    }
                    else -> {
                        val preset = when (key.section) {
                            "mostplayed" -> dev.jotnar.skald.data.smart.mostPlayedList()
                            "recent" -> dev.jotnar.skald.data.smart.SmartList("preset-recent", str(R.string.recently_played), listOf(dev.jotnar.skald.data.smart.SmartRule.PlayedWithin(90)), dev.jotnar.skald.data.smart.SmartSort.RecentlyPlayed, 100)
                            else -> if (key.section.startsWith("genre:")) key.section.removePrefix("genre:").let { g ->
                                dev.jotnar.skald.data.smart.SmartList("preset-genre-$g", g, listOf(dev.jotnar.skald.data.smart.SmartRule.Genre(setOf(g))), dev.jotnar.skald.data.smart.SmartSort.Random, null)
                            } else dev.jotnar.skald.data.smart.SmartList("preset-songs", str(R.string.songs), emptyList(), dev.jotnar.skald.data.smart.SmartSort.Title, null)
                        }
                        val vm = viewModel(key = preset.id) { dev.jotnar.skald.ui.smart.SmartListViewModel(graph.music, graph.smart, preset.id, preset) }
                        val genre = key.section.takeIf { it.startsWith("genre:") }?.removePrefix("genre:")
                        val card = genre?.let { g ->
                            androidx.compose.runtime.produceState(dev.jotnar.skald.data.music.GenreLook.cardFor(g, emptyMap()), g) {
                                value = dev.jotnar.skald.data.music.GenreLook.cardFor(g, graph.genreCards.cached())
                            }.value
                        }
                        dev.jotnar.skald.ui.smart.SmartListScreen(vm, onBack = back2, onEdit = {}, onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, bottomBar = mini,
                            header = card?.let { c -> { m -> dev.jotnar.skald.ui.rd.RdGenreCard(c, null, m) } })
                    }
                }
            }
            entry<ReplayKey> {
                val absConnected = absLibrary != null && sources.audiobookshelf
                val vm = viewModel(key = "replay") { dev.jotnar.skald.ui.rd.ReplayViewModel(graph.replay, graph.books, absConnected) }
                dev.jotnar.skald.ui.rd.RdReplay(
                    vm, bar = detailBar, onStory = { backStack.add(ReplayStoryKey) },
                    onAlbum = { open(AlbumKey(it)) }, onArtist = { open(ArtistKey(it)) }, onBook = { open(BookKey(it)) }, onPodcast = { open(PodcastKey(it)) },
                )
            }
            entry<ReplayStoryKey>(metadata = slideUp) {
                val absConnected = absLibrary != null && sources.audiobookshelf
                val vm = viewModel(key = "replay") { dev.jotnar.skald.ui.rd.ReplayViewModel(graph.replay, graph.books, absConnected) }
                dev.jotnar.skald.ui.rd.RdReplayStory(vm, onClose = back)
            }
            entry<EqKey> { dev.jotnar.skald.ui.sound.EqScreen(graph, onBack = back, onDevices = { backStack.add(DevicesKey) }) }
            entry<DevicesKey> { dev.jotnar.skald.ui.sound.DevicesScreen(graph, onBack = back) }
            entry<QueueKey>(metadata = slideUp) { QueueScreen(onClose = back, settings = graph.settings) }
            entry<SettingsKey> {
                if (phone) dev.jotnar.skald.ui.rd.RdSettings(
                    graph, onBack = back, onSection = { sec, t -> backStack.add(SettingsSectionKey(sec, t)) },
                    onReplay = { backStack.add(ReplayKey) }, onAutoEq = { backStack.add(EqKey) },
                ) else SettingsScreen(
                    graph = graph,
                    onBack = back,
                    onConnectMusic = { backStack.add(ConnectKey(ServerKind.Music, setup = false)) },
                    onConnectAbs = { backStack.add(ConnectKey(ServerKind.Audiobookshelf, setup = false)) },
                    onDownloads = { backStack.add(DownloadsKey) },
                    onLocalOptions = { backStack.add(LocalSetupKey(setup = false)) },
                    onEqualizer = { backStack.add(EqKey) },
                    onDevices = { backStack.add(DevicesKey) },
                    onReplayWelcome = {
                        scope.launch { graph.settings.resetOnboarding() }
                        backStack.resetTo(WelcomeKey)
                    },
                )
            }
            entry<HomeSectionsKey> { dev.jotnar.skald.ui.rd.RdHomeSections(graph.settings, onBack = back) }
            entry<SettingsSectionKey> { key ->
                SettingsScreen(
                    graph = graph,
                    onHomeSections = { backStack.add(HomeSectionsKey) },
                    onBack = back,
                    onConnectMusic = { backStack.add(ConnectKey(ServerKind.Music, setup = false)) },
                    onConnectAbs = { backStack.add(ConnectKey(ServerKind.Audiobookshelf, setup = false)) },
                    onDownloads = { backStack.add(DownloadsKey) },
                    onLocalOptions = { backStack.add(LocalSetupKey(setup = false)) },
                    onEqualizer = { backStack.add(EqKey) },
                    onDevices = { backStack.add(DevicesKey) },
                    onReplayWelcome = {
                        scope.launch { graph.settings.resetOnboarding() }
                        backStack.resetTo(WelcomeKey)
                    },
                    only = key.sections, title = key.title,
                )
            }
            entry<ConnectKey> { key ->
                val vm = viewModel(key = key.kind.name) { ConnectViewModel(key.kind, graph.accountService, graph.accounts, graph.routes) { k ->
                    graph.settings.importedServer(if (k == ServerKind.Music) "music" else "abs").first()
                        ?.let { suspendRunCatching { graph.json.decodeFromString(dev.jotnar.skald.data.backup.ServerRef.serializer(), it) }.getOrNull() }
                } }
                val finish: () -> Unit = {
                    if (key.setup) nextSetupStep(current = key, sources)
                    else { backStack.removeAt(backStack.lastIndex) }
                }
                val absShow by graph.settings.absShow.collectAsStateWithLifecycle(initialValue = AbsShow())
                ConnectScreen(
                    vm = vm, onBack = back, step = key.step, total = key.total,
                    absShow = absShow.takeIf { key.kind == ServerKind.Audiobookshelf },
                    onAbsShow = { scope.launch { graph.settings.setAbsShow(it) } },
                    onDone = finish,
                )
            }
            entry<LocalSetupKey> { key ->
                val options by graph.settings.localOptions.collectAsStateWithLifecycle(initialValue = LocalOptions())
                LocalSetupScreen(
                    options = options,
                    onChange = { scope.launch { graph.settings.setLocalOptions(it) } },
                    onBack = back,
                    finishLabel = if (key.setup) str(R.string.finish) else str(R.string.done),
                    onFinish = { if (key.setup) nextSetupStep(current = key, sources) else back() },
                )
            }
        },
    )
    }
    }
    }
    }
    val sideWidth = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 1200) 440.dp else 400.dp
    androidx.compose.animation.AnimatedVisibility(
        wide && sidePlayer && player.current != null,
        enter = androidx.compose.animation.expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), expandFrom = androidx.compose.ui.Alignment.Start) + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec(), shrinkTowards = androidx.compose.ui.Alignment.Start) + androidx.compose.animation.fadeOut(),
    ) {
        // Sin esquinas redondeadas: con la portada hasta arriba, en un plegable se veía recortada.
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(sideWidth).fillMaxHeight().clipToBounds()) {
            val playing = player.current
            val closeSide: () -> Unit = { sidePlayer = false }
            if (playing?.isSpoken == true) dev.jotnar.skald.ui.rd.RdBookPlayer(
                graph, rememberChapters(graph), onClose = closeSide,
                onOpenItem = playing.absItemId?.let { id -> { open(if (playing.isPodcast) PodcastKey(id) else BookKey(id)) } },
                onAutoEq = { backStack.add(EqKey) },
            ) else dev.jotnar.skald.ui.rd.RdMusicPlayer(
                graph, onClose = closeSide, onArtist = { open(ArtistKey(it)) }, onAlbum = { open(AlbumKey(it)) }, onAutoEq = { backStack.add(EqKey) },
            )
        }
    }
    }
    androidx.activity.compose.BackHandler(wide && sidePlayer) { sidePlayer = false }
    }
    }
}

/** Capítulos de lo que suena: los de la sesión abierta o, si la app se reinició, los del libro. */
@Composable
private fun rememberChapters(graph: AppGraph): List<Chapter> {
    val now = LocalPlayer.current.current
    val session by graph.books.activeSession.collectAsStateWithLifecycle()
    val fallback by produceState(emptyList<Chapter>(), now?.absItemId, session) {
        val id = now?.absItemId
        value = if (id != null && now.absEpisodeId == null && session?.itemId != id) suspendRunCatching { graph.books.book(id)?.chapters }.getOrNull().orEmpty() else emptyList()
    }
    return session?.takeIf { it.itemId == now?.absItemId && it.episodeId == now.absEpisodeId }?.chapters ?: fallback
}

private fun NavBackStack<NavKey>.resetTo(key: NavKey) { clear(); add(key) }
