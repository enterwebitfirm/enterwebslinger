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
class GenericSnmpSshAdapter @Inject constructor(
    private val snmpClientEngine: SnmpClientEngine
) : FirewallVendorAdapter {

    override val vendor: FirewallVendor = FirewallVendor.GENERIC_SNMP_SSH

    override suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String?
    ): FirewallHealthTelemetry = withContext(Dispatchers.IO) {
        if (snmpCommunity.isNullOrBlank()) {
            throw IllegalStateException("SNMP community required to poll $host")
        }

        val oids = listOf(
            "1.3.6.1.2.1.1.1.0",       // sysDescr
            "1.3.6.1.2.1.1.3.0",       // sysUpTime
            "1.3.6.1.2.1.25.3.3.1.2.1" // hrProcessorLoad.1
        )
        val creds = SnmpCredentials(community = snmpCommunity)
        val res = snmpClientEngine.get(host, 161, oids, creds)
        if (res.isEmpty()) {
            throw IllegalStateException("No SNMP response from $host:161")
        }

        var model = "SNMP Managed Appliance"
        var firmware = "SNMPv2c"
        res["1.3.6.1.2.1.1.1.0"]?.let { descr ->
            firmware = descr.take(48)
            if (descr.contains("MikroTik", true)) {
                model = "MikroTik RouterOS"
            } else if (descr.contains("Juniper", true)) {
                model = "Juniper SRX Gateway"
            }
        }
        val cpu = res["1.3.6.1.2.1.25.3.3.1.2.1"]?.toIntOrNull() ?: 0
        val uptime = res["1.3.6.1.2.1.1.3.0"]?.toLongOrNull()?.div(100) ?: 0L

        FirewallHealthTelemetry(
            cpuPercent = cpu,
            haRole = HaClusterRole.STANDALONE,
            uptimeSeconds = uptime,
            model = model,
            firmwareVersion = firmware,
            serialNumber = host,
            cpuHistory = listOf(cpu)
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
        throw UnsupportedOperationException("Config export is not supported over generic SNMP.")
    }
}
