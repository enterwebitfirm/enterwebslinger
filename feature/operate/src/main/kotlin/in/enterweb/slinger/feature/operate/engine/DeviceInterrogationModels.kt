package `in`.enterweb.slinger.feature.operate.engine

enum class VendorFamily(val displayName: String, val enterpriseOidPrefix: String?) {
    FORTINET("Fortinet FortiGate", ".1.3.6.1.4.1.12356"),
    PALO_ALTO("Palo Alto PAN-OS", ".1.3.6.1.4.1.25461"),
    CISCO("Cisco Systems (IOS/ASA/NX-OS)", ".1.3.6.1.4.1.9"),
    MIKROTIK("MikroTik RouterOS", ".1.3.6.1.4.1.14988"),
    JUNIPER("Juniper Junos", ".1.3.6.1.4.1.2636"),
    PFSENSE_OPNSENSE("pfSense / OPNsense (FreeBSD)", ".1.3.6.1.4.1.12325"),
    LINUX_GENERIC("Net-SNMP Linux", ".1.3.6.1.4.1.8072"),
    SOPHOS("Sophos Firewall", ".1.3.6.1.4.1.21067"),
    UBIQUITI("Ubiquiti UniFi / EdgeMAX", ".1.3.6.1.4.1.41112"),
    HPE_ARUBA("HPE Aruba Networking", ".1.3.6.1.4.1.11"),
    UNKNOWN("Generic / Unknown", null);

    companion object {
        fun detectFromOid(sysObjectId: String): VendorFamily {
            val normalized = if (sysObjectId.startsWith(".")) sysObjectId else ".$sysObjectId"
            for (family in entries) {
                val prefix = family.enterpriseOidPrefix ?: continue
                if (normalized == prefix || normalized.startsWith("$prefix.")) {
                    return family
                }
            }
            if (normalized.contains(".1.3.6.1.4.1.8072.") || normalized.endsWith(".1.3.6.1.4.1.8072")) return LINUX_GENERIC
            if (normalized.contains(".1.3.6.1.4.1.12325.") || normalized.endsWith(".1.3.6.1.4.1.12325")) return PFSENSE_OPNSENSE
            return UNKNOWN
        }

        fun detectFromBanner(banner: String): VendorFamily {
            val lower = banner.lowercase()
            return when {
                lower.contains("fortigate") || lower.contains("fortios") -> FORTINET
                lower.contains("paloalto") || lower.contains("pan-os") -> PALO_ALTO
                lower.contains("cisco") || lower.contains("ios-xe") || lower.contains("nexus") -> CISCO
                lower.contains("mikrotik") || lower.contains("routeros") || lower.contains("rosssh") -> MIKROTIK
                lower.contains("juniper") || lower.contains("junos") -> JUNIPER
                lower.contains("pfsense") || lower.contains("opnsense") -> PFSENSE_OPNSENSE
                lower.contains("sophos") -> SOPHOS
                lower.contains("ubnt") || lower.contains("ubiquiti") || lower.contains("edgemax") -> UBIQUITI
                lower.contains("aruba") || lower.contains("procurve") || lower.contains("hp ") -> HPE_ARUBA
                lower.contains("linux") || lower.contains("ubuntu") || lower.contains("debian") -> LINUX_GENERIC
                else -> UNKNOWN
            }
        }
    }
}

enum class InterrogationStage {
    STAGE_A_ZERO_AUTH,
    STAGE_B_SNMP_WALK,
    STAGE_C_AUTH_CLI_API,
    COMPLETED,
    FAILED
}

data class ZeroAuthFingerprint(
    val sshBanner: String? = null,
    val httpServerHeader: String? = null,
    val httpTitle: String? = null,
    val tlsCertSubject: String? = null,
    val tlsCertIssuer: String? = null,
    val tlsCertSha256: String? = null,
    val telnetBanner: String? = null,
    val snmpSysDescrProbe: String? = null,
    val snmpSysObjectIdProbe: String? = null,
    val ouiVendor: String? = null,
    val detectedVendor: VendorFamily = VendorFamily.UNKNOWN
)

data class NetworkInterfaceEntry(
    val index: Int,
    val name: String,
    val alias: String? = null,
    val type: String = "ethernetCsmacd",
    val speedMbps: Long = 0,
    val adminStatus: String = "UP",
    val operStatus: String = "UP",
    val macAddress: String? = null,
    val inOctets: Long = 0,
    val outOctets: Long = 0,
    val inErrors: Long = 0,
    val outErrors: Long = 0,
    val inDiscards: Long = 0,
    val outDiscards: Long = 0
)

data class PoePortEntry(
    val portIndex: Int,
    val portName: String,
    val adminStatus: Boolean = true,
    val powerWatts: Float = 0.0f,
    val maxPowerWatts: Float = 30.0f,
    val currentMilliAmps: Int = 0,
    val voltageVolts: Float = 54.0f,
    val detectionStatus: String = "deliveringPower"
)

data class IpRouteEntry(
    val destinationCidr: String,
    val nextHop: String,
    val interfaceName: String,
    val protocol: String = "local",
    val metric: Int = 0
)

data class ArpTableEntry(
    val ipAddress: String,
    val macAddress: String,
    val interfaceName: String,
    val state: String = "DYNAMIC"
)

data class VlanEntry(
    val vlanId: Int,
    val name: String,
    val status: String = "active",
    val memberPorts: List<String> = emptyList()
)

data class MacForwardingEntry(
    val macAddress: String,
    val portIndex: Int,
    val vlanId: Int? = null,
    val status: String = "learned"
)

data class CdpNeighborEntry(
    val localPort: String,
    val remoteDeviceName: String,
    val remotePort: String,
    val remotePlatform: String,
    val remoteIp: String? = null,
    val capabilities: String = "Switch/Router"
)

data class LldpNeighborEntry(
    val localPort: String,
    val chassisId: String,
    val remotePort: String,
    val systemName: String,
    val systemDescription: String? = null,
    val capabilities: String = "Bridge"
)

sealed interface VendorSpecificTelemetry {
    data class FortinetTelemetry(
        val firmwareVersion: String,
        val serialNumber: String,
        val cpuUsagePercent: Int,
        val memoryUsagePercent: Int,
        val activeSessions: Long,
        val haClusterState: String,
        val ipsecTunnels: Int,
        val avIpsSignatures: String
    ) : VendorSpecificTelemetry

    data class PaloAltoTelemetry(
        val panOsVersion: String,
        val serialNumber: String,
        val mgmtCpuPercent: Int,
        val dataPlaneCpuPercent: Int,
        val activeSessions: Long,
        val sessionUtilizationPercent: Int,
        val haState: String,
        val globalProtectTunnels: Int,
        val threatVersion: String
    ) : VendorSpecificTelemetry

    data class CiscoTelemetry(
        val cpu5s: Int,
        val cpu1m: Int,
        val cpu5m: Int,
        val memoryUsedBytes: Long,
        val memoryFreeBytes: Long,
        val asaConnections: Long? = null,
        val failoverState: String? = null,
        val temperatures: List<String> = emptyList(),
        val powerSupplies: List<String> = emptyList()
    ) : VendorSpecificTelemetry

    data class MikroTikTelemetry(
        val boardName: String,
        val routerOsVersion: String,
        val voltage: Float?,
        val temperatureCelsius: Float?,
        val cpuLoadPercent: Int,
        val freeMemoryBytes: Long,
        val activeDhcpLeases: Int
    ) : VendorSpecificTelemetry

    data class JuniperTelemetry(
        val junosVersion: String,
        val reCpuPercent: Int,
        val reMemoryPercent: Int,
        val reTemperatureCelsius: Float?,
        val firewallSessions: Long,
        val bgpPeerCount: Int
    ) : VendorSpecificTelemetry

    data class PfSenseTelemetry(
        val osVersion: String,
        val pfStateTableCount: Long,
        val loadAverage: String,
        val memoryUsagePercent: Int,
        val wireguardPeers: Int
    ) : VendorSpecificTelemetry
}

data class SnmpDossier(
    val sysName: String? = null,
    val sysDescr: String? = null,
    val sysObjectId: String? = null,
    val sysUpTime: String? = null,
    val sysLocation: String? = null,
    val sysContact: String? = null,
    val interfaces: List<NetworkInterfaceEntry> = emptyList(),
    val poePorts: List<PoePortEntry> = emptyList(),
    val routes: List<IpRouteEntry> = emptyList(),
    val arpEntries: List<ArpTableEntry> = emptyList(),
    val vlans: List<VlanEntry> = emptyList(),
    val macTable: List<MacForwardingEntry> = emptyList(),
    val cdpNeighbors: List<CdpNeighborEntry> = emptyList(),
    val lldpNeighbors: List<LldpNeighborEntry> = emptyList(),
    val chassisSerials: List<String> = emptyList(),
    val cpuUtilizationPercent: Int? = null,
    val memoryUtilizationPercent: Int? = null,
    val storageUtilizationPercent: Int? = null,
    val temperatureCelsius: Float? = null,
    val powerSupplyStatus: String? = null,
    val vendorTelemetry: VendorSpecificTelemetry? = null
)

data class AuthenticatedTelemetry(
    val commandOutputs: Map<String, String> = emptyMap(),
    val parsedData: Map<String, String> = emptyMap()
)

data class DeviceDossier(
    val targetHost: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val vendorFamily: VendorFamily = VendorFamily.UNKNOWN,
    val zeroAuth: ZeroAuthFingerprint = ZeroAuthFingerprint(),
    val snmpDossier: SnmpDossier? = null,
    val authTelemetry: AuthenticatedTelemetry? = null,
    val auditSummary: String = "",
    val confidenceScore: Float = 0.0f
)
