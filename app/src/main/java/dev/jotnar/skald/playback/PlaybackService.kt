@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import kotlinx.coroutines.withContext
import dev.jotnar.skald.l10n.str
import dev.jotnar.skald.core.suspendRunCatching
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import dev.jotnar.skald.data.history.LastMusic
import dev.jotnar.skald.data.books.chapterTarget
import androidx.media3.session.DefaultMediaNotificationProvider
import dev.jotnar.skald.R
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.guava.await
import dev.jotnar.skald.widget.NowPlaying
import dev.jotnar.skald.widget.WidgetState
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.jotnar.skald.MainActivity
import dev.jotnar.skald.SkaldApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flatMapLatest

/** Apps que ven la biblioteca aunque el sistema no las marque de confianza: Android Auto, coches, Asistente, Bluetooth. */
private val BROWSERS = setOf(
    "com.google.android.projection.gearhead", "com.android.car.media", "com.google.android.googlequicksearchbox",
    "com.google.android.carassistant", "com.android.systemui", "com.android.bluetooth", "com.google.android.wearable.app",
)

private val chapterBack = SessionCommand("dev.jotnar.skald.CHAPTER_BACK", Bundle.EMPTY)
private val chapterForward = SessionCommand("dev.jotnar.skald.CHAPTER_FORWARD", Bundle.EMPTY)
// Música: como órdenes propias, porque el coche no enseña las de saltar, aleatorio y repetir del reproductor.
private val musicShuffle = SessionCommand("dev.jotnar.skald.SHUFFLE", Bundle.EMPTY)
private val musicRepeat = SessionCommand("dev.jotnar.skald.REPEAT", Bundle.EMPTY)
private val musicBack = SessionCommand("dev.jotnar.skald.SKIP_BACK", Bundle.EMPTY)
private val musicForward = SessionCommand("dev.jotnar.skald.SKIP_FORWARD", Bundle.EMPTY)
private val musicLike = SessionCommand("dev.jotnar.skald.LIKE", Bundle.EMPTY)
private val carCommands = listOf(chapterBack, chapterForward, musicShuffle, musicRepeat, musicBack, musicForward, musicLike)

/** content:// del logo del artista que suena, en los extras de los metadatos: lo leen otras apps (p. ej. Material Island). */
const val EXTRA_ARTIST_LOGO = "dev.jotnar.skald.ARTIST_LOGO"

/**
 * Servicio de reproducción: ExoPlayer + MediaLibrarySession (notificación, pantalla de bloqueo, Bluetooth
 * y Android Auto, que navega el catálogo de [LibraryTree]).
 * Audio y portadas pasan por el cliente HTTP que firma las peticiones al servidor; content:// (música
 * del teléfono) lo abre DefaultDataSource. También informa a Navidrome de lo que suena (scrobble).
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private lateinit var tree: LibraryTree
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var scrobbleJob: Job? = null
    private var replay: ReplayTracker? = null
    private var absTracker: AbsSessionTracker? = null
    private var spokenKeeper: SpokenKeeper? = null
    private var crossfader: Crossfader? = null
    private var secondLeveller: Leveller? = null
    private var soundRouter: SoundRouter? = null
    /** Un ecualizador por reproductor (el principal y el del crossfade). */
    private val eqs = java.util.concurrent.CopyOnWriteArrayList<EqProcessor>()

    /** Renderizadores con el ecualizador paramétrico en la cadena de audio (antes de velocidad y silencios). */
    private fun renderersWithEq() = object : androidx.media3.exoplayer.DefaultRenderersFactory(this) {
        override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParameters: Boolean) =
            androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                .setAudioProcessors(arrayOf(EqProcessor().also { val st = (application as SkaldApplication).graph.eq.state.value; it.preset = st.effective(); it.shape = EqProcessor.Shape(st.bass, st.width, st.balance); eqs += it }))
                .build()
    }
    private var sleep: SleepTimer? = null
    private var boost: VoiceBoost? = null
    private var recorder: PositionRecorder? = null
    private var prefetcher: Prefetcher? = null
    private var leveller: Leveller? = null
    private var mixKeeper: MixKeeper? = null
    @Volatile private var musicPrefs = dev.jotnar.skald.data.settings.MusicPrefs()
    /** Ajustes de escucha al día (saltos, agitar…), leídos sin esperar. */
    @Volatile private var listening = dev.jotnar.skald.data.settings.Listening()
    /** Libro o podcast que suena (id de Audiobookshelf), o null con música. */
    private val currentBook = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        val graph = (application as SkaldApplication).graph
        val http = OkHttpDataSource.Factory(graph.mediaHttp)
        // Primero lo descargado; si no está, la red (o el archivo del teléfono).
        val dataSource = graph.downloads.playbackFactory(DefaultDataSource.Factory(this, http))
        val attrs = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val player = ExoPlayer.Builder(this, renderersWithEq())
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(attrs, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        absTracker = AbsSessionTracker(player, graph.books, scope, graph.scope)
        boost = VoiceBoost(player)
        recorder = PositionRecorder(player, graph.positions)
        replay = ReplayTracker(player, graph.replay)
        prefetcher = Prefetcher(player, graph.downloads, http, { graph.downloads.dataPrefs }, scope)
        leveller = Leveller(player) { musicPrefs }
        // Fase 5: crossfade con un segundo reproductor (sin pedir el foco de audio, para no pausar al primero).
        crossfader = Crossfader(player, {
            ExoPlayer.Builder(this, renderersWithEq()).setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
                .setAudioAttributes(attrs, false).setWakeMode(C.WAKE_MODE_NETWORK).build()
                .also { second -> secondLeveller = Leveller(second) { musicPrefs } }
        }, { musicPrefs }, scope)
        soundRouter = SoundRouter(this, graph.eq)
        mixKeeper = MixKeeper(player, graph.music, { musicPrefs }, scope)
        spokenKeeper = SpokenKeeper(player, graph.books, graph.spoken, scope)
        // Lo general con lo que cambie la salida actual (Sound by device); el ecualizador, en cada procesador.
        scope.launch {
            kotlinx.coroutines.flow.combine(graph.settings.music, graph.eq.state) { m, eq ->
                val d = eq.currentDevice
                eqs.forEach { it.preset = eq.effective(); it.shape = EqProcessor.Shape(eq.bass, eq.width, eq.balance) }
                m.copy(levelling = d?.levelling ?: m.levelling, crossfadeSec = d?.crossfade ?: m.crossfadeSec)
            }.collect { musicPrefs = it; leveller?.apply(); secondLeveller?.apply(); mixKeeper?.check() }
        }
        scope.launch {
            graph.settings.listening.collect { l ->
                val changed = l.skipBack != listening.skipBack || l.skipForward != listening.skipForward
                listening = l
                if (changed) { buttons = null; updateButtons(player, graph) }
            }
        }
        // Al cambiar la vista en Ajustes, el coche vuelve a pedir las pestañas.
        scope.launch {
            graph.settings.carView.collect { v ->
                if (tree.view == v) return@collect
                tree.view = v
                LibraryTree.TABS.forEach { session?.notifyChildrenChanged(it, Int.MAX_VALUE, null) }
            }
        }
        // Velocidad, saltar silencios y realce de voz del libro que suena (la música va siempre a 1× sin efectos).
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        scope.launch {
            currentBook.flatMapLatest { graph.settings.sound(it) }.collect { sound ->
                if (player.playbackParameters.speed != sound.speed) player.setPlaybackSpeed(sound.speed)
                player.skipSilenceEnabled = sound.silence
                boost?.set(sound.boost)
            }
        }
        var byChapter = true
        val skipper = SkipPlayer(
            player, { listening.skipBack }, { listening.skipForward }, { ArtworkProvider.uriFor(cacheDir, it) },
        ) { item ->
            val id = item.mediaMetadata.extras?.getString(EXTRA_ABS_SESSION)
            if (!byChapter || id == null) emptyList() else graph.books.activeSession.value?.takeIf { it.id == id }?.chapters.orEmpty()
        }
        scope.launch { graph.settings.chapterProgress.collect { byChapter = it; skipper.refresh() } }
        scope.launch { while (true) { delay(500); skipper.refresh() } }

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        tree = LibraryTree(graph, packageName, cacheDir, scope) { parent, count -> session?.notifyChildrenChanged(parent, count, null) }
        session = MediaLibrarySession.Builder(this, skipper, object : MediaLibrarySession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    val own = session.isMediaNotificationController(controller) || controller.uid == android.os.Process.myUid()
                    // Ven la biblioteca: Skald, el sistema, quien tiene acceso a tus notificaciones y el coche.
                    val trusted = own || controller.isTrusted || (controller.isPackageNameVerified && controller.packageName in BROWSERS)
                    val legacy = controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
                    // Una app cualquiera con Media3 solo podía leer, y leía también las direcciones del servidor.
                    if (!trusted && !legacy) return MediaSession.ConnectionResult.reject()
                    val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                    // Controles de otras apps con un MediaController de Android (islas, widgets, relojes): para
                    // tener uno, el usuario ya les dio acceso a las notificaciones. Media3 no puede comprobarlo
                    // (Android ya no deja leer esa lista) y los trataría como desconocidos: solo lectura, y
                    // play, pausa o siguiente se ignorarían sin avisar.
                    if (legacy) result.setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                    when {
                        // Solo la propia app (y su notificación) recibe además las órdenes del temporizador.
                        own -> result.setAvailableSessionCommands(
                            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(carCommands).add(seekBook).add(Sleep.setCommand).add(Sleep.cancelCommand)
                                .add(Sleep.extendCommand).add(Sleep.undoCommand).build()
                        )
                        trusted -> result.setAvailableSessionCommands(
                            MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(carCommands).build()
                        )
                        // Sin biblioteca: quien pida recorrerla como MediaBrowser no llega ni a conectarse.
                        else -> result.setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS)
                    }
                    return result.build()
                }

                // --- Catálogo (Android Auto) ---
                override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
                    // Inmediata: a Android Auto se le responde en el hilo principal, que se queda esperando.
                    Futures.immediateFuture(LibraryResult.ofItem(tree.root(), LibraryParams.Builder().setExtras(Bundle().apply {
                        putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
                        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, tree.view.style ?: MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
                        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, tree.view.style ?: MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
                    }).build()))

                override fun onGetChildren(
                    session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
                    suspendRunCatching { LibraryResult.ofItemList(tree.children(parentId, page, pageSize), params) }
                        .getOrElse { LibraryResult.ofError(SessionError.ERROR_IO) }
                }

                override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String): ListenableFuture<LibraryResult<MediaItem>> =
                    Futures.immediateFuture(if (mediaId == LibraryTree.ROOT) LibraryResult.ofItem(tree.root(), null) else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))

                // Sin esto, Media3 rechaza la suscripción a todo lo que no sea la raíz (solo esa se sabe describir
                // con onGetItem) y el coche no se enteraría cuando llega lo nuevo del servidor.
                override fun onSubscribe(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> =
                    Futures.immediateFuture(LibraryResult.ofVoid(params))

                private var lastResults: List<MediaItem> = emptyList()

                override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> = scope.future {
                    lastResults = suspendRunCatching { tree.search(query) }.getOrDefault(emptyList())
                    session.notifySearchResultChanged(browser, query, lastResults.size, params)
                    LibraryResult.ofVoid()
                }

                override fun onGetSearchResult(
                    session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?,
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
                    if (lastResults.isEmpty()) lastResults = suspendRunCatching { tree.search(query) }.getOrDefault(emptyList())
                    LibraryResult.ofItemList(lastResults.drop(page * pageSize).take(pageSize), params)
                }

                // Lo que se toca en Auto (o se pide por voz) llega como un id del catálogo: se convierte en cola.
                override fun onSetMediaItems(
                    mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val first = mediaItems.getOrNull(if (startIndex >= 0) startIndex else 0)
                    val fromTree = first != null && (LibraryTree.isTreeId(first.mediaId) || (first.mediaId.isEmpty() && first.requestMetadata.searchQuery != null))
                    if (!fromTree) return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
                    return scope.future {
                        val r = tree.resolve(first!!) ?: throw IllegalStateException(str(R.string.nothing_to_play))
                        player.shuffleModeEnabled = false
                        if (r.items.firstOrNull()?.mediaId?.startsWith("abs:") == true) player.repeatMode = Player.REPEAT_MODE_OFF
                        player.setPlaybackSpeed(r.speed)
                        MediaSession.MediaItemsWithStartPosition(r.items, r.index, r.positionMs)
                    }
                }

                // "Reanudar" desde el widget, el sistema o el coche: lo último que sonó (música, libro o episodio).
                override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
                    val last = WidgetState.load(this@PlaybackService).resume
                    val r = suspendRunCatching { tree.resolve(MediaItem.Builder().setMediaId(last).build()) }.getOrNull()
                        ?: tree.resolve(MediaItem.Builder().setMediaId("lastmusic").build())
                        ?: throw IllegalStateException(str(R.string.nothing_to_resume))
                    player.setPlaybackSpeed(r.speed)
                    MediaSession.MediaItemsWithStartPosition(r.items, r.index, r.positionMs)
                }

                override fun onCustomCommand(
                    session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        chapterBack.customAction -> skipChapter(player, graph, forward = false)
                        chapterForward.customAction -> skipChapter(player, graph, forward = true)
                        musicLike.customAction -> toggleLike(player, graph)
                        musicShuffle.customAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                        musicRepeat.customAction -> player.repeatMode = when (player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        seekBook.customAction -> player.currentMediaItem?.let { item ->
                            player.seekGlobalBy(((args.getDouble(ARG_SEC) - item.globalSec(player.currentPosition)) * 1000).toLong())
                        }
                        musicBack.customAction -> player.seekGlobalBy(-listening.skipBack * 1000L)
                        musicForward.customAction -> player.seekGlobalBy(listening.skipForward * 1000L)
                        Sleep.SET -> sleep?.set(args)
                        Sleep.CANCEL -> sleep?.cancel()
                        Sleep.EXTEND -> sleep?.extend(args.getInt(Sleep.MINUTES, 5))
                        Sleep.UNDO -> sleep?.undoExtend()
                        else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    // Direcciones solo de la propia app: se piden al servidor con tus credenciales. Las demás
                    // eligen del catálogo por id o por voz, y eso se resuelve en onSetMediaItems.
                    if (controller.uid != android.os.Process.myUid()) {
                        return Futures.immediateFailedFuture(UnsupportedOperationException("Only Skald can add items"))
                    }
                    return Futures.immediateFuture(
                        mediaItems.map { item ->
                            val uri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
                            if (uri == null) item else item.buildUpon().setUri(uri).build()
                        }.toMutableList()
                    )
                }
            })
            .setSessionActivity(open)
            .setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).setDataSourceFactory(dataSource).build()))
            .build()

        sleep = SleepTimer(this, player, scope, { listening }, { recorder?.sleepFired() }) { extras -> session?.setSessionExtras(extras) }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_player) }
        )

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentBook.value = mediaItem?.absItem()
                publishWidget(player)
                startScrobble(player, graph)
                updateButtons(player, graph)
                rememberQueue(player, graph)
                describeSong(player, graph)
            }
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) { publishWidget(player) }
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) rememberQueue(player, graph)
            }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { rememberQueue(player, graph); updateButtons(player, graph) }
            override fun onRepeatModeChanged(repeatMode: Int) { rememberQueue(player, graph); updateButtons(player, graph) }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) trackMusicPosition(player)
                publishWidget(player)
                if (isPlaying && scrobbleJob?.isActive != true) startScrobble(player, graph)
                if (!isPlaying) rememberQueue(player, graph)
            }
        })
    }

    // --- Favorito y logo del artista (notificación, coche y otras apps) ---
    /** Si la canción que suena es favorita; null: no se puede saber (no es del servidor o no responde). */
    private var liked: Pair<String, Boolean>? = null
    private var songJob: Job? = null

    private fun describeSong(player: Player, graph: dev.jotnar.skald.AppGraph) {
        songJob?.cancel()
        val item = player.currentMediaItem?.takeIf { it.toTrack() != null } ?: return
        songJob = scope.launch {
            launch {
                val info = graph.music.songInfo(item.mediaId) ?: return@launch
                liked = item.mediaId to info.starred
                updateButtons(player, graph)
            }
            val logo = artistLogoUri(item.mediaMetadata.artist?.toString().orEmpty(), graph) ?: return@launch
            val i = player.currentMediaItemIndex
            val now = player.currentMediaItem?.takeIf { it.mediaId == item.mediaId } ?: return@launch
            val extras = Bundle(now.mediaMetadata.extras ?: Bundle.EMPTY)
            if (extras.getString(EXTRA_ARTIST_LOGO) == logo) return@launch
            extras.putString(EXTRA_ARTIST_LOGO, logo)
            // Misma dirección de audio: solo cambian los metadatos, sin cortar lo que suena.
            // Media3 no compara lo que hay dentro de extras: sin otro cambio (la emisora no se usa) nadie se enteraría.
            player.replaceMediaItem(i, now.buildUpon().setMediaMetadata(now.mediaMetadata.buildUpon().setExtras(extras).setStation(logo).build()).build())
        }
    }

    /** El mismo logo que la página del artista (Edda y, si no, TheAudioDB), servido por [ArtworkProvider]. */
    private suspend fun artistLogoUri(artist: String, graph: dev.jotnar.skald.AppGraph): String? = suspendRunCatching {
        val own = graph.artistInfo.cached(artist, null)?.logoUrl ?: graph.artistInfo.fetch(artist, null)?.logoUrl
        val url = own ?: graph.logos.logo(artist, null) ?: return@suspendRunCatching null
        val http = if (own != null) graph.eddaHttp else graph.http
        withContext(Dispatchers.IO) {
            val id = ArtworkCache.register(cacheDir, ArtworkCache.LOGO + url)
            val file = ArtworkCache.file(cacheDir, id)
            if (file.length() == 0L) http.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
                if (r.isSuccessful && r.header("Content-Type").orEmpty().startsWith("image/")) ArtworkCache.store(file, r.body.byteStream())
            }
            if (file.length() > 0) ArtworkProvider.uriOf(id).toString() else null
        }
    }.getOrNull()

    private fun toggleLike(player: Player, graph: dev.jotnar.skald.AppGraph) {
        val id = player.currentMediaItem?.mediaId ?: return
        val now = liked?.takeIf { it.first == id }?.second ?: return
        scope.launch {
            liked = id to !now
            updateButtons(player, graph)
            suspendRunCatching { graph.music.setStarred(id, !now) }.onFailure {
                liked = id to now
                updateButtons(player, graph)
            }
        }
    }

    // --- Widget ---
    private var widgetJob: Job? = null
    private var widgetCover: android.net.Uri? = null

    /** Manda al widget lo que suena (agrupa cambios seguidos; la portada solo si cambió). */
    private fun publishWidget(player: Player) {
        widgetJob?.cancel()
        widgetJob = scope.launch {
            delay(150)
            val item = player.currentMediaItem
            if (item == null) {
                WidgetState.publish(this@PlaybackService, WidgetState.load(this@PlaybackService).copy(playing = false))
                return@launch
            }
            val md = player.mediaMetadata
            val extras = item.mediaMetadata.extras
            val itemId = extras?.getString(EXTRA_ABS_ITEM)
            val ep = extras?.getString(EXTRA_ABS_EPISODE)
            val state = NowPlaying(
                title = md.title?.toString().orEmpty(),
                subtitle = md.artist?.toString().orEmpty(),
                playing = player.isPlaying,
                spoken = itemId != null,
                resume = when { itemId == null -> "lastmusic"; ep != null -> "ep:$itemId/$ep"; else -> "book:$itemId" },
            )
            val uri = md.artworkUri
            val cover = if (uri != null && uri != widgetCover) {
                suspendRunCatching { session?.bitmapLoader?.loadBitmapFromMetadata(md)?.await() }.getOrNull()
            } else null
            if (cover != null) widgetCover = uri
            WidgetState.publish(this@PlaybackService, state, cover, clearCover = uri == null)
        }
    }

    /** Dónde empieza cada capítulo de lo que suena; sin capítulos, cada archivo del libro. */
    private fun chapterStarts(player: Player, graph: dev.jotnar.skald.AppGraph): List<Double> {
        val sessionId = player.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_ABS_SESSION) ?: return emptyList()
        val chapters = graph.books.activeSession.value?.takeIf { it.id == sessionId }?.chapters.orEmpty()
        if (chapters.size > 1) return chapters.map { it.startSec }
        return (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaMetadata.extras?.getDouble(EXTRA_TRACK_OFFSET) ?: 0.0 }
    }

    private fun skipChapter(player: Player, graph: dev.jotnar.skald.AppGraph, forward: Boolean) {
        val item = player.currentMediaItem ?: return
        val pos = item.globalSec(player.currentPosition)
        val target = chapterTarget(chapterStarts(player, graph), pos, forward) ?: return
        player.seekGlobalBy(((target - pos) * 1000).toLong())
    }

    /**
     * Libros y podcasts: los saltos de Ajustes en la notificación, el coche y el Bluetooth, y a los lados
     * capítulo anterior y siguiente si los hay. Música: anterior/siguiente, y de más aleatorio, repetir y
     * los saltos (en ese orden: la notificación solo tiene sitio para los dos primeros).
     */
    private var buttons: List<Any>? = null
    private fun updateButtons(player: Player, graph: dev.jotnar.skald.AppGraph) {
        val spoken = player.currentMediaItem?.mediaMetadata?.extras?.getString(EXTRA_ABS_SESSION) != null
        val chapters = spoken && chapterStarts(player, graph).size > 1
        val music = !spoken && player.currentMediaItem != null
        val like = liked?.takeIf { music && it.first == player.currentMediaItem?.mediaId }?.second
        val state = listOf(spoken, chapters, music, player.shuffleModeEnabled, player.repeatMode, like.toString())
        if (state == buttons) return
        buttons = state
        fun button(command: SessionCommand, icon: Int, name: String, slot: Int = CommandButton.SLOT_OVERFLOW) =
            CommandButton.Builder(icon).setSessionCommand(command).setDisplayName(name).setSlots(slot, CommandButton.SLOT_OVERFLOW).build()
        session?.setMediaButtonPreferences(
            when {
                music -> listOfNotNull(
                    button(musicShuffle, if (player.shuffleModeEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF, str(R.string.shuffle)),
                    button(musicRepeat, when (player.repeatMode) {
                        Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                        Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                        else -> CommandButton.ICON_REPEAT_OFF
                    }, str(R.string.repeat)),
                    button(musicBack, backIcon(listening.skipBack), str(R.string.back_seconds, listening.skipBack)),
                    button(musicForward, forwardIcon(listening.skipForward), str(R.string.forward_seconds, listening.skipForward)),
                    // El último: la notificación sigue enseñando aleatorio y repetir.
                    like?.let { button(musicLike, if (it) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED,
                        str(if (it) R.string.remove_from_favourites else R.string.add_to_favourites)) },
                )
                spoken -> listOfNotNull(
                    CommandButton.Builder(backIcon(listening.skipBack)).setPlayerCommand(Player.COMMAND_SEEK_BACK)
                        .setDisplayName(str(R.string.back_seconds, listening.skipBack)).setSlots(CommandButton.SLOT_BACK).build(),
                    CommandButton.Builder(forwardIcon(listening.skipForward)).setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                        .setDisplayName(str(R.string.forward_seconds, listening.skipForward)).setSlots(CommandButton.SLOT_FORWARD).build(),
                    // El desbordamiento, además del lado: a Android Auto solo le llegan así.
                    if (chapters) button(chapterBack, CommandButton.ICON_PREVIOUS, str(R.string.previous_chapter), CommandButton.SLOT_BACK_SECONDARY) else null,
                    if (chapters) button(chapterForward, CommandButton.ICON_NEXT, str(R.string.next_chapter), CommandButton.SLOT_FORWARD_SECONDARY) else null,
                )
                else -> emptyList()
            }
        )
    }

    private fun backIcon(sec: Int) = when (sec) {
        5 -> CommandButton.ICON_SKIP_BACK_5; 10 -> CommandButton.ICON_SKIP_BACK_10
        15 -> CommandButton.ICON_SKIP_BACK_15; 30 -> CommandButton.ICON_SKIP_BACK_30; else -> CommandButton.ICON_SKIP_BACK
    }
    private fun forwardIcon(sec: Int) = when (sec) {
        5 -> CommandButton.ICON_SKIP_FORWARD_5; 10 -> CommandButton.ICON_SKIP_FORWARD_10
        15 -> CommandButton.ICON_SKIP_FORWARD_15; 30 -> CommandButton.ICON_SKIP_FORWARD_30; else -> CommandButton.ICON_SKIP_FORWARD
    }

    /** Última cola de música en memoria: su posición se actualiza mientras suena (fase 4). */
    private var musicSnap: LastMusic? = null
    private var snapJob: Job? = null

    /**
     * Guarda la cola de música, la posición, el aleatorio y la repetición para retomarla (Inicio y el
     * cambio Music | Book). Si ya suena otra cosa (un libro), guarda la última foto de la música: cuando
     * se cambia la cola, el reproductor ya no tiene las canciones.
     */
    private fun rememberQueue(player: Player, graph: dev.jotnar.skald.AppGraph) {
        val value = if (player.mediaItemCount > 0 && player.currentMediaItem?.toTrack() != null) {
            val tracks = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack() }
            LastMusic(
                tracks, player.currentMediaItemIndex.coerceIn(0, tracks.lastIndex), player.currentPosition, System.currentTimeMillis(),
                shuffle = player.shuffleModeEnabled, repeat = player.repeatMode, mix = player.currentMediaItem?.mixSeed,
            ).also { musicSnap = it }
        } else musicSnap.also { musicSnap = null } ?: return
        graph.scope.launch { graph.history.save(value) }
    }

    /** Mientras suena música, apunta la posición cada 2 s (para no perderla al cambiar a un libro). */
    private fun trackMusicPosition(player: Player) {
        if (snapJob?.isActive == true) return
        snapJob = scope.launch {
            while (isActive && player.isPlaying) {
                val snap = musicSnap
                if (snap != null && player.currentMediaItem?.toTrack() != null) {
                    musicSnap = snap.copy(index = player.currentMediaItemIndex.coerceIn(0, snap.tracks.lastIndex), positionMs = player.currentPosition, at = System.currentTimeMillis())
                }
                delay(2000)
            }
        }
    }

    /** "Sonando ahora" al empezar; la reproducción cuenta al pasar la mitad o 4 minutos (regla de Last.fm). */
    private fun startScrobble(player: Player, graph: dev.jotnar.skald.AppGraph) {
        scrobbleJob?.cancel()
        val id = player.currentMediaItem?.mediaId?.takeIf { it.startsWith("srv:") } ?: return
        scrobbleJob = scope.launch {
            var announced = false
            var listenedMs = 0L
            while (isActive) {
                if (player.isPlaying) {
                    if (!announced) { announced = true; launch(Dispatchers.IO) { graph.music.scrobble(id, submission = false) } }
                    listenedMs += 1000
                    val duration = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                    if (listenedMs >= minOf(duration / 2, 240_000L)) {
                        launch(Dispatchers.IO) { graph.music.scrobble(id, submission = true) }
                        break
                    }
                }
                delay(1000)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Si se cierra la app sin nada sonando, se para el servicio. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        val app = applicationContext
        (application as SkaldApplication).graph.scope.launch { WidgetState.publish(app, WidgetState.load(app).copy(playing = false)) }
        sleep?.release()
        boost?.close()
        recorder?.release()
        replay?.release()
        prefetcher?.release()
        leveller?.close()
        mixKeeper?.close()
        crossfader?.close()
        soundRouter?.close()
        spokenKeeper?.close()
        snapJob?.cancel()
        session?.player?.let { rememberQueue(it, (application as SkaldApplication).graph) }
        absTracker?.release()
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
