package `in`.enterweb.slinger.feature.pulse.engine

import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

enum class DeviceCategory(val displayName: String) {
    ALL("All"),
    GATEWAY_ROUTER("Gateway/Router"),
    ONVIF_CAMERAS("ONVIF/Cameras"),
    PRINTERS("Printers"),
    NAS_SERVERS("NAS/Servers"),
    IOT_SMART("IoT/Smart"),
    WORKSTATION_MOBILE("Workstations/Mobile"),
    ALERTS("Unusual / Alerts")
}

data class HostAnomaly(
    val title: String,
    val description: String,
    val isCritical: Boolean = false
)

data class ScannedHost(
    val ip: String,
    val openPorts: List<Int>,
    val protocols: List<String>,
    val latencyMs: Long,
    val hostname: String? = null,
    val netbiosName: String? = null,
    val macAddress: String? = null,
    val vendor: String? = null,
    val nickname: String? = null,
    val isGateway: Boolean = false,
    val category: DeviceCategory = DeviceCategory.WORKSTATION_MOBILE,
    val anomalies: List<HostAnomaly> = emptyList(),
    val isLocallyAdministeredMac: Boolean = false,
    val isNewlyDiscovered: Boolean = false
)

@Singleton
class LanScannerEngine @Inject constructor(
    private val hostProfileDao: HostProfileDao,
    private val ouiVendorLookup: OuiVendorLookup,
    private val netBiosProbe: NetBiosProbe,
    private val ssdpProbe: SsdpProbe,
    private val onvifProbe: OnvifDiscoveryProbe,
    private val mdnsProbe: MdnsProbe
) {

    // 19 Parallel Bounded Probes across local subnet
    private val scanPorts = listOf(
        21, 22, 23, 53, 80, 135, 139, 161, 443, 445, 554, 631, 1883, 3389, 5000, 8000, 8080, 8443, 9100
    )

    fun calculateTotalHosts(prefixLength: Int): Int {
        val effectivePrefix = if (prefixLength < 22) 22 else prefixLength
        if (effectivePrefix >= 31) return if (effectivePrefix == 32) 1 else 2
        val hosts = (1 shl (32 - effectivePrefix)) - 2
        return minOf(hosts, 1024)
    }

    suspend fun saveHostNickname(ip: String, nickname: String, mac: String? = null, vendor: String? = null) {
        withContext(Dispatchers.IO) {
            hostProfileDao.insertOrUpdate(
                HostProfileEntity(
                    ipAddress = ip,
                    macAddress = mac,
                    nickname = nickname.trim().ifEmpty { null },
                    vendor = vendor ?: ouiVendorLookup.resolveVendor(mac),
                    lastSeenEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun scanSubnetFlow(networkAddress: String, prefixLength: Int, gatewayIp: String? = null): Flow<ScannedHost> = flow {
        val octets = networkAddress.split(".").mapNotNull { it.toIntOrNull() }
        if (octets.size != 4) return@flow

        // 1. Kick off concurrent L2/L3 discovery: SSDP, ONVIF, and mDNS (safe fallback on Android 13-17 restrictions)
        val (ssdpMap, onvifMap, mdnsMap, arpNeighbors) = coroutineScope {
            val ssdpDeferred = async(Dispatchers.IO) {
                try {
                    ssdpProbe.discoverDevices(timeoutMs = 600).associateBy { it.ip }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                        "PULSE", "LanScanner", "SSDP discovery fallback: ${e.javaClass.simpleName} - ${e.message}", "SSDP"
                    )
                    emptyMap()
                }
            }
            val onvifDeferred = async(Dispatchers.IO) {
                try {
                    onvifProbe.discoverCameras(timeoutMs = 800).associateBy { it.ip }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                        "PULSE", "LanScanner", "ONVIF discovery fallback: ${e.javaClass.simpleName} - ${e.message}", "ONVIF"
                    )
                    emptyMap()
                }
            }
            val mdnsDeferred = async(Dispatchers.IO) {
                try {
                    mdnsProbe.discoverServices(timeoutMs = 800L)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                        "PULSE", "LanScanner", "mDNS discovery fallback: ${e.javaClass.simpleName} - ${e.message}", "MDNS"
                    )
                    emptyMap()
                }
            }
            val arpDeferred = async(Dispatchers.IO) {
                readNeighborEntriesSafe()
            }
            ArpDiscoveryBundle(ssdpDeferred.await(), onvifDeferred.await(), mdnsDeferred.await(), arpDeferred.await())
        }

        // Saved baseline in Room
        val savedBaseline = try {
            hostProfileDao.getAllHostProfiles().firstOrNull()?.associateBy { it.ipAddress } ?: emptyMap()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "PULSE", "LanScanner", "Baseline DB read unavailable: ${e.message}", "ROOM"
            )
            emptyMap()
        }

        // Enforce strict CIDR bounds: cap sweep size to /22 (1,024 hosts max) to prevent memory & socket FD exhaustion
        val effectivePrefix = maxOf(prefixLength, 22)
        val networkInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val hostBits = 32 - effectivePrefix
        val totalHosts = 1 shl hostBits

        val startHost = if (effectivePrefix >= 31) 0 else 1
        val maxCalculatedEnd = if (effectivePrefix >= 31) totalHosts - 1 else totalHosts - 2
        val endHost = minOf(maxCalculatedEnd, 1024)

        val semaphore = Semaphore(24)
        val batchSize = 24

        var current = startHost
        while (current <= endHost && currentCoroutineContext().isActive) {
            val batchEnd = minOf(current + batchSize - 1, endHost)
            val batchRange = current..batchEnd

            val results = coroutineScope {
                batchRange.map { hostId ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!currentCoroutineContext().isActive) return@async null
                            val ipInt = networkInt + hostId
                            val ip = "${(ipInt shr 24) and 0xFF}.${(ipInt shr 16) and 0xFF}.${(ipInt shr 8) and 0xFF}.${ipInt and 0xFF}"
                            probeHost(
                                ip = ip,
                                isGateway = (ip == gatewayIp),
                                ssdpDevice = ssdpMap[ip],
                                onvifDevice = onvifMap[ip],
                                mdnsServices = mdnsMap[ip] ?: emptyList(),
                                baselineEntity = savedBaseline[ip],
                                neighborMac = arpNeighbors[ip]
                            )
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            for (host in results) {
                emit(host)
            }

            current = batchEnd + 1
        }
    }.flowOn(Dispatchers.IO)

    private data class ArpDiscoveryBundle(
        val ssdpMap: Map<String, SsdpDevice>,
        val onvifMap: Map<String, OnvifDiscoveredDevice>,
        val mdnsMap: Map<String, List<MdnsDiscoveredService>>,
        val arpNeighbors: Map<String, String>
    )

    /**
     * Guards against Android 13-17 SELinux restrictions on `/proc/net/arp`.
     * Never throws; logs fallback to subnet sweep / mDNS / NetBIOS / TCP probes.
     */
    internal fun readNeighborEntriesSafe(
        arpFile: java.io.File = java.io.File("/proc/net/arp")
    ): Map<String, String> {
        return try {
            if (!arpFile.exists() || !arpFile.canRead()) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                    "PULSE", "LanScanner",
                    "ARP table restricted/unavailable on this OS version; using subnet sweep + mDNS + NetBIOS + TCP probes",
                    "ARP"
                )
                return emptyMap()
            }
            val result = mutableMapOf<String, String>()
            arpFile.useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3]
                        if (mac != "00:00:00:00:00:00" && mac.contains(":")) {
                            result[ip] = mac.lowercase(Locale.US)
                        }
                    }
                }
            }
            result
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                "PULSE", "LanScanner",
                "ARP read blocked (${e.javaClass.simpleName}); falling back cleanly to active probes",
                "ARP"
            )
            emptyMap()
        }
    }

    private suspend fun probeHost(
        ip: String,
        isGateway: Boolean,
        ssdpDevice: SsdpDevice?,
        onvifDevice: OnvifDiscoveredDevice?,
        mdnsServices: List<MdnsDiscoveredService>,
        baselineEntity: HostProfileEntity?,
        neighborMac: String? = null
    ): ScannedHost? {
        return try {
        val startTime = System.currentTimeMillis()

        val reachable = try {
            InetAddress.getByName(ip).isReachable(150)
        } catch (_: Exception) {
            false
        }

        val openPorts = mutableListOf<Int>()
        val protocols = mutableListOf<String>()

        for (port in scanPorts) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 90)
                    openPorts.add(port)
                }
            } catch (_: Exception) {
                // Port closed or dropped
            }
        }

        // If not pingable, no open ports, and no broadcast beacon match, host is offline
        if (!reachable && openPorts.isEmpty() && ssdpDevice == null && onvifDevice == null && mdnsServices.isEmpty()) {
            return null
        }

        if (reachable) protocols.add("ICMP")
        if (openPorts.isNotEmpty()) protocols.add("TCP")

        // Named protocol tags
        if (openPorts.contains(80) || openPorts.contains(8080)) protocols.add("HTTP")
        if (openPorts.contains(443) || openPorts.contains(8443)) protocols.add("HTTPS")
        if (openPorts.contains(22)) protocols.add("SSH")
        if (openPorts.contains(23)) protocols.add("Telnet")
        if (openPorts.contains(21)) protocols.add("FTP")
        if (openPorts.contains(445) || openPorts.contains(139)) protocols.add("SMB")
        if (openPorts.contains(53)) protocols.add("DNS")
        if (openPorts.contains(161)) protocols.add("SNMP")
        if (openPorts.contains(554)) protocols.add("RTSP")
        if (openPorts.contains(631) || openPorts.contains(9100)) protocols.add("IPP/RAW")
        if (openPorts.contains(1883)) protocols.add("MQTT")
        if (openPorts.contains(3389)) protocols.add("RDP")

        // NetBIOS query
        val netbiosName = if (openPorts.contains(445) || openPorts.contains(139) || reachable) {
            netBiosProbe.queryNetBiosName(ip, timeoutMs = 150)
        } else null
        if (netbiosName != null) protocols.add("NetBIOS")

        // Broadcast Discovery tags
        if (ssdpDevice != null) protocols.add("UPnP/SSDP")
        if (onvifDevice != null) protocols.add("ONVIF")
        if (mdnsServices.isNotEmpty()) protocols.add("mDNS")

        val latency = System.currentTimeMillis() - startTime

        // Reverse DNS lookup
        val resolvedHostname = try {
            val addr = InetAddress.getByName(ip)
            val host = addr.canonicalHostName
            if (host != ip) host else null
        } catch (_: Exception) {
            null
        }

        val macAddress = baselineEntity?.macAddress ?: neighborMac
        val isLocallyAdministered = if (macAddress != null) {
            val clean = macAddress.replace(":", "").replace("-", "")
            val firstByte = clean.take(2).toIntOrNull(16) ?: 0
            (firstByte and 0x02) == 0x02
        } else false

        val vendor = baselineEntity?.vendor ?: ouiVendorLookup.resolveVendor(macAddress) ?: run {
            when {
                onvifDevice?.modelOrName != null -> onvifDevice.modelOrName
                ssdpDevice?.server != null -> ssdpDevice.server
                else -> null
            }
        }

        val nickname = baselineEntity?.nickname ?: onvifDevice?.modelOrName ?: ssdpDevice?.server

        // --- Classification Logic ---
        val category = when {
            isGateway || (openPorts.contains(53) && (openPorts.contains(80) || openPorts.contains(443))) -> DeviceCategory.GATEWAY_ROUTER
            onvifDevice != null || openPorts.contains(554) || vendor?.contains("Hikvision", ignoreCase = true) == true ||
                    vendor?.contains("Dahua", ignoreCase = true) == true || vendor?.contains("Axis", ignoreCase = true) == true -> DeviceCategory.ONVIF_CAMERAS
            openPorts.contains(631) || openPorts.contains(9100) || mdnsServices.any { it.serviceType.contains("ipp") } ||
                    vendor?.contains("Canon", ignoreCase = true) == true || vendor?.contains("Epson", ignoreCase = true) == true ||
                    vendor?.contains("Brother", ignoreCase = true) == true -> DeviceCategory.PRINTERS
            openPorts.contains(5000) || openPorts.contains(8000) || (openPorts.contains(445) && openPorts.contains(22)) ||
                    vendor?.contains("Synology", ignoreCase = true) == true || vendor?.contains("QNAP", ignoreCase = true) == true -> DeviceCategory.NAS_SERVERS
            openPorts.contains(1883) || vendor?.contains("Espressif", ignoreCase = true) == true ||
                    mdnsServices.any { it.serviceType.contains("hap") || it.serviceType.contains("googlecast") } -> DeviceCategory.IOT_SMART
            openPorts.contains(3389) || openPorts.contains(135) || vendor?.contains("Apple", ignoreCase = true) == true ||
                    vendor?.contains("Samsung", ignoreCase = true) == true || vendor?.contains("Intel", ignoreCase = true) == true ||
                    vendor?.contains("Dell", ignoreCase = true) == true -> DeviceCategory.WORKSTATION_MOBILE
            else -> DeviceCategory.WORKSTATION_MOBILE
        }

        // --- Anomaly / Unusual Device Detection ---
        val anomalies = mutableListOf<HostAnomaly>()

        if (openPorts.contains(23)) {
            anomalies.add(
                HostAnomaly(
                    title = "Cleartext Telnet Exposed",
                    description = "Port 23 is open. Unencrypted remote shell transmits passwords in cleartext.",
                    isCritical = true
                )
            )
        }

        if (openPorts.contains(21)) {
            anomalies.add(
                HostAnomaly(
                    title = "Legacy Cleartext FTP",
                    description = "Port 21 is open. FTP credentials and file transfers are unencrypted.",
                    isCritical = false
                )
            )
        }

        if (openPorts.contains(554) && onvifDevice == null) {
            anomalies.add(
                HostAnomaly(
                    title = "Unencrypted RTSP Video Feed",
                    description = "Port 554 open on host. Video stream may be accessible without authentication.",
                    isCritical = false
                )
            )
        }

        if (openPorts.contains(3389)) {
            anomalies.add(
                HostAnomaly(
                    title = "Exposed RDP Service",
                    description = "Remote Desktop (port 3389) is directly reachable from this subnet.",
                    isCritical = false
                )
            )
        }

        if (openPorts.contains(53) && !isGateway) {
            anomalies.add(
                HostAnomaly(
                    title = "Unexpected Non-Gateway DNS",
                    description = "DNS resolver (port 53) running on an endpoint (potential rogue DNS or Pi-hole).",
                    isCritical = true
                )
            )
        }

        if ((openPorts.contains(80) || openPorts.contains(8080)) && !isGateway && category == DeviceCategory.IOT_SMART) {
            anomalies.add(
                HostAnomaly(
                    title = "Unsecured IoT Web Interface",
                    description = "Cleartext HTTP admin interface exposed on an IoT smart device.",
                    isCritical = false
                )
            )
        }

        if (isLocallyAdministered && (isGateway || openPorts.contains(22) || openPorts.contains(53))) {
            anomalies.add(
                HostAnomaly(
                    title = "Randomized Privacy MAC on Infrastructure",
                    description = "An infrastructure service host is using a randomized/locally-administered MAC.",
                    isCritical = false
                )
            )
        }

        val isNew = (baselineEntity == null)
        if (isNew && openPorts.isNotEmpty() && !isGateway) {
            anomalies.add(
                HostAnomaly(
                    title = "New Unregistered Host",
                    description = "Host has not been seen in the baseline Room database.",
                    isCritical = false
                )
            )
        }

        return ScannedHost(
            ip = ip,
            openPorts = openPorts,
            protocols = protocols,
            latencyMs = latency,
            hostname = resolvedHostname,
            netbiosName = netbiosName,
            macAddress = macAddress,
            vendor = vendor,
            nickname = nickname,
            isGateway = isGateway,
            category = category,
            anomalies = anomalies,
            isLocallyAdministeredMac = isLocallyAdministered,
            isNewlyDiscovered = isNew
        )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (t is SecurityException) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "PULSE", "LanScanner", "Permission denied probing $ip: ${t.message}", "LAN", errorCode = "ERR_PERM_DENIED"
                )
            } else {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                    "PULSE", "LanScanner", "Probe skipped for $ip: ${t.javaClass.simpleName} - ${t.message}", "LAN"
                )
            }
            null
        }
    }
}
