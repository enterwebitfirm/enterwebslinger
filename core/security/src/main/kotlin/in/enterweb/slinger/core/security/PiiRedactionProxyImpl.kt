package `in`.enterweb.slinger.core.security

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PiiRedactionProxyImpl @Inject constructor() : PiiRedactionProxy {

    // Regex definitions
    private val sshPrivateKeyRegex = Regex("""-----BEGIN\s+[\w\s]+PRIVATE\s+KEY-----[\s\S]+?-----END\s+[\w\s]+PRIVATE\s+KEY-----""")
    private val macRegex = Regex("""\b(?:[0-9A-Fa-f]{2}[:-]){5}(?:[0-9A-Fa-f]{2})\b""")
    private val ciscoMacRegex = Regex("""\b[0-9A-Fa-f]{4}\.[0-9A-Fa-f]{4}\.[0-9A-Fa-f]{4}\b""")
    private val emailRegex = Regex("""\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b""")
    private val rfc1918Ipv4Regex = Regex("""\b(?:10\.\d{1,3}\.\d{1,3}\.\d{1,3}|172\.(?:1[6-9]|2\d|3[01])\.\d{1,3}\.\d{1,3}|192\.168\.\d{1,3}\.\d{1,3}|169\.254\.\d{1,3}\.\d{1,3})\b""")
    private val generalIpv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""")
    private val ulaIpv6Regex = Regex("""(?i)\b(?:f[cd][0-9a-f]{2}|fe80):[0-9a-f:]*[0-9a-f:]\b""")
    // Matches full and compressed IPv6 including middle-compressed forms like 2001:db8::1
    private val generalIpv6Regex = Regex(
        """(?i)(?<![0-9a-f:])(?:(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){1,7}:|(?:[0-9a-f]{1,4}:){1,6}:[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){1,5}(?::[0-9a-f]{1,4}){1,2}|(?:[0-9a-f]{1,4}:){1,4}(?::[0-9a-f]{1,4}){1,3}|(?:[0-9a-f]{1,4}:){1,3}(?::[0-9a-f]{1,4}){1,4}|(?:[0-9a-f]{1,4}:){1,2}(?::[0-9a-f]{1,4}){1,5}|[0-9a-f]{1,4}:(?::[0-9a-f]{1,4}){1,6}|:(?::[0-9a-f]{1,4}){1,7})(?![0-9a-f:])"""
    )
    private val internalDomainRegex = Regex("""(?i)\b[a-zA-Z0-9_\-.]+\.(?:local|lan|internal|corp|home|intranet)\b""")
    private val snmpCommunityRegex = Regex("""(?i)(?:snmp(?:-server)?\s+community\s+)(\S+)|(?:\bcommunity\s*[:=]\s*)(\S+)""")
    private val ssidRegex = Regex("""(?i)\bSSID\s*[:=]\s*["']?([^"'\r\n,;]+)["']?""")
    private val standaloneApiKeyRegex = Regex(
        """\b(?:AQ\.[A-Za-z0-9._\-]{19,}[A-Za-z0-9_\-]|AIza[0-9A-Za-z\-_]{35,}|sk-[A-Za-z0-9\-_]{20,}|AKIA[0-9A-Z]{16}|eyJ[A-Za-z0-9\-_]{10,}\.eyJ[A-Za-z0-9\-_]{10,}\.[A-Za-z0-9\-_]{10,})\b"""
    )
    private val urlSecretParamRegex = Regex(
        """(?i)[?&](?:key|api[_-]?key|token|access[_-]?token|password|passwd|secret|auth)\s*=\s*([^&#\s"')>]+)"""
    )
    private val secretKeyRegex = Regex(
        """(?i)\b(?:Bearer|Basic)\s+[a-zA-Z0-9._~+/-]+=*|\b(?:password|passwd|pwd|secret|token|auth|api[_-]?key|x-goog-api-key|x-api-key|x-pan-key)["']?\s*[:=]\s*(?:"([^"\r\n]+)"|'([^'\r\n]+)'|([^\s"',;\r\n]+))"""
    )
    private val alreadyRedactedPlaceholderRegex = Regex("""^\[REDACTED_[A-Z_]+]$""")

    override fun redactPii(rawPrompt: String, existingMap: Map<String, String>?): RedactionResult {
        val map = ConcurrentHashMap<String, String>()
        existingMap?.let { map.putAll(it) }

        val lanIpCounter = AtomicInteger(nextIndexForPrefix(map, "[LAN_IP_"))
        val wanIpCounter = AtomicInteger(nextIndexForPrefix(map, "[IP_"))
        val macCounter = AtomicInteger(nextIndexForPrefix(map, "[MAC_"))
        val ulaCounter = AtomicInteger(nextIndexForPrefix(map, "[ULA_IP_"))
        val ipv6Counter = AtomicInteger(nextIndexForPrefix(map, "[IPV6_"))
        val hostCounter = AtomicInteger(nextIndexForPrefix(map, "[INTERNAL_HOST_"))
        val emailCounter = AtomicInteger(nextIndexForPrefix(map, "[EMAIL_"))
        val ssidCounter = AtomicInteger(nextIndexForPrefix(map, "[SSID_"))
        val snmpCounter = AtomicInteger(nextIndexForPrefix(map, "[SNMP_COMMUNITY_"))
        val sshKeyCounter = AtomicInteger(nextIndexForPrefix(map, "[SSH_PRIVATE_KEY_"))
        val secretCounter = AtomicInteger(nextIndexForPrefix(map, "[SECRET_"))

        var redacted = rawPrompt

        // 1. Redact SSH Private Keys first (multi-line)
        redacted = sshPrivateKeyRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[SSH_PRIVATE_KEY_${sshKeyCounter.getAndIncrement()}]" }
        }

        // 2. Redact URL query parameters carrying secrets (?key=..., &key=..., etc.) before standalone tokens
        redacted = urlSecretParamRegex.replace(redacted) { match ->
            replaceGroup(match, 1, map) { "[SECRET_${secretCounter.getAndIncrement()}]" }
        }

        // 3. Redact Passwords, Bearer/Basic tokens, x-goog-api-key headers, and secrets (incl. quoted/whitespace variants)
        redacted = secretKeyRegex.replace(redacted) { match ->
            val groupIdx = (2..3).firstOrNull { match.groups[it] != null }
                ?: if (match.groups[1] != null) 1 else null
            if (groupIdx != null) {
                replaceGroup(match, groupIdx, map) { "[SECRET_${secretCounter.getAndIncrement()}]" }
            } else {
                getOrCreateToken(match.value, map) { "[SECRET_${secretCounter.getAndIncrement()}]" }
            }
        }

        // 4. Redact standalone API keys (incl. AQ. auth keys & legacy AIza keys), AWS keys, and JWTs
        redacted = standaloneApiKeyRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[SECRET_${secretCounter.getAndIncrement()}]" }
        }

        // 5. Redact MAC addresses (colon/dash & Cisco dot notation) before IPv6
        redacted = macRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[MAC_${macCounter.getAndIncrement()}]" }
        }
        redacted = ciscoMacRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[MAC_${macCounter.getAndIncrement()}]" }
        }

        // 6. Redact email addresses
        redacted = emailRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[EMAIL_${emailCounter.getAndIncrement()}]" }
        }

        // 7. Redact RFC1918 Private IPv4
        redacted = rfc1918Ipv4Regex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[LAN_IP_${lanIpCounter.getAndIncrement()}]" }
        }

        // 8. Redact remaining general IPv4 (public / WAN)
        redacted = generalIpv4Regex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[IP_${wanIpCounter.getAndIncrement()}]" }
        }

        // 9. Redact ULA / Link-Local IPv6
        redacted = ulaIpv6Regex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[ULA_IP_${ulaCounter.getAndIncrement()}]" }
        }

        // 10. Redact general IPv6 (including middle-compressed forms like 2001:db8::1)
        redacted = generalIpv6Regex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[IPV6_${ipv6Counter.getAndIncrement()}]" }
        }

        // 11. Redact Internal Hostnames / Domains (*.local, *.lan, *.internal, etc.)
        redacted = internalDomainRegex.replace(redacted) { match ->
            getOrCreateToken(match.value, map) { "[INTERNAL_HOST_${hostCounter.getAndIncrement()}]" }
        }

        // 12. Redact Wi-Fi SSIDs using exact capture group range
        redacted = ssidRegex.replace(redacted) { match ->
            replaceGroup(match, 1, map) { "[SSID_${ssidCounter.getAndIncrement()}]" }
        }

        // 13. Redact SNMP Community Strings using exact capture group range
        redacted = snmpCommunityRegex.replace(redacted) { match ->
            val groupIdx = if (match.groups[1] != null) 1 else 2
            replaceGroup(match, groupIdx, map) { "[SNMP_COMMUNITY_${snmpCounter.getAndIncrement()}]" }
        }

        return RedactionResult(
            redactedPrompt = redacted,
            replacementsMap = map
        )
    }

    private fun replaceGroup(
        match: MatchResult,
        groupIndex: Int,
        map: ConcurrentHashMap<String, String>,
        tokenFactory: () -> String,
    ): String {
        val group = match.groups[groupIndex] ?: return match.value
        val secret = group.value
        if (secret.isBlank() || map.containsKey(secret) || alreadyRedactedPlaceholderRegex.matches(secret)) {
            return match.value
        }
        val token = getOrCreateToken(secret, map, tokenFactory)
        val relStart = group.range.first - match.range.first
        val relEnd = group.range.last - match.range.first + 1
        return match.value.substring(0, relStart) + token + match.value.substring(relEnd)
    }

    override fun redactOutbound(
        prompt: String,
        ragContext: String?,
        existingMap: Map<String, String>?
    ): OutboundRedactedPayload {
        val promptResult = redactPii(prompt, existingMap)
        val ragResult = ragContext?.let { redactPii(it, promptResult.replacementsMap) }

        return OutboundRedactedPayload(
            redactedPrompt = promptResult.redactedPrompt,
            redactedRagContext = ragResult?.redactedPrompt,
            combinedReplacementsMap = ragResult?.replacementsMap ?: promptResult.replacementsMap
        )
    }

    override fun restorePii(redactedText: String, replacementsMap: Map<String, String>): String {
        var restored = redactedText
        val sortedReplacements = replacementsMap.entries.sortedByDescending { it.key.length }
        for ((token, originalValue) in sortedReplacements) {
            restored = restored.replace(token, originalValue)
        }
        return restored
    }

    override fun createStreamingDetokenizer(replacementsMap: Map<String, String>): StreamingPiiDetokenizer {
        return StreamingPiiDetokenizer(replacementsMap)
    }

    private fun getOrCreateToken(value: String, map: ConcurrentHashMap<String, String>, tokenFactory: () -> String): String {
        return map.entries.firstOrNull { it.value == value }?.key ?: run {
            val token = tokenFactory()
            map[token] = value
            token
        }
    }

    private fun nextIndexForPrefix(map: Map<String, String>, prefix: String): Int {
        val maxIndex = map.keys
            .filter { it.startsWith(prefix) }
            .mapNotNull { key ->
                val numPart = key.removePrefix(prefix).removeSuffix("]")
                numPart.toIntOrNull()
            }
            .maxOrNull() ?: 0
        return maxIndex + 1
    }
}
