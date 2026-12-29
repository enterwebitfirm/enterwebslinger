package `in`.enterweb.slinger.feature.pulse.engine

data class ParsedSyslogMessage(
    val timestamp: String,
    val facility: String,
    val severity: String,
    val severityCode: Int,
    val hostname: String,
    val tag: String,
    val message: String,
    val rawText: String
)

data class ParsedSnmpTrap(
    val timestamp: String,
    val sourceAddress: String,
    val trapType: String,
    val enterpriseOid: String,
    val variableBindings: List<Pair<String, String>>
)

data class ParsedFlowRecord(
    val timestamp: String,
    val sourceIp: String,
    val destIp: String,
    val sourcePort: Int,
    val destPort: Int,
    val protocol: String,
    val bytes: Long,
    val packets: Long
)
