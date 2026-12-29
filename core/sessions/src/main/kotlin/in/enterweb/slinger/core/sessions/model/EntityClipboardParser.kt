package `in`.enterweb.slinger.core.sessions.model

object EntityClipboardParser {

    private val cidrRegex = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\/(?:3[0-2]|[12]?[0-9])\b""")
    private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\.){3}(?:25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\b""")
    private val ipv6Regex = Regex("""(?i)\b(?:[0-9a-f]{1,4}:){7}[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){1,7}:|(?:[0-9a-f]{1,4}:){1,6}:[0-9a-f]{1,4}|::(?:ffff(?::0{1,4})?:)?(?:(?:25[0-5]|(?:2[0-4]|1?[0-9])?[0-9])\.){3}(?:25[0-5]|(?:2[0-4]|1?[0-9])?[0-9])\b""")
    private val macRegex = Regex("""\b(?:[0-9A-Fa-f]{2}[:-]){5}(?:[0-9A-Fa-f]{2})\b""")
    private val asnRegex = Regex("""(?i)\bAS\d{1,6}\b""")
    private val domainRegex = Regex("""\b(?=.{1,253}\b)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,63}\b""")

    fun parseText(input: String): List<NetworkEntity> {
        if (input.isBlank()) return emptyList()
        val result = mutableListOf<NetworkEntity>()

        cidrRegex.findAll(input).forEach {
            result.add(NetworkEntity.Cidr(it.value))
        }

        macRegex.findAll(input).forEach {
            result.add(NetworkEntity.MacAddress(it.value))
        }

        asnRegex.findAll(input).forEach {
            result.add(NetworkEntity.Asn(it.value.uppercase()))
        }

        ipv6Regex.findAll(input).forEach {
            result.add(NetworkEntity.Ipv6(it.value))
        }

        ipv4Regex.findAll(input).forEach { match ->
            if (result.none { it is NetworkEntity.Cidr && it.rawValue.startsWith(match.value) }) {
                result.add(NetworkEntity.Ipv4(match.value))
            }
        }

        domainRegex.findAll(input).forEach { match ->
            val value = match.value
            if (result.none { it.rawValue.equals(value, ignoreCase = true) } &&
                result.none { it is NetworkEntity.Ipv4 && it.rawValue == value }) {
                result.add(NetworkEntity.Domain(value.lowercase()))
            }
        }

        return result.distinctBy { it.rawValue }
    }
}
