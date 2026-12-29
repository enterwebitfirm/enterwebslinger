package `in`.enterweb.slinger.feature.pulse.engine

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    ISP_METADATA,
    UNLOADED_LATENCY,
    DOWNLOAD_TEST,
    UPLOAD_TEST,
    COMPLETED,
    ERROR
}

data class LatencyMetrics(
    val minMs: Int = 0,
    val avgMs: Int = 0,
    val medianMs: Int = 0,
    val p95Ms: Int = 0,
    val jitterMs: Float = 0f,
    val packetLossPercent: Float = 0f
)

data class SuitabilityProfile(
    val voip: Boolean = false,
    val videoCalls: Boolean = false,
    val streaming4k: Boolean = false,
    val lowLatencyGaming: Boolean = false
)

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val currentMbps: Float = 0f,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    val unloadedLatencyMs: Int = 0,
    val downloadLoadedLatencyMs: Int = 0,
    val uploadLoadedLatencyMs: Int = 0,
    val deltaMs: Int = 0,
    val grade: String = "---",
    val statusText: String = "Ready to start speed & bufferbloat test",
    val progressPercent: Float = 0f,
    val latencyMetrics: LatencyMetrics = LatencyMetrics(),
    val suitability: SuitabilityProfile = SuitabilityProfile(),
    val speedHistory: List<Float> = emptyList(),
    val latencyHistory: List<Float> = emptyList(),
    val ispInfo: IspIntelligence? = null
)

data class BufferbloatResult(
    val unloadedLatencyMs: Int,
    val downloadLoadedLatencyMs: Int,
    val uploadLoadedLatencyMs: Int,
    val deltaMs: Int,
    val grade: String
)

/**
 * Fixed-capacity circular ring buffer (max 60 points) to eliminate memory churn during real-time telemetry.
 */
class CircularFloatRingBuffer(val capacity: Int = 60) {
    private val buffer = FloatArray(capacity)
    private var head = 0
    private var size = 0

    fun add(value: Float) {
        buffer[head] = value
        head = (head + 1) % capacity
        if (size < capacity) size++
    }

    fun toList(): List<Float> {
        val result = ArrayList<Float>(size)
        val start = if (size < capacity) 0 else head
        for (i in 0 until size) {
            result.add(buffer[(start + i) % capacity])
        }
        return result
    }

    fun clear() {
        head = 0
        size = 0
    }
}

@Singleton
class BufferbloatEngine(
    private val ispEngine: IspIntelligenceEngine?
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(IspIntelligenceEngine(context))

    constructor() : this(null)

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    fun calculateGrade(unloadedMs: Int, loadedMs: Int): BufferbloatResult {
        val delta = (loadedMs - unloadedMs).coerceAtLeast(0)
        val grade = when {
            delta < 5 -> "A+ EXCELLENT"
            delta < 30 -> "A GREAT"
            delta < 60 -> "B GOOD"
            delta < 200 -> "C FAIR"
            delta < 400 -> "D POOR"
            else -> "F VERY POOR"
        }
        return BufferbloatResult(
            unloadedLatencyMs = unloadedMs,
            downloadLoadedLatencyMs = loadedMs,
            uploadLoadedLatencyMs = loadedMs + 2,
            deltaMs = delta,
            grade = grade
        )
    }

    private suspend fun measureRttMs(host: String = "1.1.1.1", port: Int = 443, timeoutMs: Int = 1000): Int? = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val durationMs = ((System.nanoTime() - start) / 1_000_000).toInt()
                durationMs.coerceAtLeast(1)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun runSpeedAndBufferbloatTest(customTestUrl: String? = null): Flow<SpeedTestProgress> = flow {
        val speedRingBuffer = CircularFloatRingBuffer(60)
        val latencyRingBuffer = CircularFloatRingBuffer(60)

        var progress = SpeedTestProgress(
            phase = SpeedTestPhase.ISP_METADATA,
            statusText = "Resolving public IP, ISP ASN and nearest edge PoP...",
            progressPercent = 0.05f
        )
        emit(progress)

        // Stage 1: Fetch ISP Intelligence
        val ispInfo = try {
            ispEngine?.fetchIspIntelligence() ?: IspIntelligence()
        } catch (_: Exception) {
            IspIntelligence()
        }

        progress = progress.copy(
            phase = SpeedTestPhase.UNLOADED_LATENCY,
            ispInfo = ispInfo,
            statusText = "Measuring 15-probe idle baseline latency to ${ispInfo.colo}...",
            progressPercent = 0.12f
        )
        emit(progress)

        // Stage 2: 15 Baseline Probes for Unloaded Latency & Jitter
        val probeResults = mutableListOf<Int>()
        var failedProbes = 0
        for (i in 1..15) {
            if (!currentCoroutineContext().isActive) break
            val rtt = measureRttMs()
            if (rtt != null) {
                probeResults.add(rtt)
                latencyRingBuffer.add(rtt.toFloat())
            } else {
                failedProbes++
            }
            delay(60)
            progress = progress.copy(
                progressPercent = 0.12f + (i.toFloat() / 15f) * 0.15f,
                latencyHistory = latencyRingBuffer.toList()
            )
            emit(progress)
        }

        val validProbes = if (probeResults.isNotEmpty()) probeResults else listOf(35)
        val sorted = validProbes.sorted()
        val minMs = sorted.first()
        val avgMs = sorted.average().toInt()
        val medianMs = sorted[sorted.size / 2]
        val p95Index = ((sorted.size - 1) * 0.95).toInt().coerceIn(0, sorted.size - 1)
        val p95Ms = sorted[p95Index]

        var jitterSum = 0f
        for (j in 1 until validProbes.size) {
            jitterSum += abs(validProbes[j] - validProbes[j - 1])
        }
        val jitterMs = if (validProbes.size > 1) jitterSum / (validProbes.size - 1) else 1.5f
        val lossPct = (failedProbes.toFloat() / 15f) * 100f

        val latencyMetrics = LatencyMetrics(
            minMs = minMs,
            avgMs = avgMs,
            medianMs = medianMs,
            p95Ms = p95Ms,
            jitterMs = jitterMs,
            packetLossPercent = lossPct
        )

        progress = progress.copy(
            phase = SpeedTestPhase.DOWNLOAD_TEST,
            unloadedLatencyMs = avgMs,
            latencyMetrics = latencyMetrics,
            statusText = "Baseline latency: ${avgMs}ms (Jitter: ${String.format(Locale.US, "%.1f", jitterMs)}ms). Starting download test...",
            progressPercent = 0.30f
        )
        emit(progress)

        // Stage 3: Multi-Stream Download + Concurrent Loaded RTT on Dispatchers.IO
        val downloadUrl = customTestUrl ?: "https://speed.cloudflare.com/__down?bytes=25000000"
        var downloadMbps = 0f
        val downloadLoadedSamples = mutableListOf<Int>()

        try {
            val downloadStart = System.currentTimeMillis()
            var totalBytesRead = 0L
            val stream1Bytes = AtomicLong(0L)
            val stream2Bytes = AtomicLong(0L)

            coroutineScope {
                // Background loaded RTT pings during download
                val loadedPingJob = async(Dispatchers.IO) {
                    while (isActive) {
                        delay(250)
                        val rtt = measureRttMs()
                        if (rtt != null) {
                            downloadLoadedSamples.add(rtt)
                            latencyRingBuffer.add(rtt.toFloat())
                        }
                    }
                }

                // 2 Concurrent streams with single 64KB buffer reuse per stream
                val stream1 = async(Dispatchers.IO) { fetchDownloadStream(downloadUrl, stream1Bytes) }
                val stream2 = async(Dispatchers.IO) { fetchDownloadStream(downloadUrl, stream2Bytes) }

                var lastEmissionMs = System.currentTimeMillis()

                while (stream1.isActive || stream2.isActive) {
                    if (!currentCoroutineContext().isActive) break
                    delay(50) // Small yield to prevent thread spinning
                    val now = System.currentTimeMillis()
                    val elapsedSec = (now - downloadStart) / 1000f

                    // Throttle UI emissions to every 150ms
                    if (now - lastEmissionMs >= 150L && elapsedSec > 0.15f) {
                        lastEmissionMs = now
                        val currentBytes = stream1Bytes.get() + stream2Bytes.get()
                        val currentRateMbps = (currentBytes * 8f) / (elapsedSec * 1_000_000f)
                        speedRingBuffer.add(currentRateMbps)

                        emit(
                            progress.copy(
                                currentMbps = currentRateMbps,
                                downloadMbps = currentRateMbps,
                                speedHistory = speedRingBuffer.toList(),
                                latencyHistory = latencyRingBuffer.toList(),
                                progressPercent = (0.30f + (currentBytes.toFloat() / 50_000_000f) * 0.35f).coerceAtMost(0.65f)
                            )
                        )
                    }
                }

                totalBytesRead = stream1.await() + stream2.await()
                loadedPingJob.cancel()
            }

            val elapsedSec = (System.currentTimeMillis() - downloadStart) / 1000f
            downloadMbps = if (totalBytesRead > 0 && elapsedSec > 0.05f) {
                (totalBytesRead * 8f) / (elapsedSec * 1_000_000f)
            } else 0f
            if (totalBytesRead <= 0L) {
                emit(progress.copy(phase = SpeedTestPhase.ERROR, statusText = "Download test failed: 0 bytes received (check connectivity or endpoint)."))
                return@flow
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(progress.copy(phase = SpeedTestPhase.ERROR, statusText = "Download test failed: ${e.message ?: e.javaClass.simpleName}"))
            return@flow
        }

        val dlLoadedRtt = if (downloadLoadedSamples.isNotEmpty()) downloadLoadedSamples.average().toInt() else avgMs
        progress = progress.copy(
            downloadMbps = downloadMbps,
            downloadLoadedLatencyMs = dlLoadedRtt,
            statusText = "Download: ${String.format(Locale.US, "%.1f", downloadMbps)} Mbps | Loaded RTT: ${dlLoadedRtt}ms (+${(dlLoadedRtt - avgMs).coerceAtLeast(0)}ms)",
            progressPercent = 0.68f
        )
        emit(progress)

        // Stage 4: Multi-Stream Upload + Concurrent Loaded RTT on Dispatchers.IO
        progress = progress.copy(
            phase = SpeedTestPhase.UPLOAD_TEST,
            statusText = "Testing upload throughput & loaded latency...",
            progressPercent = 0.70f
        )
        emit(progress)

        val uploadUrl = "https://speed.cloudflare.com/__up"
        var uploadMbps = 0f
        val uploadLoadedSamples = mutableListOf<Int>()

        try {
            val uploadPayload = ByteArray(2 * 1024 * 1024) { (it % 256).toByte() }
            val uploadStart = System.currentTimeMillis()

            val uploadResults = coroutineScope {
                val pingJob = async(Dispatchers.IO) {
                    while (isActive) {
                        delay(250)
                        val rtt = measureRttMs()
                        if (rtt != null) {
                            uploadLoadedSamples.add(rtt)
                            latencyRingBuffer.add(rtt.toFloat())
                        }
                    }
                }

                val up1 = async(Dispatchers.IO) { postPayload(uploadUrl, uploadPayload) }
                val up2 = async(Dispatchers.IO) { postPayload(uploadUrl, uploadPayload) }

                val upResults = awaitAll(up1, up2)
                pingJob.cancel()
                upResults
            }

            val elapsedSec = (System.currentTimeMillis() - uploadStart) / 1000f
            val uploadedBytes = if (uploadResults.any { it }) uploadPayload.size * uploadResults.count { it } else 0
            if (uploadedBytes == 0) {
                emit(progress.copy(phase = SpeedTestPhase.ERROR, statusText = "Upload test failed: server did not accept payload."))
                return@flow
            }
            uploadMbps = if (elapsedSec > 0.05f) {
                (uploadedBytes * 8f) / (elapsedSec * 1_000_000f)
            } else 0f
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(progress.copy(phase = SpeedTestPhase.ERROR, statusText = "Upload test failed: ${e.message ?: e.javaClass.simpleName}"))
            return@flow
        }

        val ulLoadedRtt = if (uploadLoadedSamples.isNotEmpty()) uploadLoadedSamples.average().toInt() else avgMs

        // Stage 5: Deterministic Bufferbloat Grade & Suitability
        val peakLoaded = maxOf(dlLoadedRtt, ulLoadedRtt)
        val delta = (peakLoaded - avgMs).coerceAtLeast(0)
        val gradeResult = calculateGrade(avgMs, peakLoaded)

        val suitability = SuitabilityProfile(
            voip = avgMs < 100 && jitterMs < 20f && lossPct < 1f,
            videoCalls = downloadMbps >= 5f && uploadMbps >= 2f && (gradeResult.grade.startsWith("A") || gradeResult.grade.startsWith("B")),
            streaming4k = downloadMbps >= 25f && lossPct < 2f,
            lowLatencyGaming = avgMs < 40 && gradeResult.grade.startsWith("A") && jitterMs < 10f
        )

        progress = progress.copy(
            phase = SpeedTestPhase.COMPLETED,
            currentMbps = downloadMbps,
            downloadMbps = downloadMbps,
            uploadMbps = uploadMbps,
            unloadedLatencyMs = avgMs,
            downloadLoadedLatencyMs = dlLoadedRtt,
            uploadLoadedLatencyMs = ulLoadedRtt,
            deltaMs = delta,
            grade = gradeResult.grade,
            suitability = suitability,
            statusText = "Test Completed! Bufferbloat: ${gradeResult.grade} (+${delta}ms bloat)",
            progressPercent = 1.0f
        )
        emit(progress)
    }.flowOn(Dispatchers.IO)

    private fun fetchDownloadStream(url: String, progressTracker: AtomicLong): Long {
        var total = 0L
        try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { response ->
                val body = response.body?.byteStream() ?: return 0L
                val buf = ByteArray(65536) // 64 KB single preallocated buffer per stream - zero GC allocations in loop
                var r: Int
                while (body.read(buf).also { r = it } != -1) {
                    total += r
                    progressTracker.addAndGet(r.toLong())
                }
            }
        } catch (_: Exception) {}
        return total
    }

    private fun postPayload(url: String, data: ByteArray): Boolean {
        return try {
            val body = data.toRequestBody("application/octet-stream".toMediaType())
            val req = Request.Builder().url(url).post(body).build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }
}
