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
class CiscoFirewallAdapter @Inject constructor(
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.CISCO_ASA

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (snmpCommunity.isNullOrBlank()) {
            throw IllegalStateException("SNMP community required to poll Cisco ASA $host")
        }

        val oids = listOf(
            "1.3.6.1.4.1.9.9.109.1.1.1.1.5.1",     // cpmCPUTotal5minRev
            "1.3.6.1.4.1.9.9.147.1.2.2.2.1.5.40.6", // ciscoConnCount
            "1.3.6.1.2.1.1.1.0",                   // sysDescr
            "1.3.6.1.2.1.1.3.0"                    // sysUpTime
        )
        val creds = SnmpCredentials(community = snmpCommunity)
        val res = snmpClientEngine.get(host, 161, oids, creds)
        if (res.isEmpty()) {
            throw IllegalStateException("No SNMP response from Cisco ASA $host:161")
        }

        val cpu = res["1.3.6.1.4.1.9.9.109.1.1.1.1.5.1"]?.toIntOrNull() ?: 0
        val sessions = res["1.3.6.1.4.1.9.9.147.1.2.2.2.1.5.40.6"]?.toLongOrNull() ?: 0L
        val sysDescr = res["1.3.6.1.2.1.1.1.0"].orEmpty()
        val uptime = res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.div(100) ?: 0L

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            activeConnections = sessions,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = "Cisco ASA / FTD",
            firmwareVersion = sysDescr.take(48).ifBlank { "ASA" },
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
        throw UnsupportedOperationException("Cisco ASA config backup requires SSH/ASDM REST session.")
    }
}
