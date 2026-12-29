package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.network.firewall.model.HaClusterRole
import `in`.enterweb.slinger.core.network.snmp.SnmpClientEngine
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PfSenseAdapter @Inject constructor(
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.PFSENSE

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (snmpCommunity.isNullOrBlank()) {
            throw IllegalStateException("SNMP community required to poll pfSense $host")
        }

        val oids = listOf(
            "1.3.6.1.4.1.12325.1.200.1.2.1.0", // pfStateTableCount (BEGEMOT-PF-MIB)
            "1.3.6.1.2.1.25.3.3.1.2.1",       // hrProcessorLoad.1
            "1.3.6.1.2.1.1.1.0",               // sysDescr
            "1.3.6.1.2.1.1.3.0"                // sysUpTime
        )
        val creds = SnmpCredentials(community = snmpCommunity)
        val res = snmpClientEngine.get(host, 161, oids, creds)
        if (res.isEmpty()) {
            throw IllegalStateException("No SNMP response from pfSense $host:161")
        }

        val sessions = res["1.3.6.1.4.1.12325.1.200.1.2.1.0"]?.toLongOrNull() ?: 0L
        val cpu = res["1.3.6.1.2.1.25.3.3.1.2.1"]?.toIntOrNull() ?: 0
        val sysDescr = res["1.3.6.1.2.1.1.1.0"].orEmpty()
        val uptime = res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.div(100) ?: 0L

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = "pfSense",
            firmwareVersion = sysDescr.take(48).ifBlank { "pfSense" },
            cpuHistory = listOf(cpu),
            sessionHistory = listOf(sessions)
        )
    }

    override suspend fun fetchInterfaces(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): List<FirewallInterfaceStats> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun fetchVpnTunnels(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): List<FirewallVpnTunnel> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun fetchServices(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallServiceStatus> = withContext(Dispatchers.IO) {
        emptyList()
    }

    override suspend fun toggleRule(
        host: String,
        port: Int,
        authSecret: String?,
        ruleId: String,
        enable: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        false
    }

    override suspend fun restartService(
        host: String,
        port: Int,
        authSecret: String?,
        serviceId: String
    ): Boolean = withContext(Dispatchers.IO) {
        false
    }

    override suspend fun exportConfigBackup(
        host: String,
        port: Int,
        authSecret: String?
    ): FirewallConfigBackup = withContext(Dispatchers.IO) {
        throw UnsupportedOperationException("pfSense config backup requires REST API package or SSH.")
    }
}
