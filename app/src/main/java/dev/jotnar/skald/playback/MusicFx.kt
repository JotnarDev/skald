@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package dev.jotnar.skald.playback

import dev.jotnar.skald.core.suspendRunCatching
import android.media.audiofx.DynamicsProcessing
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.jotnar.skald.data.music.Gain
import dev.jotnar.skald.data.music.MusicRepository
import dev.jotnar.skald.data.settings.Levelling
import dev.jotnar.skald.data.settings.MusicPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.min

/** Ganancia en dB para una canción (pura, para poder probarla). [inAlbum]: suena su álbum en orden. */
fun levelDb(gain: Gain?, mode: Levelling, inAlbum: Boolean, noInfoDb: Int): Float {
    if (mode == Levelling.Off) return 0f
    val useAlbum = mode == Levelling.Album || (mode == Levelling.Auto && inAlbum)
    val (g, peak) = when {
        gain == null -> return noInfoDb.toFloat()
        useAlbum && gain.album != null -> gain.album to gain.albumPeak
        gain.track != null -> gain.track to gain.trackPeak
        gain.album != null -> gain.album to gain.albumPeak
        else -> return noInfoDb.toFloat()
    }
    // Nunca más de lo que deja el pico sin saturar.
    return if (peak != null && peak > 0f) min(g, -20f * log10(peak)) else g
}

/**
 * Nivelado de volumen (ReplayGain) para la música: ganancia de entrada de DynamicsProcessing con un
 * limitador detrás. Con audio hablado o "Off" se apaga.
 */
class Leveller(private val player: ExoPlayer, private val prefs: () -> MusicPrefs) : Player.Listener {
    private var fx: DynamicsProcessing? = null

    init { player.addListener(this) }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = apply()
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = apply()
    override fun onAudioSessionIdChanged(audioSessionId: Int) { release(); apply() }

    /** Recalcula para la canción actual (también al cambiar el ajuste). */
    fun apply() {
        val item = player.currentMediaItem
        val p = prefs()
        if (item == null || item.mediaId.startsWith("abs:") || p.levelling == Levelling.Off) { release(); return }
        val db = levelDb(item.mediaMetadata.extras?.gain(), p.levelling, inAlbum(item), p.noInfoDb)
        val f = fx ?: create() ?: return
        suspendRunCatching { f.setInputGainAllChannelsTo(db) }
    }

    /** Suena su álbum en orden: la de antes o la de después es del mismo álbum y no hay aleatorio. */
    private fun inAlbum(item: MediaItem): Boolean {
        if (player.shuffleModeEnabled) return false
        val album = item.mediaMetadata.extras?.getString(EXTRA_ALBUM_ID) ?: return false
        val i = player.currentMediaItemIndex
        return listOf(i - 1, i + 1).any { j -> j in 0 until player.mediaItemCount && player.getMediaItemAt(j).mediaMetadata.extras?.getString(EXTRA_ALBUM_ID) == album }
    }

    private fun create(): DynamicsProcessing? {
        val id = player.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: return null
        fx = suspendRunCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, false, 0, false, 0, false, 0, true,
            ).build()
            cfg.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -1f, 0f))
            DynamicsProcessing(0, id, cfg).apply { enabled = true }
        }.getOrNull()
        return fx
    }

    private fun release() { fx?.let { suspendRunCatching { it.release() } }; fx = null }

    fun close() { release(); player.removeListener(this) }
}

/** "Keep it going": cuando a un mix le quedan [LEFT] canciones, añade más parecidas a la que suena. */
class MixKeeper(
    private val player: ExoPlayer,
    private val music: MusicRepository,
    private val prefs: () -> MusicPrefs,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var job: Job? = null

    init { player.addListener(this) }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = check()

    fun check() {
        val item = player.currentMediaItem ?: return
        val seed = item.mixSeed ?: return
        if (!prefs().mixKeepGoing || job?.isActive == true) return
        if (player.mediaItemCount - 1 - player.currentMediaItemIndex > LEFT) return
        val queued = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
        val artist = item.mediaMetadata.artist?.toString()
        job = scope.launch {
            val more = suspendRunCatching { music.mix(item.mediaId, artist, null, exclude = queued, size = 15) }.getOrDefault(emptyList())
            if (more.isNotEmpty() && player.currentMediaItem?.mixSeed == seed) player.addMediaItems(more.map { it.toMediaItem(mix = seed) })
        }
    }

    fun close() { job?.cancel(); player.removeListener(this) }

    private companion object { const val LEFT = 3 }
}
