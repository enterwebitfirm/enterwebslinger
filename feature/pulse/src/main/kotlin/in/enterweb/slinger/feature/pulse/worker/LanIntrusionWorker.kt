package `in`.enterweb.slinger.feature.pulse.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import `in`.enterweb.slinger.feature.pulse.engine.ExternalStatusEngine
import `in`.enterweb.slinger.feature.pulse.engine.HostWatcherEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

@HiltWorker
class LanIntrusionWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val hostProfileDao: HostProfileDao,
    private val hostWatchEngine: HostWatcherEngine,
    private val externalStatusEngine: ExternalStatusEngine
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID = "slinger_noc_alerts"
        const val CHANNEL_NAME = "NOC Security & Infrastructure Alerts"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            ensureNotificationChannel()

            // 1. Check WAN Outage (Probe 1.1.1.1 and 8.8.8.8)
            val wan1Reachable = isHostReachable("1.1.1.1", 53)
            val wan2Reachable = isHostReachable("8.8.8.8", 53)
            if (!wan1Reachable && !wan2Reachable) {
                postNotification(
                    id = 101,
                    title = "WAN OUTAGE ALERT",
                    message = "Internet connectivity lost: Public DNS resolvers (1.1.1.1, 8.8.8.8) unreachable."
                )
            }

            // 2. Poll External Status Feeds (StatusGator, Instatus, UptimeRobot, Uptime Kuma)
            val feeds = externalStatusEngine.pollAllFeeds()
            val degradedFeeds = feeds.filter { it.lastStatus == "OUTAGE" || it.lastStatus == "DEGRADED" }
            if (degradedFeeds.isNotEmpty()) {
                val feedNames = degradedFeeds.take(2).joinToString { it.name }
                postNotification(
                    id = 103,
                    title = "CLOUD / WAN OUTAGE DETECTED",
                    message = "External services degraded or down: $feedNames (${degradedFeeds.size} impacted)."
                )
            }

            // 3. Poll Monitored Hosts in HostWatcher
            hostWatchEngine.pollAllTargets()

            // 4. Inspect Host Baseline for new untrusted entities
            val savedProfiles = hostProfileDao.getHostProfiles()
            val newUntrusted = savedProfiles.filter { it.nickname == null && (System.currentTimeMillis() - it.lastSeenEpochMs) < 3600_000L }
            if (newUntrusted.size >= 3) {
                postNotification(
                    id = 102,
                    title = "LAN INTRUSION: MULTIPLE NEW DEVICES",
                    message = "Detected ${newUntrusted.size} un-nicknamed endpoints on local subnet in the past hour."
                )
            }

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "PULSE",
                module = "LanIntrusionWorker",
                message = "Periodic intrusion scan failed and will retry: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "WORKMANAGER",
                errorCode = "ERR_INTRUSION_WORKER"
            )
            Result.retry()
        }
    }

    private fun isHostReachable(host: String, port: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 2000)
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SlingerLogger.d(
                hub = "PULSE",
                module = "LanIntrusionWorker",
                message = "WAN probe $host:$port unreachable: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "TCP"
            )
            false
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical alerts for WAN drops, host downtimes, and LAN intrusions."
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun postNotification(id: Int, title: String, message: String) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(title)
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()

            notificationManager.notify(id, notification)
        } catch (_: SecurityException) {
            // Notification permission needed on Android 13+
        }
    }
}
