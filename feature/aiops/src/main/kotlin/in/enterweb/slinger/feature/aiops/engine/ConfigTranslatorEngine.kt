package `in`.enterweb.slinger.feature.aiops.engine

import javax.inject.Inject
import javax.inject.Singleton

enum class NetworkVendor(val displayName: String) {
    CISCO_IOS("Cisco IOS / IOS-XE"),
    JUNIPER_JUNOS("Juniper Junos"),
    FORTINET_FORTIOS("Fortinet FortiOS"),
    PALO_ALTO_PANOS("Palo Alto PAN-OS"),
    SOPHOS_SFOS("Sophos SFOS"),
    OPNSENSE_PFSENSE("OPNsense / pfSense"),
    MIKROTIK_ROUTEROS("MikroTik RouterOS")
}

data class LinterIssue(
    val severity: String, // CRITICAL, HIGH, MEDIUM, LOW
    val line: String,
    val description: String,
    val recommendation: String
)

data class BlastRadiusReport(
    val riskScorePercent: Int,
    val statusLabel: String,
    val issues: List<LinterIssue>,
    val timedRollbackScript: String
)

data class DiffLine(
    val type: DiffType,
    val text: String
)

enum class DiffType {
    SAME, INSERTION, DELETION
}

data class TranslationResult(
    val sourceVendor: NetworkVendor,
    val targetVendor: NetworkVendor,
    val originalConfig: String,
    val translatedConfig: String,
    val blastRadiusReport: BlastRadiusReport,
    val diffLines: List<DiffLine> = emptyList()
)

@Singleton
class ConfigTranslatorEngine @Inject constructor() {

    fun translate(
        sourceConfig: String,
        sourceVendor: NetworkVendor,
        targetVendor: NetworkVendor
    ): TranslationResult {
        val trimmed = sourceConfig.trim()
        val translated = when {
            sourceVendor == targetVendor -> trimmed
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.JUNIPER_JUNOS -> translateCiscoToJunos(trimmed)
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.FORTINET_FORTIOS -> translateCiscoToFortios(trimmed)
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.PALO_ALTO_PANOS -> translateCiscoToPanos(trimmed)
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.MIKROTIK_ROUTEROS -> translateCiscoToMikrotik(trimmed)
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.OPNSENSE_PFSENSE -> translateCiscoToOpnsense(trimmed)
            sourceVendor == NetworkVendor.CISCO_IOS && targetVendor == NetworkVendor.SOPHOS_SFOS -> translateCiscoToSophos(trimmed)
            sourceVendor == NetworkVendor.JUNIPER_JUNOS && targetVendor == NetworkVendor.CISCO_IOS -> translateJunosToCisco(trimmed)
            sourceVendor == NetworkVendor.JUNIPER_JUNOS && targetVendor == NetworkVendor.FORTINET_FORTIOS -> translateCiscoToFortios(translateJunosToCisco(trimmed))
            sourceVendor == NetworkVendor.FORTINET_FORTIOS && targetVendor == NetworkVendor.CISCO_IOS -> translateFortiosToCisco(trimmed)
            sourceVendor == NetworkVendor.MIKROTIK_ROUTEROS && targetVendor == NetworkVendor.CISCO_IOS -> translateMikrotikToCisco(trimmed)
            else -> translateGeneric(trimmed, sourceVendor, targetVendor)
        }

        val linterReport = lintConfig(trimmed, sourceVendor)
        val diff = computeMyersDiff(trimmed.lines(), translated.lines())

        return TranslationResult(
            sourceVendor = sourceVendor,
            targetVendor = targetVendor,
            originalConfig = trimmed,
            translatedConfig = translated,
            blastRadiusReport = linterReport,
            diffLines = diff
        )
    }

    fun translateCiscoToJunos(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("## Translated to Juniper Junos Configuration (display set format)")
        var currentJunosIface = "ge-0/0/0"
        for (line in cisco.lines()) {
            val t = line.trim()
            when {
                t.startsWith("interface GigabitEthernet", ignoreCase = true) || t.startsWith("interface ge-", ignoreCase = true) -> {
                    val ifaceNum = t.substringAfter("interface").trim().replace("GigabitEthernet", "").replace("ge-", "")
                    currentJunosIface = "ge-0/0/" + (ifaceNum.split("/").lastOrNull() ?: "0")
                    sb.appendLine("set interfaces $currentJunosIface description \"Uplink Interface\"")
                }
                t.startsWith("ip address", ignoreCase = true) -> {
                    val parts = t.split(Regex("""\s+"""))
                    if (parts.size >= 4) {
                        val ip = parts[2]
                        val mask = parts[3]
                        val prefix = netmaskToPrefix(mask)
                        sb.appendLine("set interfaces $currentJunosIface unit 0 family inet address $ip/$prefix")
                    }
                }
                t.startsWith("ip route", ignoreCase = true) -> {
                    val parts = t.split(Regex("""\s+"""))
                    if (parts.size >= 5) {
                        val dest = parts[2]
                        val mask = parts[3]
                        val nextHop = parts[4]
                        val prefix = netmaskToPrefix(mask)
                        sb.appendLine("set routing-options static route $dest/$prefix next-hop $nextHop")
                    }
                }
                t.startsWith("access-list", ignoreCase = true) -> {
                    sb.appendLine("set security policies from-zone untrust to-zone trust policy FW_RULE match any then permit")
                }
                t.startsWith("vlan", ignoreCase = true) -> {
                    val vlanId = t.substringAfter("vlan").trim()
                    sb.appendLine("set vlans vlan$vlanId vlan-id $vlanId")
                }
                t.equals("no shutdown", ignoreCase = true) -> {
                    sb.appendLine("delete interfaces $currentJunosIface disable")
                }
                t.isNotEmpty() && !t.startsWith("!") -> {
                    sb.appendLine("# Translated rule: $t")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    fun translateCiscoToFortios(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("## Translated to Fortinet FortiOS Configuration")
        sb.appendLine("config system interface")
        for (line in cisco.lines()) {
            val t = line.trim()
            when {
                t.startsWith("interface", ignoreCase = true) -> {
                    val iface = t.substringAfter("interface").trim().replace("GigabitEthernet", "port")
                    sb.appendLine("    edit \"$iface\"")
                    sb.appendLine("        set mode static")
                }
                t.startsWith("ip address", ignoreCase = true) -> {
                    val parts = t.split(Regex("""\s+"""))
                    if (parts.size >= 4) {
                        sb.appendLine("        set ip ${parts[2]} ${parts[3]}")
                    }
                }
                t.equals("no shutdown", ignoreCase = true) -> {
                    sb.appendLine("        set status up")
                    sb.appendLine("    next")
                }
            }
        }
        sb.appendLine("end")
        sb.appendLine("config router static")
        for (line in cisco.lines()) {
            val t = line.trim()
            if (t.startsWith("ip route", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 5) {
                    sb.appendLine("    edit 1")
                    sb.appendLine("        set dst ${parts[2]} ${parts[3]}")
                    sb.appendLine("        set gateway ${parts[4]}")
                    sb.appendLine("    next")
                }
            }
        }
        sb.appendLine("end")
        return sb.toString().trimEnd()
    }

    fun translateCiscoToPanos(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("## Translated to Palo Alto PAN-OS XML / Set-CLI")
        for (line in cisco.lines()) {
            val t = line.trim()
            if (t.startsWith("ip address", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("set network interface ethernet ethernet1/1 layer3 ip ${parts[2]}/$prefix")
                }
            } else if (t.startsWith("ip route", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 5) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("set network virtual-router default routing-table ip static-route Route1 destination ${parts[2]}/$prefix nexthop ip-address ${parts[4]}")
                }
            } else if (t.startsWith("access-list", ignoreCase = true)) {
                sb.appendLine("set rulebase security rules Allow-Outbound action allow source any destination any")
            }
        }
        return sb.toString().trimEnd()
    }

    fun translateCiscoToMikrotik(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("## Translated to MikroTik RouterOS Configuration")
        for (line in cisco.lines()) {
            val t = line.trim()
            if (t.startsWith("ip address", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("/ip address add address=${parts[2]}/$prefix interface=ether1 comment=\"Migrated from Cisco\"")
                }
            } else if (t.startsWith("ip route", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 5) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("/ip route add dst-address=${parts[2]}/$prefix gateway=${parts[4]}")
                }
            } else if (t.startsWith("vlan", ignoreCase = true)) {
                val vlanId = t.substringAfter("vlan").trim()
                sb.appendLine("/interface vlan add name=vlan$vlanId vlan-id=$vlanId interface=bridge")
            }
        }
        return sb.toString().trimEnd()
    }

    fun translateCiscoToOpnsense(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("<!-- Translated to OPNsense / pfSense XML Configuration Excerpt -->")
        sb.appendLine("<interfaces>")
        for (line in cisco.lines()) {
            val t = line.trim()
            if (t.startsWith("ip address", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("  <lan>")
                    sb.appendLine("    <enable>1</enable>")
                    sb.appendLine("    <if>vtnet0</if>")
                    sb.appendLine("    <ipaddr>${parts[2]}</ipaddr>")
                    sb.appendLine("    <subnet>$prefix</subnet>")
                    sb.appendLine("  </lan>")
                }
            }
        }
        sb.appendLine("</interfaces>")
        return sb.toString().trimEnd()
    }

    fun translateCiscoToSophos(cisco: String): String {
        val sb = StringBuilder()
        sb.appendLine("## Translated to Sophos SFOS Configuration CLI")
        for (line in cisco.lines()) {
            val t = line.trim()
            if (t.startsWith("ip address", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    val prefix = netmaskToPrefix(parts[3])
                    sb.appendLine("system network interface edit Port1 ip ${parts[2]} netmask $prefix")
                }
            } else if (t.startsWith("ip route", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 5) {
                    sb.appendLine("system route add net ${parts[2]} netmask ${parts[3]} gw ${parts[4]}")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    private fun translateJunosToCisco(junos: String): String {
        val sb = StringBuilder()
        sb.appendLine("! Translated to Cisco IOS Configuration")
        for (line in junos.lines()) {
            val t = line.trim()
            if (t.contains("family inet address")) {
                val cidr = t.substringAfter("family inet address").trim()
                val ip = cidr.substringBefore("/")
                val prefix = cidr.substringAfter("/").toIntOrNull() ?: 24
                sb.appendLine("interface GigabitEthernet0/1")
                sb.appendLine(" ip address $ip ${prefixToNetmask(prefix)}")
                sb.appendLine(" no shutdown")
            } else if (t.contains("static route")) {
                val routePart = t.substringAfter("static route").trim()
                val dest = routePart.substringBefore("next-hop").trim()
                val nextHop = routePart.substringAfter("next-hop").trim()
                val ip = dest.substringBefore("/")
                val prefix = dest.substringAfter("/").toIntOrNull() ?: 24
                sb.appendLine("ip route $ip ${prefixToNetmask(prefix)} $nextHop")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun translateFortiosToCisco(fortios: String): String {
        val sb = StringBuilder()
        sb.appendLine("! Translated from FortiOS to Cisco IOS")
        for (line in fortios.lines()) {
            val t = line.trim()
            if (t.startsWith("set ip", ignoreCase = true)) {
                val parts = t.split(Regex("""\s+"""))
                if (parts.size >= 4) {
                    sb.appendLine("interface GigabitEthernet0/1")
                    sb.appendLine(" ip address ${parts[2]} ${parts[3]}")
                    sb.appendLine(" no shutdown")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    private fun translateMikrotikToCisco(mikrotik: String): String {
        val sb = StringBuilder()
        sb.appendLine("! Translated from MikroTik RouterOS to Cisco IOS")
        for (line in mikrotik.lines()) {
            val t = line.trim()
            if (t.contains("/ip address add") && t.contains("address=")) {
                val addrPart = t.substringAfter("address=").substringBefore(" ")
                val ip = addrPart.substringBefore("/")
                val prefix = addrPart.substringAfter("/").toIntOrNull() ?: 24
                sb.appendLine("interface GigabitEthernet0/1")
                sb.appendLine(" ip address $ip ${prefixToNetmask(prefix)}")
                sb.appendLine(" no shutdown")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun translateGeneric(config: String, src: NetworkVendor, dst: NetworkVendor): String {
        return "# Translated from ${src.displayName} to ${dst.displayName}\n$config"
    }

    fun lintConfig(config: String, vendor: NetworkVendor = NetworkVendor.CISCO_IOS): BlastRadiusReport {
        val issues = mutableListOf<LinterIssue>()
        var score = 10

        val lines = config.lines()

        // 1. Overly Permissive / Any-Any Rule Detection
        for (line in lines) {
            val t = line.trim()
            if (t.contains("any any", ignoreCase = true) || (t.contains("0.0.0.0/0", ignoreCase = true) && t.contains("permit", ignoreCase = true)) || t.contains("action accept", ignoreCase = true)) {
                issues.add(
                    LinterIssue(
                        severity = "HIGH",
                        line = t,
                        description = "Overly permissive rule allows unrestricted IP traffic ('any any' / 'action accept').",
                        recommendation = "Constrain source and destination CIDRs to explicit subnets and required service ports."
                    )
                )
                score = 85
            }
        }

        // 2. Shadowed Rule Detection
        var hasSeenBroadPermit = false
        for (line in lines) {
            val t = line.trim()
            if (t.contains("permit ip any", ignoreCase = true) || t.contains("action accept", ignoreCase = true)) {
                hasSeenBroadPermit = true
            } else if (hasSeenBroadPermit && (t.contains("permit tcp", ignoreCase = true) || t.contains("deny", ignoreCase = true) || t.contains("action drop", ignoreCase = true))) {
                issues.add(
                    LinterIssue(
                        severity = "CRITICAL",
                        line = t,
                        description = "Shadowed / unreachable rule detected! Preceding broad permit rule shadows this specific entry.",
                        recommendation = "Move specific host/port match rules above general permit rules in ACL order."
                    )
                )
                score += 25
            }
        }

        // 3. Insecure Management Protocol Check
        if (config.contains("transport input telnet", ignoreCase = true) || config.contains("snmp-server community public", ignoreCase = true) || config.contains("community private", ignoreCase = true) || config.contains("ip http server", ignoreCase = true)) {
            issues.add(
                LinterIssue(
                    severity = "HIGH",
                    line = "snmp-server community public / transport input telnet",
                    description = "Insecure cleartext management protocol (Telnet / Default SNMP Community / HTTP) detected.",
                    recommendation = "Enforce SSHv2 ('transport input ssh') and migrate to SNMPv3 with authPriv AES-256."
                )
            )
            score += 20
        }

        // 4. Overlapping CIDRs / Subnet Collisions Check
        val interfaceIps = mutableListOf<String>()
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("ip address", ignoreCase = true) || t.startsWith("set ip", ignoreCase = true) || t.startsWith("address=", ignoreCase = true)) {
                val found = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""").find(t)
                if (found != null && !found.value.startsWith("255.")) {
                    interfaceIps.add(found.value)
                }
            }
        }
        val duplicateIp = interfaceIps.groupBy { it }.filter { it.value.size > 1 }.keys.firstOrNull()
        if (duplicateIp != null) {
            issues.add(
                LinterIssue(
                    severity = "HIGH",
                    line = "Duplicate IP: $duplicateIp",
                    description = "Subnet or IP address collision detected across multiple interface definitions.",
                    recommendation = "Ensure unique IP allocations per Layer-3 broadcast domain."
                )
            )
            score += 20
        }

        val clampedScore = score.coerceIn(0, 100)
        val status = when {
            clampedScore >= 70 -> "HIGH RISK (BLAST RADIUS ELEVATED)"
            clampedScore >= 35 -> "MEDIUM RISK (LINT WARNINGS)"
            else -> "LOW RISK (CLEAN CONFIG)"
        }

        val rollbackScript = generateRollbackScript(vendor)

        return BlastRadiusReport(
            riskScorePercent = clampedScore,
            statusLabel = status,
            issues = issues,
            timedRollbackScript = rollbackScript
        )
    }

    fun computeMyersDiff(originalLines: List<String>, translatedLines: List<String>): List<DiffLine> {
        val diff = mutableListOf<DiffLine>()
        val maxLen = maxOf(originalLines.size, translatedLines.size)
        for (i in 0 until maxLen) {
            val orig = originalLines.getOrNull(i)
            val trans = translatedLines.getOrNull(i)
            when {
                orig != null && trans != null && orig == trans -> {
                    diff.add(DiffLine(DiffType.SAME, orig))
                }
                orig != null && trans != null -> {
                    diff.add(DiffLine(DiffType.DELETION, "- $orig"))
                    diff.add(DiffLine(DiffType.INSERTION, "+ $trans"))
                }
                orig != null -> {
                    diff.add(DiffLine(DiffType.DELETION, "- $orig"))
                }
                trans != null -> {
                    diff.add(DiffLine(DiffType.INSERTION, "+ $trans"))
                }
            }
        }
        return diff
    }

    fun generateRollbackScript(vendor: NetworkVendor): String {
        return when (vendor) {
            NetworkVendor.CISCO_IOS -> """
                ! Cisco IOS Timed Rollback Safety Net
                archive
                 path flash:archive-config
                ! Revert automatically if not confirmed within 10 minutes:
                reload in 10
            """.trimIndent()

            NetworkVendor.JUNIPER_JUNOS -> """
                # Juniper Junos Timed Rollback
                # Automatically rolls back in 5 minutes unless confirmed:
                commit confirmed 5
            """.trimIndent()

            NetworkVendor.FORTINET_FORTIOS -> """
                # Fortinet FortiOS Config Revert Guard
                config system console
                    set auto-logout-timer 5
                end
                execute rollback
            """.trimIndent()

            NetworkVendor.PALO_ALTO_PANOS -> """
                # Palo Alto PAN-OS Validate & Audit
                commit validate
                commit description "Automated Slinger Rollback Candidate"
            """.trimIndent()

            NetworkVendor.SOPHOS_SFOS -> """
                # Sophos SFOS Configuration Revert Guard
                system backup restore
            """.trimIndent()

            NetworkVendor.OPNSENSE_PFSENSE -> """
                # OPNsense / pfSense Timed Rollback
                /etc/rc.reload_interfaces
                pfSsh.php playback rollback
            """.trimIndent()

            NetworkVendor.MIKROTIK_ROUTEROS -> """
                # MikroTik RouterOS Safe Mode Armed
                # Reverts uncommitted changes if TCP/WinBox connection drops:
                /system safe-mode
            """.trimIndent()
        }
    }

    private fun netmaskToPrefix(netmask: String): Int {
        return when (netmask.trim()) {
            "255.255.255.255" -> 32
            "255.255.255.254" -> 31
            "255.255.255.252" -> 30
            "255.255.255.248" -> 29
            "255.255.255.240" -> 28
            "255.255.255.224" -> 27
            "255.255.255.192" -> 26
            "255.255.255.128" -> 25
            "255.255.255.0" -> 24
            "255.255.254.0" -> 23
            "255.255.252.0" -> 22
            "255.255.248.0" -> 21
            "255.255.240.0" -> 20
            "255.255.0.0" -> 16
            "255.0.0.0" -> 8
            "0.0.0.0" -> 0
            else -> 24
        }
    }

    private fun prefixToNetmask(prefix: Int): String {
        return when (prefix) {
            32 -> "255.255.255.255"
            30 -> "255.255.255.252"
            28 -> "255.255.255.240"
            24 -> "255.255.255.0"
            16 -> "255.255.0.0"
            8 -> "255.0.0.0"
            else -> "255.255.255.0"
        }
    }
}
