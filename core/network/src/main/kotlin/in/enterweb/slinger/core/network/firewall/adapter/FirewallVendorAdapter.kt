package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel

interface FirewallVendorAdapter {
    val vendor: FirewallVendor

    suspend fun fetchHealth(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String? = null
    ): FirewallHealthTelemetry

    suspend fun fetchInterfaces(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String? = null
    ): List<FirewallInterfaceStats>

    suspend fun fetchVpnTunnels(
        host: String,
        port: Int,
        authSecret: String?,
        snmpCommunity: String? = null
    ): List<FirewallVpnTunnel>

    suspend fun fetchRules(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallRule>

    suspend fun fetchServices(
        host: String,
        port: Int,
        authSecret: String?
    ): List<FirewallServiceStatus>

    suspend fun toggleRule(
        host: String,
        port: Int,
        authSecret: String?,
        ruleId: String,
        enable: Boolean
    ): Boolean

    suspend fun restartService(
        host: String,
        port: Int,
        authSecret: String?,
        serviceId: String
    ): Boolean

    suspend fun exportConfigBackup(
        host: String,
        port: Int,
        authSecret: String?
    ): FirewallConfigBackup
}
