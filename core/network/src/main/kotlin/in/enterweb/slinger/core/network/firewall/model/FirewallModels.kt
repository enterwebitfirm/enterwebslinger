package `in`.enterweb.slinger.core.network.firewall.model

enum class FirewallVendor(val displayName: String, val defaultPort: Int) {
    SOPHOS_SFOS("Sophos Firewall (SFOS)", 4444),
    FORTINET_FORTIOS("Fortinet FortiGate (FortiOS)", 443),
    PALO_ALTO_PANOS("Palo Alto Networks (PAN-OS)", 443),
    CISCO_ASA("Cisco ASA", 443),
    CISCO_FTD("Cisco Firepower / FTD", 443),
    CISCO_IOS_XE("Cisco IOS-XE Zone-Based FW", 443),
    OPNSENSE("OPNsense", 443),
    PFSENSE("pfSense", 443),
    MIKROTIK("MikroTik RouterOS", 8728),
    JUNIPER_SRX("Juniper SRX Junos", 443),
    GENERIC_SNMP_SSH("Generic Firewall (SNMP/SSH)", 161)
}

enum class FirewallProtocol {
    NATIVE_API,
    SNMP,
    SSH,
    NONE
}

enum class FirewallDeviceStatus {
    ONLINE,
    DEGRADED,
    UNREACHABLE,
    UNKNOWN
}

enum class HaClusterRole(val label: String) {
    PRIMARY_ACTIVE("Primary / Active"),
    STANDBY("Standby / Passive"),
    STANDALONE("Standalone"),
    SYNC_DEGRADED("Sync Degraded")
}

data class FirewallHealthTelemetry(
    val cpuPercent: Int = 0,
    val memoryPercent: Int = 0,
    val diskPercent: Int = 0,
    val activeConnections: Long = 0L,
    val temperatureCelsius: Double? = null,
    val haRole: HaClusterRole = HaClusterRole.STANDALONE,
    val haPeerIp: String? = null,
    val uptimeSeconds: Long = 0L,
    val model: String = "",
    val firmwareVersion: String = "",
    val serialNumber: String = "",
    val gatewayLatencyMs: Long? = null,
    val cpuHistory: List<Int> = emptyList(),
    val memoryHistory: List<Int> = emptyList(),
    val sessionHistory: List<Long> = emptyList()
)

data class FirewallInterfaceStats(
    val name: String,
    val type: String = "PHYSICAL", // WAN, LAN, DMZ, VLAN, TUNNEL, PHYSICAL
    val isUp: Boolean = true,
    val speedMbps: Long = 1000L,
    val macAddress: String? = null,
    val ipv4Cidr: String? = null,
    val ipv6Cidr: String? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val rxRateBps: Long = 0L, // live throughput calculated from delta
    val txRateBps: Long = 0L, // live throughput calculated from delta
    val rxErrors: Long = 0L,
    val txErrors: Long = 0L,
    val rxDrops: Long = 0L,
    val txDrops: Long = 0L,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

data class FirewallVpnTunnel(
    val tunnelId: String,
    val name: String,
    val type: String = "IPSEC_S2S", // IPSEC_S2S, SSL_VPN, WIREGUARD
    val status: String = "UP", // UP, DOWN, NEGOTIATING
    val remotePeer: String = "",
    val localSubnet: String = "",
    val remoteSubnet: String = "",
    val encryption: String = "AES-256-GCM",
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val connectedClients: Int = 0
)

data class FirewallRule(
    val ruleId: String,
    val name: String,
    val sourceZone: String = "LAN",
    val destZone: String = "WAN",
    val sourceCidr: String = "0.0.0.0/0",
    val destCidr: String = "0.0.0.0/0",
    val protocol: String = "ANY",
    val destPortRange: IntRange = 0..65535,
    val action: String = "PERMIT", // PERMIT, DENY, REJECT
    val hitCount: Long = 0L,
    val lastHitEpochMs: Long? = null,
    val isEnabled: Boolean = true
)

data class FirewallServiceStatus(
    val serviceId: String,
    val name: String,
    val description: String = "",
    val isRunning: Boolean = true,
    val canRestart: Boolean = true
)

data class FirewallDropLog(
    val timestamp: String,
    val sourceIp: String,
    val sourcePort: Int,
    val destIp: String,
    val destPort: Int,
    val protocol: String,
    val ruleId: String,
    val reason: String
)

data class FirewallConfigBackup(
    val vendor: FirewallVendor,
    val filename: String,
    val content: ByteArray,
    val timestampEpochMs: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as FirewallConfigBackup
        return filename == other.filename && content.contentEquals(other.content)
    }

    override fun hashCode(): Int {
        var result = filename.hashCode()
        result = 31 * result + content.contentHashCode()
        return result
    }
}
