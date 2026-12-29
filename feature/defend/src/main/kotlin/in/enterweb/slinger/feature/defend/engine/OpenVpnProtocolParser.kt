package `in`.enterweb.slinger.feature.defend.engine

import javax.inject.Inject
import javax.inject.Singleton

data class OpenVpnProfile(
    val remoteHost: String = "127.0.0.1",
    val remotePort: Int = 1194,
    val protocol: String = "udp", // udp or tcp
    val dev: String = "tun",
    val cipher: String = "AES-256-GCM",
    val auth: String = "SHA256",
    val authUserPass: Boolean = false,
    val authMode: String = "USER_PASS", // USER_PASS, CERT, BOTH
    val keyDirection: String? = null,
    val caCert: String? = null,
    val clientCert: String? = null,
    val clientKey: String? = null,
    val tlsAuthKey: String? = null,
    val tlsCryptKey: String? = null,
    val pkcs12Path: String? = null,
    val tlsVerify: Boolean = true,
    val compressionOff: Boolean = true
)

@Singleton
class OpenVpnProtocolParser @Inject constructor() {

    fun parseOvpnConfig(ovpnContent: String): OpenVpnProfile {
        var host = "127.0.0.1"
        var port = 1194
        var proto = "udp"
        var dev = "tun"
        var cipher = "AES-256-GCM"
        var auth = "SHA256"
        var authUserPass = false
        var keyDirection: String? = null
        var pkcs12Path: String? = null
        var tlsVerify = true
        var compressionOff = true

        val caBuilder = StringBuilder()
        val certBuilder = StringBuilder()
        val keyBuilder = StringBuilder()
        val tlsAuthBuilder = StringBuilder()
        val tlsCryptBuilder = StringBuilder()

        var currentBlock: String? = null

        ovpnContent.lines().forEach { rawLine ->
            val line = rawLine.trim()

            if (currentBlock != null) {
                val tagEnd = "</$currentBlock>"
                if (line.equals(tagEnd, ignoreCase = true)) {
                    currentBlock = null
                } else {
                    when (currentBlock) {
                        "ca" -> caBuilder.appendLine(rawLine)
                        "cert" -> certBuilder.appendLine(rawLine)
                        "key" -> keyBuilder.appendLine(rawLine)
                        "tls-auth" -> tlsAuthBuilder.appendLine(rawLine)
                        "tls-crypt" -> tlsCryptBuilder.appendLine(rawLine)
                    }
                }
                return@forEach
            }

            if (line.startsWith("#") || line.startsWith(";") || line.isEmpty()) return@forEach

            if (line.startsWith("<") && line.endsWith(">") && !line.startsWith("</")) {
                currentBlock = line.substring(1, line.length - 1).lowercase()
                return@forEach
            }

            val tokens = line.split(Regex("\\s+"))
            when (tokens[0].lowercase()) {
                "remote" -> {
                    if (tokens.size >= 2) host = tokens[1]
                    if (tokens.size >= 3) port = tokens[2].toIntOrNull() ?: 1194
                    if (tokens.size >= 4) proto = tokens[3].lowercase()
                }
                "proto" -> if (tokens.size >= 2) proto = tokens[1].lowercase()
                "port" -> if (tokens.size >= 2) port = tokens[1].toIntOrNull() ?: 1194
                "dev" -> if (tokens.size >= 2) dev = tokens[1].lowercase()
                "cipher" -> if (tokens.size >= 2) cipher = tokens[1]
                "auth" -> if (tokens.size >= 2) auth = tokens[1]
                "auth-user-pass" -> authUserPass = true
                "key-direction" -> if (tokens.size >= 2) keyDirection = tokens[1]
                "pkcs12" -> if (tokens.size >= 2) pkcs12Path = tokens[1]
                "comp-lzo" -> compressionOff = tokens.size >= 2 && tokens[1] == "no"
                "compress" -> compressionOff = tokens.size >= 2 && tokens[1] == "off"
            }
        }

        val hasCert = certBuilder.isNotBlank() || !pkcs12Path.isNullOrBlank()
        val calculatedAuthMode = when {
            authUserPass && hasCert -> "BOTH"
            hasCert -> "CERT"
            else -> "USER_PASS"
        }

        return OpenVpnProfile(
            remoteHost = host,
            remotePort = port,
            protocol = if (proto.contains("tcp")) "tcp" else "udp",
            dev = dev,
            cipher = cipher,
            auth = auth,
            authUserPass = authUserPass,
            authMode = calculatedAuthMode,
            keyDirection = keyDirection,
            caCert = caBuilder.toString().trim().ifEmpty { null },
            clientCert = certBuilder.toString().trim().ifEmpty { null },
            clientKey = keyBuilder.toString().trim().ifEmpty { null },
            tlsAuthKey = tlsAuthBuilder.toString().trim().ifEmpty { null },
            tlsCryptKey = tlsCryptBuilder.toString().trim().ifEmpty { null },
            pkcs12Path = pkcs12Path,
            tlsVerify = tlsVerify,
            compressionOff = compressionOff
        )
    }
}
