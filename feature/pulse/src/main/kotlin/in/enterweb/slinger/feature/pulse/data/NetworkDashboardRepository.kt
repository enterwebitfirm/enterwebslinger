package `in`.enterweb.slinger.feature.pulse.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

enum class GatewayProtocol(val displayName: String) {
    IPV4("IPv4"),
    IPV6("IPv6"),
    AUTO("Auto-Scan")
}

data class AdminPort(
    val port: Int,
    val scheme: String,
    val url: String,
    val isRecommended: Boolean = false
)

data class GatewayAdminProbeResult(
    val targetIp: String,
    val protocol: GatewayProtocol,
    val openPorts: List<AdminPort>,
    val recommendedUrl: String?,
    val isProbeBlocked: Boolean
)

data class ExtractedGateways(
    val ipv4Gateway: String?,
    val ipv6Gateway: String?,
    val localIpv4: String?,
    val localIpv6: String?,
    val prefixLength: Int?,
    val interfaceName: String,
    val dnsServers: List<String>
)

@Singleton
class NetworkDashboardRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /**
     * Extracts both IPv4 and IPv6 default gateways from LinkProperties routes.
     * Prevents blindly picking the first route which is often a link-local fe80:: address.
     */
    fun extractGateways(lp: LinkProperties): ExtractedGateways {
        var ipv4Gw: String? = null
        var ipv6GwGlobal: String? = null
        var ipv6GwLinkLocal: String? = null

        for (route in lp.routes) {
            val gateway = route.gateway ?: continue
            val isDefault = route.isDefaultRoute ||
                    (route.destination?.prefixLength == 0)

            if (isDefault) {
                when (gateway) {
                    is Inet4Address -> {
                        if (ipv4Gw == null) {
                            ipv4Gw = gateway.hostAddress
                        }
                    }
                    is Inet6Address -> {
                        if (gateway.isLinkLocalAddress) {
                            if (ipv6GwLinkLocal == null) {
                                ipv6GwLinkLocal = gateway.hostAddress?.substringBefore("%")
                            }
                        } else {
                            if (ipv6GwGlobal == null) {
                                ipv6GwGlobal = gateway.hostAddress?.substringBefore("%")
                            }
                        }
                    }
                }
            }
        }

        val effectiveIpv6Gw = ipv6GwGlobal ?: ipv6GwLinkLocal

        val localIpv4 = lp.linkAddresses.firstOrNull { it.address is Inet4Address }
        val localIpv6 = lp.linkAddresses.firstOrNull { it.address is Inet6Address && !it.address.isLinkLocalAddress }

        return ExtractedGateways(
            ipv4Gateway = ipv4Gw,
            ipv6Gateway = effectiveIpv6Gw,
            localIpv4 = localIpv4?.address?.hostAddress,
            localIpv6 = localIpv6?.address?.hostAddress,
            prefixLength = localIpv4?.prefixLength,
            interfaceName = lp.interfaceName ?: "---",
            dnsServers = lp.dnsServers.mapNotNull { it.hostAddress }
        )
    }

    /**
     * Concurrently probes admin management ports 443, 80, 8443, 8080 on the selected gateway IP
     * with an 800ms TCP connect timeout on Dispatchers.IO.
     * Identifies active HTTPS/HTTP management URLs, preferring 443 -> 8443 -> 80 -> 8080.
     */
    suspend fun preScanManagementPorts(
        targetIp: String,
        protocol: GatewayProtocol
    ): GatewayAdminProbeResult = withContext(Dispatchers.IO) {
        val isIpv6 = targetIp.contains(":")
        val formattedHost = if (isIpv6) "[$targetIp]" else targetIp

        val portsToProbe = listOf(
            Triple(443, "https", 1),
            Triple(8443, "https", 2),
            Triple(80, "http", 3),
            Triple(8080, "http", 4)
        )

        val probeResults = coroutineScope {
            portsToProbe.map { (port, scheme, priority) ->
                async(Dispatchers.IO) {
                    val isOpen = isPortOpen(targetIp, port, timeoutMs = 800)
                    if (isOpen) {
                        val url = "$scheme://$formattedHost:$port"
                        Triple(port, scheme, priority) to url
                    } else {
                        null
                    }
                }
            }.awaitAll().filterNotNull()
        }

        // Sort by priority (443 -> 8443 -> 80 -> 8080)
        val sortedOpen = probeResults.sortedBy { it.first.third }
        val openPorts = sortedOpen.mapIndexed { idx, pair ->
            AdminPort(
                port = pair.first.first,
                scheme = pair.first.second,
                url = pair.second,
                isRecommended = (idx == 0)
            )
        }

        val recommendedUrl = openPorts.firstOrNull()?.url ?: run {
            // Graceful fallback if gateway blocks port probes
            if (isIpv6) "http://[$targetIp]" else "http://$targetIp"
        }

        GatewayAdminProbeResult(
            targetIp = targetIp,
            protocol = protocol,
            openPorts = openPorts,
            recommendedUrl = recommendedUrl,
            isProbeBlocked = openPorts.isEmpty()
        )
    }

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
