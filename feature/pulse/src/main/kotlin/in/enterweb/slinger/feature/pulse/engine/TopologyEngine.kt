package `in`.enterweb.slinger.feature.pulse.engine

import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.sin

data class TopologyNode(
    val id: String,
    val label: String,
    val ip: String,
    val mac: String? = null,
    val vendor: String? = null,
    val xRatio: Float,
    val yRatio: Float,
    val isGateway: Boolean = false,
    val role: String = "Host",
    val category: DeviceCategory = DeviceCategory.WORKSTATION_MOBILE,
    val openPorts: List<Int> = emptyList(),
    val protocols: List<String> = emptyList(),
    val latencyMs: Long = 0,
    val anomalies: List<HostAnomaly> = emptyList(),
    val hasAnomaly: Boolean = false,
    val isThisDevice: Boolean = false,
    val isWanNode: Boolean = false,
    val isApNode: Boolean = false
)

data class TopologyLink(
    val sourceId: String,
    val targetId: String,
    val protocol: String = "Ethernet/Wi-Fi",
    val rttMs: Long? = null,
    val linkQualityColorHex: Long = 0xFF273449
)

data class NetworkTopologyGraph(
    val nodes: List<TopologyNode>,
    val links: List<TopologyLink>
)

enum class TopologyLayoutMode {
    HIERARCHICAL, // L3 Routing Layout (WAN -> Gateway -> Subnet -> Clusters)
    FORCE_DIRECTED // L2 Link / Broadcast Domain (Device -> AP -> Broadcast Peers)
}

@Singleton
class TopologyEngine @Inject constructor() {

    fun generateGraph(
        hosts: List<ScannedHost>,
        gatewayIp: String?,
        localIp: String?,
        layoutMode: TopologyLayoutMode = TopologyLayoutMode.HIERARCHICAL,
        publicIp: String? = null,
        ispName: String? = null,
        ssid: String? = null,
        bssid: String? = null,
        rssiDbm: Int? = null
    ): NetworkTopologyGraph {
        val nodes = mutableListOf<TopologyNode>()
        val links = mutableListOf<TopologyLink>()

        val effectiveGw = gatewayIp ?: hosts.firstOrNull { it.isGateway }?.ip
        val effectiveLocal = localIp ?: "127.0.0.1"
        val otherHosts = if (effectiveGw != null) hosts.filter { it.ip != effectiveGw } else hosts

        if (layoutMode == TopologyLayoutMode.HIERARCHICAL) {
            // ==================== L3 ROUTING HIERARCHY ====================
            // Tier 0: WAN / Internet
            val wanId = "wan"
            val wanLabel = if (ispName != null) "Internet ($ispName)" else "Internet / WAN"
            val wanIp = publicIp ?: "WAN Peering"
            nodes.add(
                TopologyNode(
                    id = wanId,
                    label = wanLabel,
                    ip = wanIp,
                    xRatio = 0.5f,
                    yRatio = 0.08f,
                    role = "WAN Gateway",
                    isWanNode = true
                )
            )

            // Tier 1: Core Gateway
            val gwId = "gw"
            if (effectiveGw != null) {
                val gwHost = hosts.firstOrNull { it.ip == effectiveGw }
                nodes.add(
                    TopologyNode(
                        id = gwId,
                        label = gwHost?.nickname ?: "Core Gateway / Router",
                        ip = effectiveGw,
                        mac = gwHost?.macAddress,
                        vendor = gwHost?.vendor ?: "Default Gateway",
                        xRatio = 0.5f,
                        yRatio = 0.24f,
                        isGateway = true,
                        role = "Gateway",
                        category = DeviceCategory.GATEWAY_ROUTER,
                        openPorts = gwHost?.openPorts ?: listOf(80, 443, 53),
                        protocols = gwHost?.protocols ?: listOf("HTTP", "DNS"),
                        latencyMs = gwHost?.latencyMs ?: 1,
                        anomalies = gwHost?.anomalies ?: emptyList(),
                        hasAnomaly = gwHost?.anomalies?.isNotEmpty() == true
                    )
                )

                // Link WAN -> Gateway
                links.add(
                    TopologyLink(
                        sourceId = wanId,
                        targetId = gwId,
                        protocol = "WAN Route",
                        rttMs = 12,
                        linkQualityColorHex = 0xFF00E5FF
                    )
                )
            }

            // Tier 2: Subnet Nodes clustered by Category
            val nonGwHosts = otherHosts
            if (nonGwHosts.isNotEmpty()) {
                val clusters = nonGwHosts.groupBy { it.category }
                val rowHeight = 0.20f
                val baseRowY = 0.44f

                var currentRow = 0
                val categories = listOf(
                    DeviceCategory.NAS_SERVERS,
                    DeviceCategory.ONVIF_CAMERAS,
                    DeviceCategory.PRINTERS,
                    DeviceCategory.IOT_SMART,
                    DeviceCategory.WORKSTATION_MOBILE
                )

                val activeCategories = categories.filter { clusters[it]?.isNotEmpty() == true }

                activeCategories.forEachIndexed { catIdx, category ->
                    val catHosts = clusters[category] ?: return@forEachIndexed
                    val y = baseRowY + (catIdx * rowHeight)
                    val totalInRow = catHosts.size

                    catHosts.forEachIndexed { hostIdx, host ->
                        val x = (hostIdx + 1).toFloat() / (totalInRow + 1)
                        val isLocal = (host.ip == effectiveLocal)
                        val nodeId = "node_${host.ip.replace(".", "_")}"
                        val label = if (isLocal) "This Device" else (host.nickname ?: host.hostname ?: host.ip)

                        nodes.add(
                            TopologyNode(
                                id = nodeId,
                                label = label,
                                ip = host.ip,
                                mac = host.macAddress,
                                vendor = host.vendor,
                                xRatio = x,
                                yRatio = y.coerceAtMost(0.92f),
                                role = host.category.displayName,
                                category = host.category,
                                openPorts = host.openPorts,
                                protocols = host.protocols,
                                latencyMs = host.latencyMs,
                                anomalies = host.anomalies,
                                hasAnomaly = host.anomalies.isNotEmpty(),
                                isThisDevice = isLocal
                            )
                        )

                        // Link from Gateway
                        if (effectiveGw != null) {
                            links.add(
                                TopologyLink(
                                    sourceId = gwId,
                                    targetId = nodeId,
                                    protocol = host.protocols.firstOrNull() ?: "TCP/IP",
                                    rttMs = host.latencyMs,
                                    linkQualityColorHex = if (host.anomalies.isNotEmpty()) 0xFFEF4444 else 0xFF10B981
                                )
                            )
                        }
                    }
                }
            }
        } else {
            // ==================== L2 LINK / BROADCAST DOMAIN ====================
            // Root: This Device
            val thisDeviceId = "this_device"
            nodes.add(
                TopologyNode(
                    id = thisDeviceId,
                    label = "This Device (Android)",
                    ip = effectiveLocal,
                    xRatio = 0.15f,
                    yRatio = 0.50f,
                    role = "This Device",
                    category = DeviceCategory.WORKSTATION_MOBILE,
                    isThisDevice = true
                )
            )

            // L2 Link: Access Point or Switch
            val apId = "connected_ap"
            val apLabel = if (ssid != null) "AP: $ssid" else "L2 Switch / Bridge"
            val apBssid = bssid ?: "00:00:00:00:00:00"
            nodes.add(
                TopologyNode(
                    id = apId,
                    label = apLabel,
                    ip = apBssid,
                    xRatio = 0.40f,
                    yRatio = 0.50f,
                    role = "Access Point / Switch",
                    isApNode = true
                )
            )

            // Link: This Device -> AP
            val rssi = rssiDbm ?: -60
            val signalColor = when {
                rssi >= -65 -> 0xFF10B981 // Strong Green
                rssi >= -75 -> 0xFF00E5FF // Good Cyan
                else -> 0xFFF59E0B // Warning Amber
            }
            links.add(
                TopologyLink(
                    sourceId = thisDeviceId,
                    targetId = apId,
                    protocol = if (ssid != null) "Wi-Fi ($rssi dBm)" else "Ethernet Link",
                    rttMs = 1,
                    linkQualityColorHex = signalColor
                )
            )

            // Gateway connected to AP
            if (effectiveGw != null) {
                val gwId = "gw_l2"
                nodes.add(
                    TopologyNode(
                        id = gwId,
                        label = "Core Gateway",
                        ip = effectiveGw,
                        xRatio = 0.40f,
                        yRatio = 0.18f,
                        isGateway = true,
                        role = "Gateway",
                        category = DeviceCategory.GATEWAY_ROUTER
                    )
                )
                links.add(
                    TopologyLink(
                        sourceId = apId,
                        targetId = gwId,
                        protocol = "Trunk / Uplink",
                        linkQualityColorHex = 0xFF00E5FF
                    )
                )
            }

            // Broadcast peers connected to AP
            val peers = otherHosts.filter { it.ip != effectiveLocal }
            val totalPeers = peers.size.coerceAtLeast(1)

            peers.forEachIndexed { idx, host ->
                val angle = (-Math.PI / 2.2) + (Math.PI * 0.9 * idx / totalPeers)
                val radius = 0.42f
                val x = (0.40f + radius * cos(angle)).toFloat().coerceIn(0.55f, 0.92f)
                val y = (0.50f + radius * sin(angle)).toFloat().coerceIn(0.12f, 0.88f)

                val nodeId = "l2_node_${host.ip.replace(".", "_")}"
                val label = host.nickname ?: host.hostname ?: host.ip

                nodes.add(
                    TopologyNode(
                        id = nodeId,
                        label = label,
                        ip = host.ip,
                        mac = host.macAddress,
                        vendor = host.vendor,
                        xRatio = x,
                        yRatio = y,
                        role = host.category.displayName,
                        category = host.category,
                        openPorts = host.openPorts,
                        protocols = host.protocols,
                        latencyMs = host.latencyMs,
                        anomalies = host.anomalies,
                        hasAnomaly = host.anomalies.isNotEmpty()
                    )
                )

                // L2 Link to AP
                val linkProtocol = when {
                    host.protocols.contains("ONVIF") -> "ONVIF Discovery"
                    host.protocols.contains("mDNS") -> "mDNS / Bonjour"
                    host.protocols.contains("UPnP/SSDP") -> "UPnP / SSDP"
                    host.protocols.contains("NetBIOS") -> "NetBIOS 137"
                    else -> "ARP / Broadcast"
                }

                links.add(
                    TopologyLink(
                        sourceId = apId,
                        targetId = nodeId,
                        protocol = linkProtocol,
                        linkQualityColorHex = if (host.anomalies.isNotEmpty()) 0xFFEF4444 else 0xFF273449
                    )
                )
            }
        }

        return NetworkTopologyGraph(nodes, links)
    }
}
