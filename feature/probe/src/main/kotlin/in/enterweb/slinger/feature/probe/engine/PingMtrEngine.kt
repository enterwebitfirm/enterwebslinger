package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

data class PingResult(
    val seq: Int,
    val ttl: Int,
    val timeMs: Float,
    val fromHost: String,
    val isTimeout: Boolean = false,
    val protocol: String = "ICMP"
)

data class PingSummary(
    val transmitted: Int,
    val received: Int,
    val lossPercent: Float,
    val minMs: Float,
    val avgMs: Float,
    val maxMs: Float,
    val stdDevMs: Float,
    val jitterMs: Float = 0f,
    val mode: PingMode
)

data class MtrHopStats(
    val hop: Int,
    val ip: String,
    val host: String = ip,
    val sent: Int,
    val received: Int,
    val lossPercent: Float,
    val minMs: Float,
    val avgMs: Float,
    val maxMs: Float,
    val stdDevMs: Float,
    val lastMs: Float = 0f,
    val jitterMs: Float = 0f,
    val isRateLimited: Boolean = false,
    val isDownstreamLoss: Boolean = false,
    val isDestination: Boolean = false
)

enum class PingMode { ICMP, TCP_FALLBACK, HTTP_HEAD }

class WelfordAccumulator {
    var count: Int = 0
        private set
    var mean: Double = 0.0
        private set
    var min: Double = Double.MAX_VALUE
        private set
    var max: Double = 0.0
        private set
    private var m2: Double = 0.0
    private var lastValue: Double = 0.0
    var jitter: Double = 0.0
        private set

    fun update(value: Double) {
        if (count > 0) {
            val deltaJitter = Math.abs(value - lastValue)
            jitter += (deltaJitter - jitter) / 16.0
        }
        lastValue = value

        count++
        val delta = value - mean
        mean += delta / count
        val delta2 = value - mean
        m2 += delta * delta2
        if (value < min) min = value
        if (value > max) max = value
    }

    fun variance(): Double = if (count > 1) m2 / (count - 1) else 0.0
    fun stdDev(): Double = sqrt(variance())

    fun toSummary(transmitted: Int, mode: PingMode): PingSummary {
        return PingSummary(
            transmitted = transmitted,
            received = count,
            lossPercent = if (transmitted > 0) ((transmitted - count).toFloat() / transmitted) * 100f else 0f,
            minMs = if (count > 0) min.toFloat() else 0f,
            avgMs = if (count > 0) mean.toFloat() else 0f,
            maxMs = if (count > 0) max.toFloat() else 0f,
            stdDevMs = stdDev().toFloat(),
            jitterMs = jitter.toFloat(),
            mode = mode
        )
    }
}

@Singleton
class PingMtrEngine @Inject constructor() {

    companion object {
        val PING_LINE_REGEX = Regex(
            """(\d+)\s+bytes\s+from\s+([^:]+):\s+icmp_seq=(\d+)\s+ttl=(\d+)\s+time=([\d.]+)\s+ms""",
            RegexOption.IGNORE_CASE
        )
        val TIMEOUT_REGEX = Regex("""no answer yet for icmp_seq=(\d+)""", RegexOption.IGNORE_CASE)
        val TIME_EXCEEDED_REGEX = Regex(
            """From\s+([^\s:]+).*Time to live exceeded""",
            RegexOption.IGNORE_CASE
        )
        val TOYBOX_TIME_EXCEEDED_REGEX = Regex(
            """From\s+([^\s:]+):\s+icmp_seq=\d+.*Time to live exceeded""",
            RegexOption.IGNORE_CASE
        )
        val TIME_MS_REGEX = Regex("""time=([\d.]+)\s*ms""", RegexOption.IGNORE_CASE)
    }

    private val rDnsCache = ConcurrentHashMap<String, String>()

    fun isValidTarget(target: String): Boolean {
        if (target.isBlank()) return false
        val clean = target.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        val ipv4Regex = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        if (ipv4Regex.matches(clean)) {
            return clean.split(".").all { it.toIntOrNull() in 0..255 }
        }
        val ipv6Regex = Regex("""^[0-9a-fA-F:]+$""")
        if (clean.contains(":") && ipv6Regex.matches(clean)) {
            return true
        }
        val hostnameRegex = Regex("""^[a-zA-Z0-9]([a-zA-Z0-9\-]*[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9\-]*[a-zA-Z0-9])?)*$""")
        return hostnameRegex.matches(clean) && clean.length <= 253
    }

    suspend fun resolveTargetIp(target: String): Pair<String, Boolean>? = withContext(Dispatchers.IO) {
        val clean = target.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        try {
            val address = InetAddress.getByName(clean)
            val ip = address.hostAddress ?: clean
            val isIpv6 = address is Inet6Address
            Pair(ip, isIpv6)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveReverseDns(ip: String): String = withContext(Dispatchers.IO) {
        if (ip == "*" || ip.isBlank()) return@withContext ip
        rDnsCache.getOrPut(ip) {
            try {
                val addr = InetAddress.getByName(ip)
                val canonical = addr.canonicalHostName
                if (canonical.isNotBlank() && canonical != ip) canonical else ip
            } catch (_: Exception) {
                ip
            }
        }
    }

    fun calculateWelfordStats(
        hop: Int,
        ip: String,
        host: String,
        samples: List<Float>,
        accumulator: WelfordAccumulator,
        isDestination: Boolean = false
    ): MtrHopStats {
        val sent = samples.size
        val received = accumulator.count
        val lossPercent = if (sent > 0) ((sent - received).toFloat() / sent) * 100f else 0f
        val last = samples.lastOrNull { it >= 0f } ?: 0f

        return MtrHopStats(
            hop = hop,
            ip = ip,
            host = host,
            sent = sent,
            received = received,
            lossPercent = lossPercent,
            minMs = if (received > 0) accumulator.min.toFloat() else 0f,
            avgMs = if (received > 0) accumulator.mean.toFloat() else 0f,
            maxMs = if (received > 0) accumulator.max.toFloat() else 0f,
            stdDevMs = if (received > 0) accumulator.stdDev().toFloat() else 0f,
            jitterMs = if (received > 0) accumulator.jitter.toFloat() else 0f,
            lastMs = last,
            isDestination = isDestination
        )
    }

    fun calculateWelfordStats(hop: Int, ip: String, samples: List<Float>): MtrHopStats {
        val acc = WelfordAccumulator()
        samples.forEach { if (it >= 0f) acc.update(it.toDouble()) }
        return calculateWelfordStats(hop, ip, ip, samples, acc)
    }

    fun directPingProbe(ip: String, isIpv6: Boolean): Float {
        val startNanos = System.nanoTime()
        return try {
            val cmd = if (isIpv6) {
                listOf("/system/bin/ping", "-6", "-n", "-c", "1", "-W", "1", ip)
            } else {
                listOf("/system/bin/ping", "-n", "-c", "1", "-W", "1", ip)
            }
            val process = ProcessBuilder(cmd).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()

            val match = TIME_MS_REGEX.find(output)
            if (match != null) {
                match.groupValues[1].toFloatOrNull() ?: ((System.nanoTime() - startNanos) / 1_000_000f)
            } else {
                ((System.nanoTime() - startNanos) / 1_000_000f)
            }
        } catch (_: Exception) {
            -1f
        }
    }

    // Ping Stream implementation for Ping Tab
    fun pingStream(target: String, count: Int): Flow<PingResult> = flow {
        val cleanHost = target.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        val isIpv6 = cleanHost.contains(":")

        val cmd = if (isIpv6) {
            listOf("/system/bin/ping", "-6", "-n", "-c", count.toString(), "-W", "2", cleanHost)
        } else {
            listOf("/system/bin/ping", "-n", "-c", count.toString(), "-W", "2", cleanHost)
        }

        val process = ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .start()

        try {
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (currentCoroutineContext().isActive) {
                    line = reader.readLine() ?: break

                    val matchResult = PING_LINE_REGEX.find(line)
                    if (matchResult != null) {
                        val groups = matchResult.groupValues
                        emit(
                            PingResult(
                                seq = groups[3].toInt(),
                                ttl = groups[4].toInt(),
                                timeMs = groups[5].toFloat(),
                                fromHost = groups[2].trim(),
                                protocol = "ICMP"
                            )
                        )
                        continue
                    }

                    val timeoutMatch = TIMEOUT_REGEX.find(line)
                    if (timeoutMatch != null) {
                        emit(
                            PingResult(
                                seq = timeoutMatch.groupValues[1].toInt(),
                                ttl = 0,
                                timeMs = -1f,
                                fromHost = cleanHost,
                                isTimeout = true,
                                protocol = "ICMP"
                            )
                        )
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            process.destroyForcibly()
        }
    }.flowOn(Dispatchers.IO)

    fun tcpPingStream(target: String, port: Int, count: Int): Flow<PingResult> = flow {
        val cleanHost = target.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        for (seq in 1..count) {
            if (!currentCoroutineContext().isActive) break
            val startNanos = System.nanoTime()
            var timeMs = -1f
            var isTimeout = false
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(cleanHost, port), 2000)
                    timeMs = (System.nanoTime() - startNanos) / 1_000_000f
                }
            } catch (_: Exception) {
                isTimeout = true
                timeMs = -1f
            }
            emit(
                PingResult(
                    seq = seq,
                    ttl = 0,
                    timeMs = timeMs,
                    fromHost = "$cleanHost:$port",
                    isTimeout = isTimeout,
                    protocol = "TCP"
                )
            )
            delay(300)
        }
    }.flowOn(Dispatchers.IO)

    fun httpPingStream(urlStr: String, count: Int): Flow<PingResult> = flow {
        val targetUrl = if (!urlStr.startsWith("http://") && !urlStr.startsWith("https://")) {
            "https://$urlStr"
        } else urlStr

        for (seq in 1..count) {
            if (!currentCoroutineContext().isActive) break
            val startNanos = System.nanoTime()
            var timeMs = -1f
            var isTimeout = false
            var conn: HttpURLConnection? = null
            try {
                conn = URL(targetUrl).openConnection() as HttpURLConnection
                conn.requestMethod = "HEAD"
                conn.connectTimeout = 3000
                conn.readTimeout = 3000
                conn.instanceFollowRedirects = false
                conn.responseCode
                timeMs = (System.nanoTime() - startNanos) / 1_000_000f
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                isTimeout = true
                timeMs = -1f
            } finally {
                conn?.disconnect()
            }
            emit(
                PingResult(
                    seq = seq,
                    ttl = 0,
                    timeMs = timeMs,
                    fromHost = targetUrl,
                    isTimeout = isTimeout,
                    protocol = if (targetUrl.startsWith("https")) "HTTPS" else "HTTP"
                )
            )
            delay(300)
        }
    }.flowOn(Dispatchers.IO)

    // Continuous Real Unrooted Hop Discovery & Welford MTR Engine
    fun continuousMtrFlow(target: String, maxHops: Int = 30): Flow<List<MtrHopStats>> = flow {
        val resolved = resolveTargetIp(target)
        if (resolved == null) {
            error("Cannot resolve target hostname '$target' to IPv4 or IPv6 address.")
        }

        val (targetIp, isIpv6) = resolved
        val hopIps = mutableMapOf<Int, String>()
        val hopAccumulators = mutableMapOf<Int, WelfordAccumulator>()
        val hopSamples = mutableMapOf<Int, MutableList<Float>>()

        var round = 0
        var destinationHop = -1

        while (currentCoroutineContext().isActive) {
            round++
            val effectiveMaxHops = if (destinationHop > 0) destinationHop else maxHops
            var consecutiveTimeouts = 0

            for (ttl in 1..effectiveMaxHops) {
                if (!currentCoroutineContext().isActive) break

                val acc = hopAccumulators.getOrPut(ttl) { WelfordAccumulator() }
                val samples = hopSamples.getOrPut(ttl) { mutableListOf() }

                val startNanos = System.nanoTime()
                var currentHopIp = hopIps[ttl] ?: "*"
                var sampleMs = -1f
                var isDest = false

                try {
                    val cmd = if (isIpv6) {
                        listOf("/system/bin/ping", "-6", "-n", "-c", "1", "-t", ttl.toString(), "-W", "2", targetIp)
                    } else {
                        listOf("/system/bin/ping", "-n", "-c", "1", "-t", ttl.toString(), "-W", "2", targetIp)
                    }

                    val process = ProcessBuilder(cmd)
                        .redirectErrorStream(true)
                        .start()

                    val output = process.inputStream.bufferedReader().use { it.readText() }
                    process.waitFor()

                    val elapsedMs = (System.nanoTime() - startNanos) / 1_000_000f

                    val timeExceededMatch = TIME_EXCEEDED_REGEX.find(output) ?: TOYBOX_TIME_EXCEEDED_REGEX.find(output)
                    val directMatch = PING_LINE_REGEX.find(output)

                    when {
                        directMatch != null -> {
                            currentHopIp = directMatch.groupValues[2].trim()
                            hopIps[ttl] = currentHopIp
                            sampleMs = directMatch.groupValues[5].toFloatOrNull() ?: elapsedMs
                            isDest = true
                            destinationHop = ttl
                            consecutiveTimeouts = 0
                        }
                        timeExceededMatch != null -> {
                            currentHopIp = timeExceededMatch.groupValues[1].trim()
                            hopIps[ttl] = currentHopIp
                            consecutiveTimeouts = 0

                            // Critical Android RTT Fix:
                            val embeddedTime = TIME_MS_REGEX.find(output)
                            sampleMs = if (embeddedTime != null) {
                                embeddedTime.groupValues[1].toFloatOrNull() ?: elapsedMs
                            } else {
                                val directMs = directPingProbe(currentHopIp, isIpv6)
                                if (directMs > 0) directMs else elapsedMs
                            }
                        }
                        else -> {
                            sampleMs = -1f
                            consecutiveTimeouts++
                        }
                    }
                } catch (_: Exception) {
                    sampleMs = -1f
                    consecutiveTimeouts++
                }

                if (sampleMs >= 0f) {
                    acc.update(sampleMs.toDouble())
                }
                samples.add(sampleMs)

                // Early break if 5 consecutive timeouts occurred past destination
                if (destinationHop > 0 && ttl > destinationHop) break
                if (destinationHop <= 0 && consecutiveTimeouts >= 5 && ttl > 8) break
            }

            // Compute current round hop stats with rate-limiting & downstream loss analysis
            val currentHopList = mutableListOf<MtrHopStats>()
            val maxObservedHop = if (destinationHop > 0) destinationHop else (hopSamples.keys.maxOrNull() ?: 1)

            for (ttl in 1..maxObservedHop) {
                val ip = hopIps[ttl] ?: "*"
                val acc = hopAccumulators[ttl] ?: WelfordAccumulator()
                val samples = hopSamples[ttl] ?: emptyList()
                val host = resolveReverseDns(ip)
                val isDest = (ttl == destinationHop)

                currentHopList.add(
                    calculateWelfordStats(
                        hop = ttl,
                        ip = ip,
                        host = host,
                        samples = samples,
                        accumulator = acc,
                        isDestination = isDest
                    )
                )
            }

            // Analyze rate-limiting vs true downstream loss
            val analyzedList = analyzeLossPropagation(currentHopList, destinationHop)
            emit(analyzedList)

            delay(1000L) // Continuous 1s interval
        }
    }.flowOn(Dispatchers.IO)

    fun analyzeLossPropagation(hops: List<MtrHopStats>, destinationHop: Int): List<MtrHopStats> {
        if (hops.isEmpty()) return hops

        val destLoss = hops.firstOrNull { it.hop == destinationHop }?.lossPercent ?: hops.last().lossPercent

        return hops.mapIndexed { idx, hop ->
            if (hop.lossPercent > 0f) {
                // Check if subsequent hops have significantly lower loss
                val subsequentHops = hops.drop(idx + 1).filter { it.received > 0 }
                val subsequentMinLoss = subsequentHops.minOfOrNull { it.lossPercent } ?: destLoss

                val isRateLimited = subsequentHops.isNotEmpty() && (hop.lossPercent > subsequentMinLoss + 5f) && (destLoss < hop.lossPercent - 5f)
                val isDownstream = (destLoss >= hop.lossPercent - 5f) && destLoss > 0f

                hop.copy(
                    isRateLimited = isRateLimited,
                    isDownstreamLoss = isDownstream
                )
            } else {
                hop
            }
        }
    }
}
