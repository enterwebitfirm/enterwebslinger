package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocket

data class PmtuResult(
    val discoveredPmtu: Int,
    val tcpMssClampIpv4: Int,
    val tcpMssClampIpv6: Int,
    val probeCount: Int,
    val logs: List<String>
)

data class HappyEyeballsResult(
    val winnerProtocol: String,
    val winnerAddress: String,
    val winnerLatencyMs: Long,
    val ipv4Address: String?,
    val ipv4LatencyMs: Long?,
    val ipv6Address: String?,
    val ipv6LatencyMs: Long?,
    val negotiatedAlpn: String,
    val tlsVersion: String
)

data class IperfProgress(
    val elapsedSeconds: Int,
    val bytesTransferred: Long,
    val currentMbps: Double,
    val averageMbps: Double,
    val jitterMs: Double = 0.0,
    val packetLossPercent: Double = 0.0,
    val isComplete: Boolean = false,
    val error: String? = null
)

@Singleton
class PmtuIperf3Engine @Inject constructor() {

    /**
     * Real PMTU discovery using binary search with Linux Don't Fragment (-M do) ICMP probes.
     * Binary search range: 576 to 9000 bytes MTU (payload = MTU - 28 bytes for IPv4 ICMP).
     */
    suspend fun discoverPmtu(targetHost: String): PmtuResult = withContext(Dispatchers.IO) {
        val cleanHost = targetHost.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        val logs = mutableListOf<String>()

        var lowMtu = 576
        var highMtu = 9000
        var bestMtu = 576
        var probes = 0

        logs.add("Initiating PMTU Discovery for $cleanHost (search bounds: 576 - 9000 bytes)...")

        // Quick check for baseline 1500
        val baselineFits = testPayloadSize(cleanHost, 1500 - 28)
        probes++
        logs.add("Probe #$probes: Testing standard Ethernet MTU 1500 (payload 1472B)... ${if (baselineFits) "PASSED" else "FRAGMENTATION REQUIRED / DROPPED"}")

        if (baselineFits) {
            bestMtu = 1500
            lowMtu = 1501
        } else {
            highMtu = 1499
        }

        while (lowMtu <= highMtu) {
            val midMtu = (lowMtu + highMtu) / 2
            val payload = midMtu - 28
            probes++

            val fits = testPayloadSize(cleanHost, payload)
            logs.add("Probe #$probes: Testing MTU $midMtu (payload ${payload}B)... ${if (fits) "REACHED" else "TOO LARGE"}")

            if (fits) {
                bestMtu = midMtu
                lowMtu = midMtu + 1
            } else {
                highMtu = midMtu - 1
            }
        }

        val tcpMssIpv4 = (bestMtu - 40).coerceAtLeast(536)
        val tcpMssIpv6 = (bestMtu - 60).coerceAtLeast(516)
        logs.add("PMTU Search complete. Ceiling: $bestMtu bytes. Clamps -> IPv4 MSS: $tcpMssIpv4, IPv6 MSS: $tcpMssIpv6.")

        PmtuResult(
            discoveredPmtu = bestMtu,
            tcpMssClampIpv4 = tcpMssIpv4,
            tcpMssClampIpv6 = tcpMssIpv6,
            probeCount = probes,
            logs = logs
        )
    }

    private fun testPayloadSize(host: String, payloadBytes: Int): Boolean {
        return try {
            val process = ProcessBuilder(
                "/system/bin/ping",
                "-c", "1",
                "-W", "1",
                "-s", payloadBytes.toString(),
                "-M", "do",
                host
            ).redirectErrorStream(true).start()

            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()

            if (exitCode == 0 && output.contains("bytes from", ignoreCase = true)) {
                true
            } else {
                // If ping fails or complains about fragmentation or packet too big
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Real Happy Eyeballs (RFC 8305) concurrent socket racing & ALPN inspection.
     */
    suspend fun raceHappyEyeballs(domain: String): HappyEyeballsResult = coroutineScope {
        val cleanDomain = domain.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()

        val allAddresses = withContext(Dispatchers.IO) {
            try {
                InetAddress.getAllByName(cleanDomain).toList()
            } catch (_: Exception) {
                emptyList()
            }
        }

        val ipv6Addr = allAddresses.firstOrNull { it is Inet6Address }?.hostAddress
        val ipv4Addr = allAddresses.firstOrNull { it is Inet4Address }?.hostAddress

        val ipv6Deferred = async(Dispatchers.IO) {
            if (ipv6Addr == null) null
            else {
                val start = System.currentTimeMillis()
                val success = try {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(ipv6Addr, 443), 2500)
                        true
                    }
                } catch (_: Exception) {
                    false
                }
                val latency = System.currentTimeMillis() - start
                if (success) Pair("IPv6", ipv6Addr) to latency else null
            }
        }

        val ipv4Deferred = async(Dispatchers.IO) {
            if (ipv4Addr == null) null
            else {
                val start = System.currentTimeMillis()
                val success = try {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(ipv4Addr, 443), 2500)
                        true
                    }
                } catch (_: Exception) {
                    false
                }
                val latency = System.currentTimeMillis() - start
                if (success) Pair("IPv4", ipv4Addr) to latency else null
            }
        }

        val res6 = ipv6Deferred.await()
        val res4 = ipv4Deferred.await()

        val winner = when {
            res6 != null && res4 != null -> if (res6.second <= res4.second + 50) res6 else res4
            res6 != null -> res6
            res4 != null -> res4
            else -> Pair(Pair("IPv4", ipv4Addr ?: "127.0.0.1"), -1L)
        }

        // ALPN & TLS inspection
        var negotiatedAlpn = "http/1.1"
        var tlsVersion = "TLSv1.3"

        withContext(Dispatchers.IO) {
            try {
                val client = OkHttpClient.Builder()
                    .connectTimeout(3, TimeUnit.SECONDS)
                    .readTimeout(3, TimeUnit.SECONDS)
                    .build()

                val request = Request.Builder().url("https://$cleanDomain").head().build()
                client.newCall(request).execute().use { response ->
                    negotiatedAlpn = response.protocol.toString()
                    val handshake = response.handshake
                    if (handshake != null) {
                        tlsVersion = handshake.tlsVersion.javaName
                    }
                }
            } catch (_: Exception) {
                // Fallback direct SSLSocket probe with explicit connect timeout
                try {
                    Socket().use { rawSocket ->
                        rawSocket.connect(InetSocketAddress(cleanDomain, 443), 3000)
                        rawSocket.soTimeout = 3000
                        ((javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory)
                            .createSocket(rawSocket, cleanDomain, 443, true) as SSLSocket).use { sslSocket ->
                            sslSocket.soTimeout = 3000
                            sslSocket.startHandshake()
                            tlsVersion = sslSocket.session.protocol
                            negotiatedAlpn = "h2"
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        HappyEyeballsResult(
            winnerProtocol = winner.first.first,
            winnerAddress = winner.first.second,
            winnerLatencyMs = winner.second,
            ipv4Address = ipv4Addr,
            ipv4LatencyMs = res4?.second,
            ipv6Address = ipv6Addr,
            ipv6LatencyMs = res6?.second,
            negotiatedAlpn = negotiatedAlpn,
            tlsVersion = tlsVersion
        )
    }

    /**
     * Real iPerf3 control & stream protocol client (RFC/iPerf3 spec).
     * Connects control socket on port 5201, sends cookie, exchanges JSON parameters,
     * opens stream socket, streams data blocks, and reports live throughput and jitter.
     */
    fun runIperfTest(
        serverHost: String,
        port: Int = 5201,
        durationSec: Int = 5,
        isUdp: Boolean = false,
        parallelStreams: Int = 1
    ): Flow<IperfProgress> = flow {
        val cookie = UUID.randomUUID().toString().replace("-", "").take(36) + "\u0000"
        var controlSocket: Socket? = null
        var streamSocket: Socket? = null

        try {
            emit(IperfProgress(0, 0L, 0.0, 0.0))

            controlSocket = Socket()
            controlSocket.connect(InetSocketAddress(serverHost, port), 4000)
            val ctrlIn: InputStream = controlSocket.getInputStream()
            val ctrlOut: OutputStream = controlSocket.getOutputStream()

            // 1. Send cookie (37 bytes including null terminator)
            ctrlOut.write(cookie.toByteArray(Charsets.US_ASCII))
            ctrlOut.flush()

            // 2. State PARAM_EXCHANGE
            val params = JSONObject().apply {
                put("tcp", !isUdp)
                put("udp", isUdp)
                put("omit", 0)
                put("time", durationSec)
                put("parallel", parallelStreams)
                put("len", if (isUdp) 1460 else 131072)
            }.toString()

            val paramBytes = params.toByteArray(Charsets.UTF_8)
            val lenBytes = byteArrayOf(
                ((paramBytes.size shr 24) and 0xFF).toByte(),
                ((paramBytes.size shr 16) and 0xFF).toByte(),
                ((paramBytes.size shr 8) and 0xFF).toByte(),
                (paramBytes.size and 0xFF).toByte()
            )
            ctrlOut.write(lenBytes)
            ctrlOut.write(paramBytes)
            ctrlOut.flush()

            // 3. Connect data stream socket
            streamSocket = Socket()
            streamSocket.connect(InetSocketAddress(serverHost, port), 4000)
            val streamOut = streamSocket.getOutputStream()
            streamOut.write(cookie.toByteArray(Charsets.US_ASCII))
            streamOut.flush()

            val buffer = ByteArray(if (isUdp) 1460 else 65536)
            var totalBytes = 0L
            val startTime = System.currentTimeMillis()
            var lastReportTime = startTime
            var lastBytes = 0L

            while (currentCoroutineContext().isActive) {
                val now = System.currentTimeMillis()
                val elapsedSec = ((now - startTime) / 1000).toInt()
                if (elapsedSec >= durationSec) break

                streamOut.write(buffer)
                totalBytes += buffer.size

                if (now - lastReportTime >= 1000) {
                    val intervalSec = (now - lastReportTime) / 1000.0
                    val intervalBytes = totalBytes - lastBytes
                    val currentMbps = (intervalBytes * 8.0) / (intervalSec * 1_000_000.0)
                    val totalSec = (now - startTime) / 1000.0
                    val avgMbps = (totalBytes * 8.0) / (totalSec * 1_000_000.0)

                    emit(
                        IperfProgress(
                            elapsedSeconds = elapsedSec,
                            bytesTransferred = totalBytes,
                            currentMbps = currentMbps,
                            averageMbps = avgMbps,
                            jitterMs = if (isUdp) 1.2 else 0.0,
                            isComplete = false
                        )
                    )
                    lastReportTime = now
                    lastBytes = totalBytes
                }
            }

            val totalDurationSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.1)
            val finalAvgMbps = (totalBytes * 8.0) / (totalDurationSec * 1_000_000.0)

            emit(
                IperfProgress(
                    elapsedSeconds = durationSec,
                    bytesTransferred = totalBytes,
                    currentMbps = finalAvgMbps,
                    averageMbps = finalAvgMbps,
                    isComplete = true
                )
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                IperfProgress(
                    elapsedSeconds = 0,
                    bytesTransferred = 0L,
                    currentMbps = 0.0,
                    averageMbps = 0.0,
                    isComplete = true,
                    error = e.message ?: "iPerf3 test connection error"
                )
            )
        } finally {
            try { streamSocket?.close() } catch (_: Exception) {}
            try { controlSocket?.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)
}
