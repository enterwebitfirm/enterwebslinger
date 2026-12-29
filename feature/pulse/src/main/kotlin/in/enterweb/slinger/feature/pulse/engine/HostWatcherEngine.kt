package `in`.enterweb.slinger.feature.pulse.engine

import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.HostWatchTargetEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HostWatcherEngine @Inject constructor(
    private val hostWatchDao: HostWatchDao
) {

    private val probeSemaphore = Semaphore(12)

    suspend fun probeTarget(target: HostWatchTargetEntity): HostWatchTargetEntity = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        var isUp = false

        try {
            when (target.protocol.uppercase()) {
                "ICMP" -> {
                    val addr = InetAddress.getByName(target.target)
                    isUp = addr.isReachable(2000)
                }

                "TCP" -> {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(target.target, target.port), 2000)
                        isUp = true
                    }
                }

                "HTTP", "HTTPS" -> {
                    val scheme = if (target.protocol.equals("HTTPS", ignoreCase = true)) "https" else "http"
                    val urlStr = if (target.target.startsWith("http")) target.target else "$scheme://${target.target}:${target.port}"
                    val connection = URL(urlStr).openConnection() as HttpURLConnection
                    connection.connectTimeout = 2500
                    connection.readTimeout = 2500
                    connection.requestMethod = "HEAD"
                    try {
                        val responseCode = connection.responseCode
                        isUp = (responseCode in 200..399)
                    } finally {
                        connection.disconnect()
                    }
                }

                else -> {
                    val addr = InetAddress.getByName(target.target)
                    isUp = addr.isReachable(2000)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            isUp = false
        }

        val latencyMs = ((System.nanoTime() - startNanos) / 1_000_000).coerceAtLeast(1)
        val newTotal = target.totalChecks + 1
        val newSuccess = if (isUp) target.successfulChecks + 1 else target.successfulChecks
        val newUptime = (newSuccess.toFloat() / newTotal) * 100f

        val updated = target.copy(
            isUp = isUp,
            lastLatencyMs = if (isUp) latencyMs else 0,
            totalChecks = newTotal,
            successfulChecks = newSuccess,
            uptimePercent = newUptime,
            lastCheckedEpochMs = System.currentTimeMillis()
        )

        hostWatchDao.insertOrUpdate(updated)
        updated
    }

    suspend fun pollAllTargets(): List<HostWatchTargetEntity> = withContext(Dispatchers.IO) {
        val allTargets = hostWatchDao.getAllTargetsSync()
        allTargets.map { target ->
            async {
                probeSemaphore.withPermit {
                    probeTarget(target)
                }
            }
        }.awaitAll()
    }
}
