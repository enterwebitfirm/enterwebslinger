package `in`.enterweb.slinger.core.network.routing

import java.net.InetAddress

object ProxyBypassMatcher {

    val DEFAULT_BYPASS_LIST = listOf(
        "localhost",
        "127.0.0.1",
        "10.0.0.0/8",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "*.local",
        "*.lan"
    )

    fun isBypassed(host: String, bypassList: List<String>): Boolean {
        if (host.isBlank() || bypassList.isEmpty()) return false
        val cleanHost = host.trim().lowercase()

        for (pattern in bypassList) {
            val cleanPattern = pattern.trim().lowercase()
            if (cleanPattern.isEmpty()) continue

            // 1. Exact match
            if (cleanHost == cleanPattern) return true

            // 2. Wildcard domain match (*.local, *.corp.net)
            if (cleanPattern.startsWith("*.")) {
                val suffix = cleanPattern.removePrefix("*")
                if (cleanHost.endsWith(suffix) || cleanHost == cleanPattern.removePrefix("*.")) {
                    return true
                }
            }

            // 3. CIDR matching (e.g. 10.0.0.0/8, 192.168.1.0/24)
            if (cleanPattern.contains("/")) {
                if (matchesCidr(cleanHost, cleanPattern)) {
                    return true
                }
            }
        }

        return false
    }

    private fun matchesCidr(host: String, cidr: String): Boolean {
        return try {
            val parts = cidr.split("/")
            if (parts.size != 2) return false
            val prefix = parts[0]
            val prefixLen = parts[1].toIntOrNull() ?: return false

            val hostAddr = parseIpv4ToLong(host) ?: return false
            val prefixAddr = parseIpv4ToLong(prefix) ?: return false

            if (prefixLen <= 0) return true
            if (prefixLen > 32) return false

            val mask = (0xFFFFFFFFL shl (32 - prefixLen)) and 0xFFFFFFFFL
            (hostAddr and mask) == (prefixAddr and mask)
        } catch (_: Exception) {
            false
        }
    }

    private fun parseIpv4ToLong(ipStr: String): Long? {
        val octets = ipStr.split(".")
        if (octets.size != 4) return null
        var result = 0L
        for (octet in octets) {
            val value = octet.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            result = (result shl 8) or value.toLong()
        }
        return result
    }
}
