package dev.jotnar.skald.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import dev.jotnar.skald.data.history.LastMusic
import androidx.media3.session.DefaultMediaNotificationProvider
import dev.jotnar.skald.R
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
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

/**
 * Servicio de reproducción: ExoPlayer + MediaSession (notificación, pantalla de bloqueo, Bluetooth).
 * Audio y portadas pasan por el cliente HTTP que firma las peticiones al servidor; content:// (música
 * del teléfono) lo abre DefaultDataSource. También informa a Navidrome de lo que suena (scrobble).
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var scrobbleJob: Job? = null
    private var absTracker: AbsSessionTracker? = null
    private var sleep: SleepTimer? = null

    override fun onCreate() {
        super.onCreate()
        val graph = (application as SkaldApplication).graph
        val http = OkHttpDataSource.Factory(graph.mediaHttp)
        // Primero lo descargado; si no está, la red (o el archivo del teléfono).
        val dataSource = graph.downloads.playbackFactory(DefaultDataSource.Factory(this, http))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar auriculares
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(30_000)
            .build()
        absTracker = AbsSessionTracker(player, graph.books, scope, graph.scope)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setBitmapLoader(CacheBitmapLoader(DataSourceBitmapLoader.Builder(this).setDataSourceFactory(dataSource).build()))
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    // Solo la propia app (y el sistema) recibe las órdenes del temporizador.
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    if (session.isMediaNotificationController(controller) || controller.packageName == packageName) {
                        commands.add(Sleep.setCommand).add(Sleep.cancelCommand)
                    }
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller).setAvailableSessionCommands(commands.build()).build()
                }

                override fun onCustomCommand(
                    session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        Sleep.SET -> sleep?.set(args)
                        Sleep.CANCEL -> sleep?.cancel()
                        else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
                    mediaItems.map { item ->
                        val uri = item.requestMetadata.mediaUri ?: item.localConfiguration?.uri
                        if (uri == null) item else item.buildUpon().setUri(uri).build()
                    }.toMutableList()
                )
            })
            .build()

        sleep = SleepTimer(player, scope) { extras -> session?.setSessionExtras(extras) }

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_player) }
        )

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                startScrobble(player, graph)
                updateButtons(mediaItem)
                rememberQueue(player, graph)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && scrobbleJob?.isActive != true) startScrobble(player, graph)
                if (!isPlaying) rememberQueue(player, graph)
            }
        })
    }

    /** Libros y podcasts: -10 s / +30 s en la notificación y el Bluetooth; música: anterior/siguiente. */
    private var spokenButtons: Boolean? = null
    private fun updateButtons(item: MediaItem?) {
        val spoken = item?.mediaMetadata?.extras?.getString(EXTRA_ABS_SESSION) != null
        if (spoken == spokenButtons) return
        spokenButtons = spoken
        session?.setMediaButtonPreferences(
            if (!spoken) emptyList() else listOf(
                CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10).setPlayerCommand(Player.COMMAND_SEEK_BACK)
                    .setDisplayName("Back 10 seconds").setSlots(CommandButton.SLOT_BACK).build(),
                CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30).setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
                    .setDisplayName("Forward 30 seconds").setSlots(CommandButton.SLOT_FORWARD).build(),
            )
        )
    }

    /** Guarda la cola de música y la posición para "Continue listening" en Inicio. */
    private fun rememberQueue(player: Player, graph: dev.jotnar.skald.AppGraph) {
        if (player.mediaItemCount == 0 || player.currentMediaItem?.toTrack() == null) return
        val tracks = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).toTrack() }
        val value = LastMusic(tracks, player.currentMediaItemIndex.coerceIn(0, tracks.lastIndex), player.currentPosition, System.currentTimeMillis())
        graph.scope.launch { graph.history.save(value) }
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
        sleep?.release()
        session?.player?.let { rememberQueue(it, (application as SkaldApplication).graph) }
        absTracker?.release()
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
