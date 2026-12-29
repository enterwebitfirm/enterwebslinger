package `in`.enterweb.slinger.feature.aiops.engine

import java.util.regex.Pattern
import javax.inject.Inject
import javax.inject.Singleton

data class DecodedSyslog(
    val raw: String,
    val facility: String,
    val severity: String,
    val severityLevel: Int, // 0 = Emergency, 7 = Debug
    val hostname: String,
    val appName: String,
    val message: String,
    val identifiedRootCause: String,
    val suggestedRemediation: String
)

@Singleton
class SyslogDecoder @Inject constructor() {

    private val facilities = arrayOf(
        "kernel", "user", "mail", "daemon", "auth", "syslog", "lpr", "news",
        "uucp", "cron", "authpriv", "ftp", "ntp", "security", "console", "solaris-cron",
        "local0", "local1", "local2", "local3", "local4", "local5", "local6", "local7"
    )

    private val severities = arrayOf(
        "Emergency", "Alert", "Critical", "Error", "Warning", "Notice", "Informational", "Debug"
    )

    // RFC 5424 pattern: <PRI>VERSION TIMESTAMP HOSTNAME APP-NAME PROCID MSGID STRUCTURED-DATA MSG
    private val rfc5424Pattern = Pattern.compile("""^<(\d{1,3})>(?:1\s+)?(\S+)\s+(\S+)\s+(\S+)\s+(\S+)\s+(\S+)\s*(.*)$""")

    // RFC 3164 pattern: <PRI>TIMESTAMP HOSTNAME TAG: MSG
    private val rfc3164Pattern = Pattern.compile("""^<(\d{1,3})>([A-Za-z]{3}\s+\d+\s+\d+:\d+:\d+)\s+(\S+)\s+([^:]+):\s*(.*)$""")

    fun decode(rawLog: String): DecodedSyslog {
        val trimmed = rawLog.trim()

        var priority = 134 // default local0.info
        var host = "unknown-host"
        var app = "system"
        var msg = trimmed

        val m5424 = rfc5424Pattern.matcher(trimmed)
        if (m5424.matches()) {
            priority = m5424.group(1)?.toIntOrNull() ?: priority
            host = m5424.group(3) ?: host
            app = m5424.group(4) ?: app
            msg = m5424.group(7) ?: msg
        } else {
            val m3164 = rfc3164Pattern.matcher(trimmed)
            if (m3164.matches()) {
                priority = m3164.group(1)?.toIntOrNull() ?: priority
                host = m3164.group(3) ?: host
                app = m3164.group(4) ?: app
                msg = m3164.group(5) ?: msg
            }
        }

        val facilityIndex = (priority / 8).coerceIn(0, facilities.size - 1)
        val severityIndex = (priority % 8).coerceIn(0, severities.size - 1)

        val facilityName = facilities[facilityIndex]
        val severityName = severities[severityIndex]

        val (rootCause, remediation) = analyzeLogMessage(msg)

        return DecodedSyslog(
            raw = trimmed,
            facility = facilityName,
            severity = severityName,
            severityLevel = severityIndex,
            hostname = host,
            appName = app,
            message = msg,
            identifiedRootCause = rootCause,
            suggestedRemediation = remediation
        )
    }

    private fun analyzeLogMessage(message: String): Pair<String, String> {
        val lower = message.lowercase()
        return when {
            lower.contains("link-3-updown") || lower.contains("interface down") ->
                "Physical Layer 1 / Layer 2 fault on switch port or disconnected transceiving cable." to
                        "Inspect physical patch cable, check SFP optical levels, or run 'show interface <id>' to verify duplex/speed."

            lower.contains("ospf-5-adjchange") || lower.contains("neighbor down") ->
                "OSPF Adjacency collapse due to Hello dead-interval timeout or MTU mismatch." to
                        "Verify IP MTU parity on both ends ('ip ospf mtu-ignore' or adjust interface MTU), check hello timer."

            lower.contains("bgp-5-adjchange") || lower.contains("bgp notification") ->
                "BGP Peering session reset by peer or TCP port 179 reset." to
                        "Check ASN configuration, verify ACL permit tcp any any eq bgp, and check eBGP multihop."

            lower.contains("out of memory") || lower.contains("oom-killer") ->
                "Linux Kernel OOM killer invoked due to exhausted physical RAM and swap." to
                        "Identify top memory consuming PID ('ps aux --sort=-%mem'), consider increasing swap or upgrading server memory."

            lower.contains("segfault at") ->
                "Application crash caused by memory access violation (invalid pointer / null dereference)." to
                        "Inspect core dump with GDB, verify library dependencies and shared object ABI compatibility."

            lower.contains("duplicate ip") || lower.contains("ip conflict") ->
                "IP Address Conflict detected on the local broadcast domain." to
                        "Locate conflicting MAC address via ARP table ('arp -a'), verify DHCP exclusion pool range."

            lower.contains("spanning-tree") || lower.contains("topology change") ->
                "Spanning Tree Protocol (STP) topology change detected, causing port state transitions." to
                        "Enable BPDU Guard and PortFast on edge ports ('spanning-tree portfast edge bpduguard default')."

            else ->
                "Generic system telemetry event logged with severity notice/info." to
                        "Review chronological event logs around this timestamp in SIEM/syslog collector."
        }
    }
}
