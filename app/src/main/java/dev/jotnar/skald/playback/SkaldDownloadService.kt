package dev.jotnar.skald.playback

import android.app.Notification
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import dev.jotnar.skald.R
import dev.jotnar.skald.SkaldApplication

/** Servicio de descargas: notificación con el progreso; sigue con la app cerrada. */
@UnstableApi
class SkaldDownloadService : DownloadService(
    NOTIFICATION_ID, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, CHANNEL, R.string.downloads_channel, R.string.downloads_channel_description,
) {
    private val downloads get() = (application as SkaldApplication).graph.downloads

    override fun getDownloadManager(): DownloadManager = downloads.manager

    // Retoma descargas pendientes cuando vuelve la red o el Wi-Fi (JobScheduler).
    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        this.downloads.notifications.buildProgressNotification(
            this, R.drawable.ic_stat_download, null,
            if (notMetRequirements != 0) getString(R.string.downloads_waiting_wifi) else null,
            downloads, notMetRequirements,
        )

    companion object {
        const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 2
        private const val JOB_ID = 7
    }
}
