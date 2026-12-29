package `in`.enterweb.slinger.feature.pulse.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.InetAddresses
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

data class Ipv6AddressDetail(
    val address: String,
    val scope: String, // "GLOBAL", "UNIQUE_LOCAL", "LINK_LOCAL", "LOOPBACK"
    val prefixLength: Int,
    val slaacOrigin: String, // "EUI-64", "PRIVACY_RFC4941", "STATEFUL_DHCPV6", "STATIC/OTHER"
    val interfaceName: String
)

data class DualStackLatencyResult(
    val targetName: String,
    val ipv4Address: String?,
    val ipv4LatencyMs: Long?,
    val ipv6Address: String?,
    val ipv6LatencyMs: Long?,
    val status: String // "DUAL_STACK", "IPV4_ONLY", "IPV6_ONLY", "UNREACHABLE"
)

data class Ipv6InspectorResult(
    val addresses: List<Ipv6AddressDetail>,
    val defaultGateways: List<String>,
    val dnsServers: List<String>,
    val nat64Prefix: String?,
    val isNat64ClatActive: Boolean,
    val dualStackMatrix: List<DualStackLatencyResult>,
    val overallStackStatus: String // "DUAL_STACK", "IPV4_ONLY", "IPV6_ONLY"
)

@Singleton
class Ipv6InspectorEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    @SuppressLint("MissingPermission")
    suspend fun inspectIpv6Stack(): Ipv6InspectorResult = withContext(Dispatchers.IO) {
        val activeNet = connectivityManager?.activeNetwork
        val linkProps = activeNet?.let { connectivityManager.getLinkProperties(it) }

        // 1. Address Classification & SLAAC Origin
        val addressList = mutableListOf<Ipv6AddressDetail>()
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull() ?: emptyList()

        interfaces.forEach { iface ->
            if (iface.isUp && !iface.isLoopback) {
                iface.interfaceAddresses.forEach { ifaceAddr ->
                    val addr = ifaceAddr.address
                    if (addr is Inet6Address) {
                        val ipStr = addr.hostAddress?.split("%")?.get(0) ?: ""
                        val scopeStr = classifyIpv6Scope(ipStr, addr)
                        val originStr = classifySlaacOrigin(ipStr, ifaceAddr.networkPrefixLength.toInt())

                        addressList.add(
                            Ipv6AddressDetail(
                                address = ipStr,
                                scope = scopeStr,
                                prefixLength = ifaceAddr.networkPrefixLength.toInt(),
                                slaacOrigin = originStr,
                                interfaceName = iface.name
                            )
                        )
                    }
                }
            }
        }

        // 2. Gateway, RDNSS & NAT64
        val gateways = linkProps?.routes?.mapNotNull { it.gateway?.hostAddress }?.filter { it.contains(":") } ?: emptyList()
        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }?.filter { it.contains(":") } ?: emptyList()
        val nat64 = runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                linkProps?.nat64Prefix?.toString()
            } else null
        }.getOrNull()

        val isNat64 = !nat64.isNullOrBlank()

        // 3. Active Dual-Stack Reachability Test
        val matrix = testDualStackReachability()

        val hasV4 = matrix.any { it.ipv4LatencyMs != null }
        val hasV6 = matrix.any { it.ipv6LatencyMs != null }

        val stackStatus = when {
            hasV4 && hasV6 -> "DUAL_STACK"
            hasV6 -> "IPV6_ONLY"
            else -> "IPV4_ONLY"
        }

        Ipv6InspectorResult(
            addresses = addressList,
            defaultGateways = gateways,
            dnsServers = dnsServers,
            nat64Prefix = nat64,
            isNat64ClatActive = isNat64,
            dualStackMatrix = matrix,
            overallStackStatus = stackStatus
        )
    }

    private fun classifyIpv6Scope(ip: String, addr: Inet6Address): String {
        return when {
            addr.isLoopbackAddress -> "LOOPBACK"
            addr.isLinkLocalAddress || ip.startsWith("fe80", ignoreCase = true) -> "LINK_LOCAL"
            ip.startsWith("fc", ignoreCase = true) || ip.startsWith("fd", ignoreCase = true) -> "UNIQUE_LOCAL"
            ip.startsWith("2") || ip.startsWith("3") -> "GLOBAL"
            else -> "GLOBAL"
        }
    }

    private fun classifySlaacOrigin(ip: String, prefixLen: Int): String {
        val lower = ip.lowercase()
        return when {
            lower.contains("ff:fe") -> "EUI-64"
            prefixLen == 128 -> "STATEFUL_DHCPV6"
            lower.startsWith("fe80") -> "LINK_LOCAL_SLAAC"
            else -> "PRIVACY_RFC4941"
        }
    }

    private suspend fun testDualStackReachability(): List<DualStackLatencyResult> = coroutineScope {
        val targets = listOf(
            Triple("Cloudflare DNS", "1.1.1.1", "2606:4700:4700::1111"),
            Triple("Google DNS", "8.8.8.8", "2001:4860:4860::8888")
        )

        val deferreds = targets.map { (name, v4, v6) ->
            async(Dispatchers.IO) {
                val v4Lat = measureSocketLatency(v4, 53)
                val v6Lat = measureSocketLatency(v6, 53)

                val status = when {
                    v4Lat != null && v6Lat != null -> "DUAL_STACK"
                    v4Lat != null -> "IPV4_ONLY"
                    v6Lat != null -> "IPV6_ONLY"
                    else -> "UNREACHABLE"
                }

                DualStackLatencyResult(
                    targetName = name,
                    ipv4Address = v4,
                    ipv4LatencyMs = v4Lat,
                    ipv6Address = v6,
                    ipv6LatencyMs = v6Lat,
                    status = status
                )
            }
        }
        deferreds.awaitAll()
    }

    private fun measureSocketLatency(ip: String, port: Int): Long? {
        return try {
            val start = System.currentTimeMillis()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(ip, port), 2000)
            }
            System.currentTimeMillis() - start
        } catch (_: Exception) {
            null
        }
    }
}
