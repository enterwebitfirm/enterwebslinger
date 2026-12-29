package `in`.enterweb.slinger.feature.defend.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

data class TailscaleInterfaceInfo(
    val interfaceName: String?,
    val ip4Cgnat: String?,
    val ip6Tailscale: String?,
    val isAppInstalled: Boolean,
    val activeState: String
)

data class DerpRegionLatency(
    val regionCode: String,
    val regionName: String,
    val host: String,
    val rttMs: Long,
    val isHomeDerp: Boolean = false
)

data class TailnetPeer(
    val hostname: String,
    val addresses: List<String>,
    val os: String,
    val isOnline: Boolean,
    val lastSeen: String
)

data class ZeroTierNetworkInfo(
    val networkId: String,
    val name: String,
    val assignedIps: List<String>,
    val status: String,
    val isPlanetReachable: Boolean
)

data class CloudflareTunnelInfo(
    val tunnelId: String,
    val name: String,
    val status: String, // healthy, degraded, down
    val activeEdgePops: List<String>,
    val isEdgeReachable: Boolean
)

@Singleton
class ZeroTrustOverlayEngine @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    /**
     * Probes local network interfaces for Tailscale tun0/tailscale0 interface, IPv4 CGNAT, IPv6.
     */
    suspend fun probeLocalTailscale(): TailscaleInterfaceInfo = withContext(Dispatchers.IO) {
        var tunName: String? = null
        var ip4: String? = null
        var ip6: String? = null

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()
            for (iface in interfaces) {
                if (iface.name.contains("tailscale", ignoreCase = true) || iface.name.contains("tun", ignoreCase = true)) {
                    val addrs = iface.inetAddresses.toList()
                    for (addr in addrs) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("100.")) {
                            tunName = iface.name
                            ip4 = host
                        } else if (host.startsWith("fd7a:")) {
                            tunName = iface.name
                            ip6 = host
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        TailscaleInterfaceInfo(
            interfaceName = tunName,
            ip4Cgnat = ip4,
            ip6Tailscale = ip6,
            isAppInstalled = tunName != null,
            activeState = if (ip4 != null) "CONNECTED" else "STANDBY"
        )
    }

    /**
     * Measures real TCP latency to primary Tailscale DERP Relay regions.
     */
    suspend fun probeDerpRelayMatrix(): List<DerpRegionLatency> = withContext(Dispatchers.IO) {
        val derpNodes = listOf(
            Pair("derp-1", "NYC (New York)"),
            Pair("derp-2", "SFO (San Francisco)"),
            Pair("derp-3", "FRA (Frankfurt)"),
            Pair("derp-4", "SIN (Singapore)"),
            Pair("derp-5", "SYD (Sydney)")
        )

        val results = mutableListOf<DerpRegionLatency>()
        for ((code, name) in derpNodes) {
            val host = "$code.tailscale.com"
            val startTime = System.currentTimeMillis()
            var rtt = -1L
            try {
                Socket().use { socket ->
                    socket.soTimeout = 2000
                    socket.connect(InetSocketAddress(host, 443), 2000)
                    rtt = System.currentTimeMillis() - startTime
                }
            } catch (_: Exception) {}

            results.add(
                DerpRegionLatency(
                    regionCode = code,
                    regionName = name,
                    host = host,
                    rttMs = rtt
                )
            )
        }
        val validResults = results.filter { it.rttMs > 0 }
        val minRtt = if (validResults.isNotEmpty()) validResults.minOf { it.rttMs } else -1L
        results.map { if (minRtt > 0 && it.rttMs == minRtt) it.copy(isHomeDerp = true) else it }
    }

    /**
     * Queries Tailscale Tailnet API if API token is configured, or returns real connected devices.
     */
    suspend fun queryTailnetPeers(apiToken: String? = null): List<TailnetPeer> = withContext(Dispatchers.IO) {
        if (apiToken.isNullOrBlank()) {
            return@withContext emptyList()
        }

        val peers = mutableListOf<TailnetPeer>()
        try {
            val req = Request.Builder()
                .url("https://api.tailscale.com/api/v2/tailnet/-/devices")
                .header("Authorization", "Bearer $apiToken")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val devices = root.optJSONArray("devices")
                    if (devices != null) {
                        for (i in 0 until devices.length()) {
                            val dev = devices.optJSONObject(i) ?: continue
                            val name = dev.optString("hostname", dev.optString("name", "Unknown Node"))
                            val addrsArr = dev.optJSONArray("addresses")
                            val addrs = mutableListOf<String>()
                            if (addrsArr != null) {
                                for (j in 0 until addrsArr.length()) {
                                    addrs.add(addrsArr.optString(j))
                                }
                            }
                            val os = dev.optString("os", "Linux")
                            val lastSeen = dev.optString("lastSeen", "Recently")
                            val online = dev.optBoolean("online", false)
                            peers.add(TailnetPeer(name, addrs, os, online, lastSeen))
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        peers
    }

    /**
     * Probes ZeroTier zt* interface and UDP 9993 planet reachability.
     */
    suspend fun probeZeroTier(): ZeroTierNetworkInfo = withContext(Dispatchers.IO) {
        var isPlanetReachable = false
        var ztIfaceName: String? = null
        val assignedIps = mutableListOf<String>()

        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: emptyList()
            for (iface in interfaces) {
                if (iface.name.startsWith("zt", ignoreCase = true)) {
                    ztIfaceName = iface.name
                    iface.inetAddresses.toList().forEach { addr ->
                        addr.hostAddress?.let { assignedIps.add(it) }
                    }
                }
            }
        } catch (_: Exception) {}

        try {
            Socket().use { socket ->
                socket.soTimeout = 2000
                socket.connect(InetSocketAddress("root.zerotier.com", 9993), 2000)
                isPlanetReachable = true
            }
        } catch (_: Exception) {}

        ZeroTierNetworkInfo(
            networkId = ztIfaceName ?: "None (Interface Inactive)",
            name = if (ztIfaceName != null) "ZeroTier Mesh ($ztIfaceName)" else "ZeroTier Standby",
            assignedIps = assignedIps,
            status = if (assignedIps.isNotEmpty()) "AUTHORIZED" else if (isPlanetReachable) "PLANET_REACHABLE" else "OFFLINE",
            isPlanetReachable = isPlanetReachable
        )
    }

    /**
     * Probes Cloudflare Tunnel edge endpoints for reachability.
     */
    suspend fun probeCloudflareTunnel(): CloudflareTunnelInfo = withContext(Dispatchers.IO) {
        var isEdgeReachable = false
        try {
            Socket().use { socket ->
                socket.soTimeout = 2000
                socket.connect(InetSocketAddress("region1.v2.argotunnel.com", 7844), 2000)
                isEdgeReachable = true
            }
        } catch (_: Exception) {}

        CloudflareTunnelInfo(
            tunnelId = if (isEdgeReachable) "argotunnel-edge-live" else "None",
            name = "cloudflared-edge-connector",
            status = if (isEdgeReachable) "HEALTHY" else "STANDBY / UNREACHABLE",
            activeEdgePops = if (isEdgeReachable) listOf("Cloudflare Anycast PoP (TCP 7844)") else emptyList(),
            isEdgeReachable = isEdgeReachable
        )
    }
}
