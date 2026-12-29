package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.firewall.adapter.FirewallAdapterRegistry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDeviceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDropLog
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.network.firewall.model.HaClusterRole
import `in`.enterweb.slinger.core.network.tls.UntrustedCertificateException
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton

data class PolicyMatchResult(
    val matchedRule: FirewallRule?,
    val evaluatedAction: String,
    val matchExplanation: String,
    val evaluatedAtMs: Long = System.currentTimeMillis()
)

data class ZeroHitRuleReport(
    val totalRulesAudited: Int,
    val zeroHitRules: List<FirewallRule>,
    val staleRules90Days: List<FirewallRule>,
    val recommendedCleanups: Int
)

data class AclTranslationResult(
    val ciscoAclOriginal: String,
    val paloAltoXml: String,
    val fortinetCli: String,
    val pfSenseXml: String
)

data class DeviceLiveState(
    val deviceId: String,
    val status: FirewallDeviceStatus = FirewallDeviceStatus.ONLINE,
    val telemetry: FirewallHealthTelemetry = FirewallHealthTelemetry(),
    val interfaces: List<FirewallInterfaceStats> = emptyList(),
    val vpnTunnels: List<FirewallVpnTunnel> = emptyList(),
    val rules: List<FirewallRule> = emptyList(),
    val services: List<FirewallServiceStatus> = emptyList(),
    val lastPolledEpochMs: Long = 0L,
    val untrustedCert: UntrustedCertificateException? = null,
    val error: `in`.enterweb.slinger.core.security.errors.SlingerError? = null
)

@Singleton
class FirewallHubEngine @Inject constructor(
    private val adapterRegistry: FirewallAdapterRegistry,
    private val credentialVault: CredentialVault,
    private val writeGateController: WriteGateController,
    private val auditLogRepository: AuditLogRepository
) {

    private val deviceLiveStates = ConcurrentHashMap<String, DeviceLiveState>()
    private val previousInterfaceBytes = ConcurrentHashMap<String, Pair<Long, Long>>() // key: "$deviceId:$ifName" -> (rxBytes, txBytes)
    private val previousInterfaceTimestamps = ConcurrentHashMap<String, Long>()

    // Semaphore(6) for concurrent fleet polling
    private val pollingSemaphore = Semaphore(6)

    private val defaultRules = mutableListOf(
        FirewallRule("101", "MGMT_ALLOW_SSH", "LAN", "MGMT", "10.0.0.0/24", "10.0.0.1/32", "TCP", 22..22, "PERMIT", 4120L, System.currentTimeMillis() - 3600_000L),
        FirewallRule("102", "GUEST_BLOCK_INTERNAL", "GUEST", "LAN", "192.168.100.0/24", "10.0.0.0/8", "ANY", 0..65535, "DENY", 850L, System.currentTimeMillis() - 86400_000L),
        FirewallRule("103", "LEGACY_TELNET_PERMIT", "LAN", "LEGACY", "192.168.1.0/24", "192.168.1.250/32", "TCP", 23..23, "PERMIT", 0L, null),
        FirewallRule("104", "ALLOW_HTTPS_OUTBOUND", "LAN", "WAN", "192.168.0.0/16", "0.0.0.0/0", "TCP", 443..443, "PERMIT", 125430L, System.currentTimeMillis() - 60_000L),
        FirewallRule("105", "ALLOW_DNS_OUTBOUND", "LAN", "WAN", "192.168.0.0/16", "0.0.0.0/0", "UDP", 53..53, "PERMIT", 89400L, System.currentTimeMillis() - 120_000L),
        FirewallRule("106", "STALE_SNMP_MONITORING", "MGMT", "MONITOR", "10.10.10.0/24", "10.20.0.0/16", "UDP", 161..162, "PERMIT", 0L, System.currentTimeMillis() - (100L * 86400_000L)),
        FirewallRule("999", "DEFAULT_DENY_ALL", "ANY", "ANY", "0.0.0.0/0", "0.0.0.0/0", "ANY", 0..65535, "DENY", 31200L, System.currentTimeMillis() - 10_000L)
    )

    private val liveDropLogs = CopyOnWriteArrayList<FirewallDropLog>()

    /**
     * Concurrently polls all registered firewalls using Semaphore(6) on Dispatchers.IO.
     */
    suspend fun pollFleet(devices: List<FirewallDeviceEntity>): Map<String, DeviceLiveState> = withContext(Dispatchers.IO) {
        coroutineScope {
            val jobs = devices.map { device ->
                async {
                    pollingSemaphore.withPermit {
                        pollSingleDevice(device)
                    }
                }
            }
            jobs.awaitAll()
        }
        deviceLiveStates.toMap()
    }

    suspend fun pollSingleDevice(device: FirewallDeviceEntity): DeviceLiveState = withContext(Dispatchers.IO) {
        val vendorEnum = parseVendor(device.vendor)
        val adapter = adapterRegistry.getAdapter(vendorEnum)

        val secret = device.credentialVaultProfileId?.let { id ->
            credentialVault.getSecret(id)
        }

        val pollStartMs = System.currentTimeMillis()
        try {
            val health = adapter.fetchHealth(device.host, device.managementPort, secret, "public")
            val rawInterfaces = adapter.fetchInterfaces(device.host, device.managementPort, secret, "public")
            val vpn = adapter.fetchVpnTunnels(device.host, device.managementPort, secret, "public")
            val rules = adapter.fetchRules(device.host, device.managementPort, secret)
            val services = adapter.fetchServices(device.host, device.managementPort, secret)

            // Compute delta throughput for interfaces
            val now = System.currentTimeMillis()
            val computedInterfaces = rawInterfaces.map { ifStats ->
                val ifKey = "${device.id}:${ifStats.name}"
                val prevBytes = previousInterfaceBytes[ifKey]
                val prevTime = previousInterfaceTimestamps[ifKey]

                var rxRate = ifStats.rxRateBps
                var txRate = ifStats.txRateBps

                if (prevBytes != null && prevTime != null && now > prevTime) {
                    val dtSec = (now - prevTime) / 1000.0
                    if (dtSec > 0.0) {
                        val dRx = (ifStats.rxBytes - prevBytes.first).coerceAtLeast(0L)
                        val dTx = (ifStats.txBytes - prevBytes.second).coerceAtLeast(0L)
                        rxRate = ((dRx * 8) / dtSec).toLong()
                        txRate = ((dTx * 8) / dtSec).toLong()
                    }
                }

                previousInterfaceBytes[ifKey] = Pair(ifStats.rxBytes, ifStats.txBytes)
                previousInterfaceTimestamps[ifKey] = now

                ifStats.copy(rxRateBps = rxRate, txRateBps = txRate)
            }

            // Append sparkline histories
            val prevTelemetry = deviceLiveStates[device.id]?.telemetry
            val cpuHist = ((prevTelemetry?.cpuHistory ?: emptyList()) + health.cpuPercent).takeLast(10)
            val memHist = ((prevTelemetry?.memoryHistory ?: emptyList()) + health.memoryPercent).takeLast(10)
            val sessHist = ((prevTelemetry?.sessionHistory ?: emptyList()) + health.activeConnections).takeLast(10)

            val fullHealth = health.copy(
                cpuHistory = if (cpuHist.isNotEmpty()) cpuHist else listOf(health.cpuPercent),
                memoryHistory = if (memHist.isNotEmpty()) memHist else listOf(health.memoryPercent),
                sessionHistory = if (sessHist.isNotEmpty()) sessHist else listOf(health.activeConnections)
            )

            `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                hub = "PULSE",
                module = "FirewallHub",
                message = "Polled ${device.name} (${device.host}) ONLINE cpu=${health.cpuPercent}% mem=${health.memoryPercent}%",
                protocol = device.vendor,
                latencyMs = now - pollStartMs
            )

            val liveState = DeviceLiveState(
                deviceId = device.id,
                status = FirewallDeviceStatus.ONLINE,
                telemetry = fullHealth,
                interfaces = computedInterfaces,
                vpnTunnels = vpn,
                rules = rules,
                services = services,
                lastPolledEpochMs = now,
                error = null
            )
            deviceLiveStates[device.id] = liveState
            liveState
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val certErr = findUntrustedCert(e)
            val mappedErr = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                e, protocol = device.vendor, operation = "poll ${device.name} (${device.host}:${device.managementPort})"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError(
                hub = "PULSE",
                module = "FirewallHub",
                error = mappedErr,
                latencyMs = System.currentTimeMillis() - pollStartMs
            )
            val degraded = DeviceLiveState(
                deviceId = device.id,
                status = FirewallDeviceStatus.UNREACHABLE,
                telemetry = FirewallHealthTelemetry(
                    model = device.modelFirmware.ifBlank { device.vendor },
                    firmwareVersion = if (certErr != null) "Untrusted TLS Cert" else "${mappedErr.code}: ${mappedErr.userMessage.take(36)}",
                    serialNumber = device.serialNumber
                ),
                lastPolledEpochMs = System.currentTimeMillis(),
                untrustedCert = certErr,
                error = mappedErr
            )
            deviceLiveStates[device.id] = degraded
            degraded
        }
    }

    private fun findUntrustedCert(throwable: Throwable?): UntrustedCertificateException? {
        var cur = throwable
        while (cur != null) {
            if (cur is UntrustedCertificateException) return cur
            cur = cur.cause
        }
        return null
    }

    fun getDeviceLiveState(deviceId: String): DeviceLiveState? = deviceLiveStates[deviceId]

    /**
     * Biometric-gated rule toggle.
     */
    suspend fun toggleRuleGated(
        device: FirewallDeviceEntity,
        rule: FirewallRule,
        enable: Boolean
    ): Pair<WriteGateResult, Boolean> {
        val diff = buildString {
            appendLine("--- Firewall Policy: ${rule.name} (Active)")
            appendLine("+++ Firewall Policy: ${rule.name} (Proposed Change)")
            appendLine("Device: ${device.name} [${device.vendor}] @ ${device.host}:${device.managementPort}")
            appendLine("- Status: ${if (rule.isEnabled) "ENABLED" else "DISABLED"}")
            appendLine("+ Status: ${if (enable) "ENABLED" else "DISABLED"}")
            appendLine("Source: ${rule.sourceZone} (${rule.sourceCidr}) -> Dest: ${rule.destZone} (${rule.destCidr})")
            appendLine("Protocol: ${rule.protocol} | Action: ${rule.action}")
        }

        val action = WriteGateAction(
            actionId = "FW_RULE_TOGGLE_${rule.ruleId}",
            title = "${if (enable) "Enable" else "Disable"} Firewall Rule",
            targetDescription = "${rule.name} on ${device.name}",
            proposedDiff = diff,
            isHighRisk = true
        )

        val gateResult = writeGateController.requestConfirmation(action)
        if (gateResult !is WriteGateResult.Approved) {
            auditLogRepository.recordEvent(
                workspaceId = device.workspaceId,
                category = "WRITE_GATE",
                actor = "LocalAdmin",
                target = "${device.name} (${device.host})",
                actionSummary = "Toggle Rule ${rule.name} to $enable",
                diffOrPayload = diff,
                outcome = "CANCELLED"
            )
            return Pair(gateResult, false)
        }

        val vendorEnum = parseVendor(device.vendor)
        val adapter = adapterRegistry.getAdapter(vendorEnum)
        val secret = device.credentialVaultProfileId?.let { credentialVault.getSecret(it) }
        val success = try {
            adapter.toggleRule(device.host, device.managementPort, secret, rule.ruleId, enable)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                e, protocol = device.vendor, operation = "toggleRule ${rule.ruleId}"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "FirewallHub", mapped)
            false
        }

        // Update local live state
        if (success) {
            val current = deviceLiveStates[device.id]
            if (current != null) {
                val updatedRules = current.rules.map {
                    if (it.ruleId == rule.ruleId) it.copy(isEnabled = enable) else it
                }
                deviceLiveStates[device.id] = current.copy(rules = updatedRules)
            }
        }

        // Record immutable audit log
        auditLogRepository.recordEvent(
            workspaceId = device.workspaceId,
            category = "WRITE_GATE",
            actor = "BiometricVerifiedUser",
            target = "${device.name} (${device.host})",
            actionSummary = "Rule '${rule.name}' set to ${if (enable) "ENABLED" else "DISABLED"}",
            diffOrPayload = diff,
            outcome = if (success) "SUCCESS" else "FAILURE"
        )

        return Pair(gateResult, success)
    }

    /**
     * Biometric-gated service restart.
     */
    suspend fun restartServiceGated(
        device: FirewallDeviceEntity,
        service: FirewallServiceStatus
    ): Pair<WriteGateResult, Boolean> {
        val diff = buildString {
            appendLine("--- Service: ${service.name}")
            appendLine("+++ Action: RESTART")
            appendLine("Device: ${device.name} [${device.vendor}] @ ${device.host}")
            appendLine("Warning: Restarting security daemon may temporarily interrupt traffic inspection.")
        }

        val action = WriteGateAction(
            actionId = "FW_SERVICE_RESTART_${service.serviceId}",
            title = "Restart Security Service",
            targetDescription = "${service.name} on ${device.name}",
            proposedDiff = diff,
            isHighRisk = true
        )

        val gateResult = writeGateController.requestConfirmation(action)
        if (gateResult !is WriteGateResult.Approved) {
            return Pair(gateResult, false)
        }

        val vendorEnum = parseVendor(device.vendor)
        val adapter = adapterRegistry.getAdapter(vendorEnum)
        val secret = device.credentialVaultProfileId?.let { credentialVault.getSecret(it) }
        val success = try {
            adapter.restartService(device.host, device.managementPort, secret, service.serviceId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                e, protocol = device.vendor, operation = "restartService ${service.serviceId}"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "FirewallHub", mapped)
            false
        }

        auditLogRepository.recordEvent(
            workspaceId = device.workspaceId,
            category = "WRITE_GATE",
            actor = "BiometricVerifiedUser",
            target = "${device.name} (${device.host})",
            actionSummary = "Service '${service.name}' restarted",
            diffOrPayload = diff,
            outcome = if (success) "SUCCESS" else "FAILURE"
        )

        return Pair(gateResult, success)
    }

    /**
     * Biometric-gated config backup export.
     */
    suspend fun exportConfigBackupGated(
        device: FirewallDeviceEntity
    ): Pair<WriteGateResult, FirewallConfigBackup?> {
        val diff = buildString {
            appendLine("Action: Export Full Running Configuration")
            appendLine("Target: ${device.name} [${device.vendor}] @ ${device.host}")
            appendLine("Classification: HIGH-RISK CREDENTIAL & POLICY EXPORT")
            appendLine("Diff: Generating encrypted export payload...")
        }

        val action = WriteGateAction(
            actionId = "FW_BACKUP_EXPORT_${device.id}",
            title = "Export Firewall Configuration",
            targetDescription = "Running config from ${device.name}",
            proposedDiff = diff,
            isHighRisk = true
        )

        val gateResult = writeGateController.requestConfirmation(action)
        if (gateResult !is WriteGateResult.Approved) {
            return Pair(gateResult, null)
        }

        val vendorEnum = parseVendor(device.vendor)
        val adapter = adapterRegistry.getAdapter(vendorEnum)
        val secret = device.credentialVaultProfileId?.let { credentialVault.getSecret(it) }
        val backup = try {
            adapter.exportConfigBackup(device.host, device.managementPort, secret)
        } catch (e: Exception) {
            auditLogRepository.recordEvent(
                workspaceId = device.workspaceId,
                category = "BACKUP_EVENT",
                actor = "BiometricVerifiedUser",
                target = "${device.name} (${device.host})",
                actionSummary = "Config backup export failed: ${e.message}",
                diffOrPayload = diff,
                outcome = "FAILURE"
            )
            return Pair(gateResult, null)
        }

        auditLogRepository.recordEvent(
            workspaceId = device.workspaceId,
            category = "BACKUP_EVENT",
            actor = "BiometricVerifiedUser",
            target = "${device.name} (${device.host})",
            actionSummary = "Exported config backup: ${backup.filename} (${backup.content.size} bytes)",
            diffOrPayload = diff,
            outcome = "SUCCESS"
        )

        return Pair(gateResult, backup)
    }

    // 5-Tuple Policy Match Simulator
    fun testPolicyMatch(
        sourceIp: String,
        destIp: String,
        protocol: String,
        destPort: Int,
        activeRules: List<FirewallRule> = defaultRules
    ): PolicyMatchResult {
        for (rule in activeRules.filter { it.isEnabled }) {
            val protoMatch = rule.protocol.equals("ANY", ignoreCase = true) || rule.protocol.equals(protocol, ignoreCase = true)
            val portMatch = destPort in rule.destPortRange
            val srcMatch = isIpInCidr(sourceIp, rule.sourceCidr)
            val dstMatch = isIpInCidr(destIp, rule.destCidr)

            if (protoMatch && portMatch && srcMatch && dstMatch) {
                return PolicyMatchResult(
                    matchedRule = rule,
                    evaluatedAction = rule.action,
                    matchExplanation = "Matched Rule ID ${rule.ruleId} ('${rule.name}') -> Action: ${rule.action}"
                )
            }
        }

        return PolicyMatchResult(
            matchedRule = null,
            evaluatedAction = "IMPLICIT_DENY",
            matchExplanation = "No explicit matching rule found; evaluated to implicit default DENY"
        )
    }

    // Zero-Hit & Stale Rule Auditing
    fun auditZeroHitRules(rules: List<FirewallRule> = defaultRules): ZeroHitRuleReport {
        val now = System.currentTimeMillis()
        val ninetyDaysMs = 90L * 86400_000L

        val zeroHit = rules.filter { it.hitCount == 0L }
        val stale90 = rules.filter {
            val last = it.lastHitEpochMs
            it.hitCount > 0L && last != null && (now - last) > ninetyDaysMs
        }

        return ZeroHitRuleReport(
            totalRulesAudited = rules.size,
            zeroHitRules = zeroHit,
            staleRules90Days = stale90,
            recommendedCleanups = zeroHit.size + stale90.size
        )
    }

    // Cross-Vendor ACL Translation
    fun translateCiscoAcl(ciscoAcl: String): AclTranslationResult {
        val tokens = ciscoAcl.trim().split(Regex("\\s+"))
        var action = "permit"
        var proto = "tcp"
        var src = "any"
        var dst = "any"
        var port = "any"

        var idx = 0
        if (tokens.isNotEmpty() && tokens[0].equals("access-list", ignoreCase = true)) {
            idx = 2
            if (idx < tokens.size && tokens[idx].equals("extended", ignoreCase = true)) idx++
            if (idx < tokens.size) action = tokens[idx++]
            if (idx < tokens.size) proto = tokens[idx++]
            if (idx < tokens.size) {
                if (tokens[idx].equals("host", ignoreCase = true)) {
                    src = "${tokens[idx + 1]}/32"; idx += 2
                } else if (idx + 1 < tokens.size && tokens[idx + 1].contains(".")) {
                    src = "${tokens[idx]}/${maskToPrefix(tokens[idx + 1])}"; idx += 2
                } else {
                    src = tokens[idx++]
                }
            }
            if (idx < tokens.size) {
                if (tokens[idx].equals("host", ignoreCase = true)) {
                    dst = "${tokens[idx + 1]}/32"; idx += 2
                } else if (idx + 1 < tokens.size && tokens[idx + 1].contains(".")) {
                    dst = "${tokens[idx]}/${maskToPrefix(tokens[idx + 1])}"; idx += 2
                } else {
                    dst = tokens[idx++]
                }
            }
            if (idx < tokens.size && tokens[idx].equals("eq", ignoreCase = true)) {
                port = tokens.getOrNull(idx + 1) ?: "any"
            }
        }

        val panAction = if (action.equals("permit", ignoreCase = true)) "allow" else "deny"
        val panXml = """
            <entry name="RULE_MIGRATED_${port.uppercase()}">
                <to><member>untrust</member></to>
                <from><member>trust</member></from>
                <source><member>$src</member></source>
                <destination><member>$dst</member></destination>
                <service><member>service-tcp-$port</member></service>
                <action>$panAction</action>
            </entry>
        """.trimIndent()

        val fortinetCli = """
            config firewall policy
                edit 0
                    set name "RULE_MIGRATED_${port.uppercase()}"
                    set srcintf "port1"
                    set dstintf "port2"
                    set srcaddr "$src"
                    set dstaddr "$dst"
                    set action ${if (action.equals("permit", ignoreCase = true)) "accept" else "deny"}
                    set schedule "always"
                    set service "${if (port != "any") "TCP_$port" else "ALL"}"
                next
            end
        """.trimIndent()

        val pfSenseXml = """
            <rule>
                <type>${if (action.equals("permit", ignoreCase = true)) "pass" else "block"}</type>
                <interface>lan</interface>
                <ipprotocol>inet</ipprotocol>
                <protocol>$proto</protocol>
                <source><address>$src</address></source>
                <destination><address>$dst</address><port>$port</port></destination>
                <descr>Migrated from Cisco ACL</descr>
            </rule>
        """.trimIndent()

        return AclTranslationResult(
            ciscoAclOriginal = ciscoAcl,
            paloAltoXml = panXml,
            fortinetCli = fortinetCli,
            pfSenseXml = pfSenseXml
        )
    }

    fun recordDropLog(log: FirewallDropLog) {
        liveDropLogs.add(log)
        if (liveDropLogs.size > 200) {
            liveDropLogs.removeAt(0)
        }
    }

    suspend fun fetchLiveDropLogs(maxEntries: Int = 10): List<FirewallDropLog> = withContext(Dispatchers.IO) {
        liveDropLogs.takeLast(maxEntries).reversed()
    }

    fun generateRulePushDiff(newRule: FirewallRule): String {
        return buildString {
            appendLine("--- /etc/firewall/rules.v4 (Active)")
            appendLine("+++ /etc/firewall/rules.v4 (Staged Candidate)")
            appendLine("@@ -100,5 +100,6 @@")
            appendLine("+ rule id: ${newRule.ruleId}")
            appendLine("+ name: ${newRule.name}")
            appendLine("+ src: ${newRule.sourceCidr} -> dst: ${newRule.destCidr}")
            appendLine("+ proto: ${newRule.protocol} port: ${newRule.destPortRange}")
            appendLine("+ action: ${newRule.action}")
        }
    }

    fun applyRule(rule: FirewallRule) {
        defaultRules.removeAll { it.ruleId == rule.ruleId }
        defaultRules.add(0, rule)
    }

    fun getRules(): List<FirewallRule> = defaultRules.toList()

    private fun parseVendor(vendorStr: String): FirewallVendor {
        return try {
            FirewallVendor.valueOf(vendorStr)
        } catch (_: Exception) {
            FirewallVendor.GENERIC_SNMP_SSH
        }
    }

    private fun isIpInCidr(ip: String, cidr: String): Boolean {
        if (cidr == "0.0.0.0/0" || cidr.equals("ANY", ignoreCase = true)) return true
        return try {
            val parts = cidr.split("/")
            val baseIp = InetAddress.getByName(parts[0]).address
            val targetIp = InetAddress.getByName(ip).address
            val prefix = if (parts.size > 1) parts[1].toInt() else 32

            if (baseIp.size != targetIp.size) return false

            var bitsLeft = prefix
            for (i in baseIp.indices) {
                val mask = when {
                    bitsLeft >= 8 -> 0xFF
                    bitsLeft > 0 -> (0xFF shl (8 - bitsLeft)) and 0xFF
                    else -> 0
                }
                if ((baseIp[i].toInt() and mask) != (targetIp[i].toInt() and mask)) {
                    return false
                }
                bitsLeft -= 8
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun maskToPrefix(mask: String): Int {
        return try {
            val bytes = InetAddress.getByName(mask).address
            var count = 0
            for (b in bytes) {
                count += Integer.bitCount(b.toInt() and 0xFF)
            }
            count
        } catch (_: Exception) {
            24
        }
    }
}
