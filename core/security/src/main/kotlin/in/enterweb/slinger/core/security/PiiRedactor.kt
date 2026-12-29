package `in`.enterweb.slinger.core.security

/**
 * Centralized diagnostic log & crash-report sanitizer.
 *
 * Unlike [PiiRedactionProxy] (which additionally tokenizes IP addresses, MACs, and internal
 * hostnames before outbound Cloud AI transmission), [PiiRedactor] masks credentials, tokens,
 * pre-shared keys, private keys, SNMP communities, and sensitive user identifiers while
 * **preserving IP addresses, ports, CIDRs, error codes, and HTTP statuses** so local diagnostic
 * logs remain actionable for troubleshooting without ADB/Logcat.
 *
 * Note: Whenever redacted diagnostic logs are included in an outbound Cloud AI prompt,
 * they MUST still pass through [PiiRedactionProxy.redactOutbound].
 */
object PiiRedactor {

    private const val REDACTED_KEY = "[REDACTED_PRIVATE_KEY]"
    private const val REDACTED_SECRET = "[REDACTED_SECRET]"
    private const val REDACTED_TOKEN = "[REDACTED_TOKEN]"
    private const val REDACTED_PSK = "[REDACTED_PSK]"
    private const val REDACTED_COMMUNITY = "[REDACTED_SNMP_COMMUNITY]"
    private const val REDACTED_EMAIL = "[REDACTED_EMAIL]"
    private const val REDACTED_USER = "[REDACTED_USER]"
    private const val REDACTED_SSID = "[REDACTED_SSID]"

    // 1. Multi-line PEM / OpenSSH / PGP private key blocks
    private val privateKeyBlockRegex = Regex(
        """-----BEGIN\s+[A-Z0-9\s_-]*PRIVATE\s+KEY-----[\s\S]*?-----END\s+[A-Z0-9\s_-]*PRIVATE\s+KEY-----""",
        RegexOption.IGNORE_CASE
    )

    // 2. Standalone cloud/API keys (incl. Gemini AQ. auth keys & legacy AIza keys), GitHub/Slack tokens, and JWTs
    private val standaloneTokenRegex = Regex(
        """\b(?:AQ\.[A-Za-z0-9._\-]{19,}[A-Za-z0-9_\-]|AIza[0-9A-Za-z\-_]{35,}|sk-[A-Za-z0-9\-_]{20,}|AKIA[0-9A-Z]{16}|gh[pousr]_[A-Za-z0-9]{20,}|xox[baprs]-[A-Za-z0-9\-]{10,}|eyJ[A-Za-z0-9\-_]{8,}\.eyJ[A-Za-z0-9\-_]{8,}\.[A-Za-z0-9\-_]{8,})\b"""
    )

    // 3. Authorization headers / Bearer / Basic tokens
    private val authHeaderRegex = Regex(
        """(?i)\b(Bearer|Basic)\s+[A-Za-z0-9._~+/=-]{6,}"""
    )

    // 4. WireGuard & IPsec Pre-Shared Keys / PrivateKeys (INI or key=value form)
    private val pskRegex = Regex(
        """(?i)\b(preshared[_-]?key|psk|ipsec[_-]?secret|shared[_-]?secret)\s*[:=]\s*["']?([^\s"',;\r\n]+)["']?"""
    )

    private val privateKeyFieldRegex = Regex(
        """(?i)\b(private[_-]?key|priv[_-]?key|client[_-]?key|tls[_-]?auth)\s*[:=]\s*["']?([^\s"',;\r\n]+)["']?"""
    )

    // 5. SNMP community strings (Cisco CLI or key=value)
    private val snmpCommunityCliRegex = Regex(
        """(?i)(snmp(?:-server)?\s+community\s+)(\S+)"""
    )
    private val snmpCommunityKvRegex = Regex(
        """(?i)\b(snmp[_-]?community|community)\s*[:=]\s*["']?([^\s"',;\r\n]+)["']?"""
    )

    // 6. Generic secret/password/token/API-key fields & headers (case-insensitive, incl. quoted/whitespace variants)
    private val genericSecretKvRegex = Regex(
        """(?i)\b(password|passwd|pwd|passphrase|secret|access[_-]?token|refresh[_-]?token|session[_-]?token|id[_-]?token|auth[_-]?token|token|api[_-]?key|x-goog-api-key|x-pan-key|x-api-key|auth[_-]?pass|priv[_-]?pass|client[_-]?secret|bind[_-]?pw)["']?\s*[:=]\s*(?:"([^"\r\n]+)"|'([^'\r\n]+)'|([^\s"',;\r\n]+))"""
    )

    private val alreadyRedactedPlaceholderRegex = Regex("""^\[REDACTED_[A-Z_]+]$""")

    // 7. URL query parameters carrying secrets (e.g. ?key=..., &key=..., &access_token=..., &password=...)
    private val urlSecretParamRegex = Regex(
        """(?i)([?&](?:key|api[_-]?key|token|access[_-]?token|password|passwd|secret|auth)\s*=\s*)([^&#\s"')>]+)"""
    )

    // 8. URL userinfo credentials (https://user:password@host)
    private val urlUserInfoRegex = Regex(
        """([a-zA-Z][a-zA-Z0-9+.-]*://)([^:@/\s]+):([^@/\s]+)@"""
    )

    // 9. XML tags containing secrets (e.g. Sophos <Password>...</Password>, <Key>...</Key>)
    private val xmlSecretTagRegex = Regex(
        """(?i)(<(?:Password|Passphrase|Secret|ApiKey|Token|PresharedKey|PrivateKey|AuthKey)>)\s*([^<]+?)\s*(</(?:Password|Passphrase|Secret|ApiKey|Token|PresharedKey|PrivateKey|AuthKey)>)"""
    )

    // 10. Email addresses
    private val emailRegex = Regex(
        """\b[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}\b"""
    )

    // 11. Sensitive user identifiers in auth/log strings (preserves IP/host/error context)
    private val userIdentifierRegex = Regex(
        """(?i)\b(username|user[_-]?id|upn|account|login)\s*[:=]\s*["']?([^\s"',;\r\n|]+)["']?"""
    )

    // 12. Wi-Fi SSIDs
    private val ssidRegex = Regex(
        """(?i)\b(SSID)\s*[:=]\s*["']?([^"'\r\n,;|]+)["']?"""
    )

    /**
     * Redacts secrets, keys, tokens, PSKs, SNMP communities, emails, SSIDs, and user identifiers
     * while preserving IPv4/IPv6 addresses, ports, CIDRs, HTTP status codes, and error codes.
     */
    fun redact(input: String?): String {
        if (input.isNullOrEmpty()) return ""
        var out = input

        out = privateKeyBlockRegex.replace(out, REDACTED_KEY)
        out = xmlSecretTagRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED_SECRET${m.groupValues[3]}" }
        out = urlUserInfoRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED_USER:$REDACTED_SECRET@" }
        out = urlSecretParamRegex.replace(out) { m ->
            val value = m.groupValues[2]
            if (alreadyRedactedPlaceholderRegex.matches(value)) m.value else "${m.groupValues[1]}$REDACTED_TOKEN"
        }
        out = authHeaderRegex.replace(out) { m -> "${m.groupValues[1]} $REDACTED_TOKEN" }
        out = standaloneTokenRegex.replace(out, REDACTED_TOKEN)
        out = pskRegex.replace(out) { m -> "${m.groupValues[1]}=$REDACTED_PSK" }
        out = privateKeyFieldRegex.replace(out) { m -> "${m.groupValues[1]}=$REDACTED_KEY" }
        out = snmpCommunityCliRegex.replace(out) { m -> "${m.groupValues[1]}$REDACTED_COMMUNITY" }
        out = snmpCommunityKvRegex.replace(out) { m -> "${m.groupValues[1]}=$REDACTED_COMMUNITY" }
        out = genericSecretKvRegex.replace(out) { m ->
            val value = m.groupValues[2].ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }
            if (alreadyRedactedPlaceholderRegex.matches(value.trim())) m.value else "${m.groupValues[1]}=$REDACTED_SECRET"
        }
        out = emailRegex.replace(out, REDACTED_EMAIL)
        out = userIdentifierRegex.replace(out) { m -> "${m.groupValues[1]}=$REDACTED_USER" }
        out = ssidRegex.replace(out) { m -> "${m.groupValues[1]}=$REDACTED_SSID" }

        return out
    }
}
