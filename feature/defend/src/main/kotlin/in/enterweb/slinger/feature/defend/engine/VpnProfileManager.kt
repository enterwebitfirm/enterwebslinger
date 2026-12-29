package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.data.local.VpnProfileDao
import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class VpnProtocolType {
    WIREGUARD,
    OPENVPN,
    SSL_VPN,
    IKEV2,
    L2TP_IPSEC,
    PPTP
}

data class UnifiedVpnProfile(
    val id: String = "vpn_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val workspaceId: String = "default_workspace",
    val profileName: String,
    val protocol: VpnProtocolType,
    val remoteHost: String,
    val remotePort: Int,
    val configJson: String = "{}",
    val secretVaultAlias: String? = null,
    val secretPayload: String? = null,
    val splitTunnelMode: String = "ALL_APPS", // ALL_APPS, BYPASS_SELECTED, ONLY_SELECTED
    val splitTunnelPackages: List<String> = emptyList(),
    val customDns: String = "1.1.1.1, 8.8.8.8",
    val customMtu: Int = 1420,
    val lanBypass: Boolean = true,
    val autoReconnect: Boolean = true,
    val notes: String = "",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val lastUsedEpochMs: Long? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class VpnProfileManager @Inject constructor(
    private val vpnProfileDao: VpnProfileDao,
    private val workspaceManager: WorkspaceManager,
    private val credentialVault: CredentialVault,
    private val openVpnParser: OpenVpnProtocolParser,
    private val vpnWorkbenchEngine: VpnWorkbenchEngine
) {

    private val jsonHelper = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = true }

    val activeWorkspaceProfiles: Flow<List<VpnProfileEntity>> = workspaceManager.activeWorkspaceId.flatMapLatest { wsId ->
        vpnProfileDao.getProfilesForWorkspace(wsId)
    }

    suspend fun saveProfile(profile: UnifiedVpnProfile): String {
        val currentWs = workspaceManager.activeWorkspaceId.value
        var vaultAlias = profile.secretVaultAlias

        if (!profile.secretPayload.isNullOrBlank()) {
            vaultAlias = "vpn_secret_${profile.id}"
            credentialVault.saveCredential(
                credential = VaultCredential(
                    id = vaultAlias,
                    type = CredentialType.PASSWORD,
                    title = "VPN Secret for ${profile.profileName}",
                    targetHost = profile.remoteHost,
                    workspaceId = currentWs
                ),
                secretPayload = profile.secretPayload.toByteArray(Charsets.UTF_8)
            )
        }

        val pkgArrayString = buildJsonArray {
            profile.splitTunnelPackages.forEach { add(JsonPrimitive(it)) }
        }.toString()

        // Merge notes into configJson if present
        val configJsonString = try {
            val map = if (profile.configJson.isNotBlank()) {
                try {
                    jsonHelper.parseToJsonElement(profile.configJson).jsonObject.toMutableMap()
                } catch (_: Exception) {
                    mutableMapOf()
                }
            } else {
                mutableMapOf()
            }
            if (profile.notes.isNotBlank()) {
                map["notes"] = JsonPrimitive(profile.notes)
            }
            JsonObject(map).toString()
        } catch (_: Exception) {
            "{}"
        }

        val entity = VpnProfileEntity(
            id = profile.id,
            workspaceId = currentWs,
            profileName = profile.profileName.ifBlank { "VPN Tunnel ${profile.protocol.name}" },
            protocol = profile.protocol.name,
            remoteHost = profile.remoteHost,
            remotePort = profile.remotePort,
            configJson = configJsonString,
            secretVaultAlias = vaultAlias,
            splitTunnelMode = profile.splitTunnelMode,
            splitTunnelPackagesJson = pkgArrayString,
            customDns = profile.customDns,
            customMtu = profile.customMtu,
            lanBypass = profile.lanBypass,
            autoReconnect = profile.autoReconnect,
            createdAtEpochMs = profile.createdAtEpochMs,
            lastUsedEpochMs = profile.lastUsedEpochMs
        )

        vpnProfileDao.insertOrUpdate(entity)
        return profile.id
    }

    suspend fun getProfileSecret(secretVaultAlias: String?): String? {
        if (secretVaultAlias.isNullOrBlank()) return null
        return try {
            val bytes = credentialVault.getCredentialPayload(secretVaultAlias)
            bytes?.let { String(it, Charsets.UTF_8) }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun duplicateProfile(profileId: String): String? {
        val original = vpnProfileDao.getProfileById(profileId) ?: return null
        val secret = getProfileSecret(original.secretVaultAlias)

        val protocol = try {
            VpnProtocolType.valueOf(original.protocol)
        } catch (_: Exception) {
            VpnProtocolType.WIREGUARD
        }

        val packages = try {
            jsonHelper.parseToJsonElement(original.splitTunnelPackagesJson).jsonArray.mapNotNull { it.jsonPrimitive.content }
        } catch (_: Exception) {
            emptyList()
        }

        val notes = try {
            jsonHelper.parseToJsonElement(original.configJson).jsonObject["notes"]?.jsonPrimitive?.content.orEmpty()
        } catch (_: Exception) {
            ""
        }

        val clone = UnifiedVpnProfile(
            id = "vpn_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            workspaceId = original.workspaceId,
            profileName = "${original.profileName} (Copy)",
            protocol = protocol,
            remoteHost = original.remoteHost,
            remotePort = original.remotePort,
            configJson = original.configJson,
            secretPayload = secret,
            splitTunnelMode = original.splitTunnelMode,
            splitTunnelPackages = packages,
            customDns = original.customDns,
            customMtu = original.customMtu,
            lanBypass = original.lanBypass,
            autoReconnect = original.autoReconnect,
            notes = notes,
            createdAtEpochMs = System.currentTimeMillis()
        )

        return saveProfile(clone)
    }

    suspend fun deleteProfile(profileId: String) {
        val entity = vpnProfileDao.getProfileById(profileId)
        val alias = entity?.secretVaultAlias
        if (alias != null) {
            try {
                credentialVault.deleteCredential(alias)
            } catch (_: Exception) {
            }
        }
        vpnProfileDao.deleteById(profileId)
    }

    suspend fun exportConfig(profile: VpnProfileEntity): String {
        val secret = getProfileSecret(profile.secretVaultAlias).orEmpty()
        val configObj = try {
            jsonHelper.parseToJsonElement(profile.configJson).jsonObject
        } catch (_: Exception) {
            JsonObject(emptyMap())
        }

        return when (profile.protocol.uppercase()) {
            "WIREGUARD" -> {
                val addr = configObj["interfaceAddress"]?.jsonPrimitive?.content ?: "10.66.0.2/32"
                val pubKey = configObj["peerPublicKey"]?.jsonPrimitive?.content ?: ""
                val allowedIps = configObj["allowedIps"]?.jsonPrimitive?.content ?: "0.0.0.0/0, ::/0"
                val keepalive = configObj["persistentKeepalive"]?.jsonPrimitive?.intOrNull ?: 25

                buildString {
                    appendLine("# Enterweb Slinger WireGuard Profile: ${profile.profileName}")
                    appendLine("[Interface]")
                    appendLine("PrivateKey = $secret")
                    appendLine("Address = $addr")
                    if (profile.customDns.isNotBlank()) {
                        appendLine("DNS = ${profile.customDns}")
                    }
                    if (profile.customMtu > 0) {
                        appendLine("MTU = ${profile.customMtu}")
                    }
                    appendLine()
                    appendLine("[Peer]")
                    appendLine("PublicKey = $pubKey")
                    appendLine("Endpoint = ${profile.remoteHost}:${profile.remotePort}")
                    appendLine("AllowedIPs = $allowedIps")
                    if (keepalive > 0) {
                        appendLine("PersistentKeepalive = $keepalive")
                    }
                }
            }
            "OPENVPN" -> {
                val dev = configObj["dev"]?.jsonPrimitive?.content ?: "tun"
                val cipher = configObj["cipher"]?.jsonPrimitive?.content ?: "AES-256-GCM"
                val auth = configObj["auth"]?.jsonPrimitive?.content ?: "SHA256"
                val caCert = configObj["caCert"]?.jsonPrimitive?.content ?: ""
                val clientCert = configObj["clientCert"]?.jsonPrimitive?.content ?: ""
                val tlsAuth = configObj["tlsAuthKey"]?.jsonPrimitive?.content ?: ""
                val tlsCrypt = configObj["tlsCryptKey"]?.jsonPrimitive?.content ?: ""
                val proto = configObj["transport"]?.jsonPrimitive?.content ?: "udp"
                val keyDir = configObj["keyDirection"]?.jsonPrimitive?.content ?: ""

                buildString {
                    appendLine("# Enterweb Slinger OpenVPN Profile: ${profile.profileName}")
                    appendLine("client")
                    appendLine("dev $dev")
                    appendLine("proto ${proto.lowercase()}")
                    appendLine("remote ${profile.remoteHost} ${profile.remotePort}")
                    appendLine("cipher $cipher")
                    appendLine("auth $auth")
                    appendLine("resolv-retry infinite")
                    appendLine("nobind")
                    appendLine("persist-key")
                    appendLine("persist-tun")
                    if (keyDir.isNotBlank()) {
                        appendLine("key-direction $keyDir")
                    }
                    if (caCert.isNotBlank()) {
                        appendLine("<ca>\n$caCert\n</ca>")
                    }
                    if (clientCert.isNotBlank()) {
                        appendLine("<cert>\n$clientCert\n</cert>")
                    }
                    if (secret.isNotBlank()) {
                        appendLine("<key>\n$secret\n</key>")
                    }
                    if (tlsAuth.isNotBlank()) {
                        appendLine("<tls-auth>\n$tlsAuth\n</tls-auth>")
                    }
                    if (tlsCrypt.isNotBlank()) {
                        appendLine("<tls-crypt>\n$tlsCrypt\n</tls-crypt>")
                    }
                }
            }
            else -> {
                buildString {
                    appendLine("# Enterweb Slinger VPN Profile: ${profile.profileName}")
                    appendLine("Protocol: ${profile.protocol}")
                    appendLine("Server: ${profile.remoteHost}:${profile.remotePort}")
                    appendLine("DNS: ${profile.customDns}")
                    appendLine("MTU: ${profile.customMtu}")
                    appendLine("LAN Bypass: ${profile.lanBypass}")
                    appendLine("Split Tunnel Mode: ${profile.splitTunnelMode}")
                    if (configObj.isNotEmpty()) {
                        appendLine("Config Parameters:\n${jsonHelper.encodeToString(JsonObject.serializer(), configObj)}")
                    }
                }
            }
        }
    }

    fun parseWireGuardConfText(confText: String, profileName: String = "Imported WireGuard"): UnifiedVpnProfile {
        val wgConfig = vpnWorkbenchEngine.parseWireGuardConfig(confText)
        val hostPort = wgConfig.peerEndpoint.split(":")
        val host = hostPort.firstOrNull() ?: "127.0.0.1"
        val port = hostPort.getOrNull(1)?.toIntOrNull() ?: 51820

        val configJson = buildJsonObject {
            put("interfaceAddress", wgConfig.interfaceAddress)
            put("dnsServers", wgConfig.dnsServers.joinToString(", "))
            put("peerPublicKey", wgConfig.peerPublicKey)
            put("allowedIps", wgConfig.allowedIps.joinToString(", "))
            put("persistentKeepalive", wgConfig.persistentKeepalive)
        }.toString()

        return UnifiedVpnProfile(
            profileName = profileName,
            protocol = VpnProtocolType.WIREGUARD,
            remoteHost = host,
            remotePort = port,
            configJson = configJson,
            secretPayload = wgConfig.privateKey,
            customDns = if (wgConfig.dnsServers.isNotEmpty()) wgConfig.dnsServers.joinToString(", ") else "1.1.1.1, 8.8.8.8"
        )
    }

    fun parseOpenVpnText(ovpnText: String, profileName: String = "Imported OpenVPN"): UnifiedVpnProfile {
        val parsed = openVpnParser.parseOvpnConfig(ovpnText)
        val configJson = buildJsonObject {
            put("dev", parsed.dev)
            put("transport", parsed.protocol.uppercase())
            put("cipher", parsed.cipher)
            put("auth", parsed.auth)
            put("authMode", parsed.authMode)
            put("authUserPass", parsed.authUserPass)
            put("keyDirection", parsed.keyDirection ?: "")
            put("caCert", parsed.caCert ?: "")
            put("clientCert", parsed.clientCert ?: "")
            put("clientKey", parsed.clientKey ?: "")
            put("tlsAuthKey", parsed.tlsAuthKey ?: "")
            put("tlsCryptKey", parsed.tlsCryptKey ?: "")
            put("pkcs12Path", parsed.pkcs12Path ?: "")
        }.toString()

        return UnifiedVpnProfile(
            profileName = profileName,
            protocol = VpnProtocolType.OPENVPN,
            remoteHost = parsed.remoteHost,
            remotePort = parsed.remotePort,
            configJson = configJson,
            secretPayload = parsed.clientKey
        )
    }

    fun parsePcfOrXmlText(text: String, profileName: String = "Imported SSL VPN"): UnifiedVpnProfile {
        var host = "vpn.example.com"
        val port = 443
        var group = ""
        var name = profileName

        if (text.contains("<AnyConnectProfile>", ignoreCase = true) || text.contains("<HostEntry>", ignoreCase = true)) {
            val hostAddrRegex = Regex("<HostAddress>(.*?)</HostAddress>", RegexOption.IGNORE_CASE)
            val hostNameRegex = Regex("<HostName>(.*?)</HostName>", RegexOption.IGNORE_CASE)
            val userGroupRegex = Regex("<UserGroup>(.*?)</UserGroup>", RegexOption.IGNORE_CASE)

            hostAddrRegex.find(text)?.groupValues?.get(1)?.trim()?.let { host = it }
            hostNameRegex.find(text)?.groupValues?.get(1)?.trim()?.let { name = it }
            userGroupRegex.find(text)?.groupValues?.get(1)?.trim()?.let { group = it }
        } else if (text.contains("[main]", ignoreCase = true) || text.contains("Host=", ignoreCase = true)) {
            text.lines().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.startsWith("Host=", ignoreCase = true)) {
                    host = trimmed.substringAfter("=").trim()
                } else if (trimmed.startsWith("GroupName=", ignoreCase = true)) {
                    group = trimmed.substringAfter("=").trim()
                } else if (trimmed.startsWith("Description=", ignoreCase = true)) {
                    val desc = trimmed.substringAfter("=").trim()
                    if (desc.isNotBlank()) name = desc
                }
            }
        }

        val configJson = buildJsonObject {
            put("portalUrl", "https://$host:$port")
            put("vendorDialect", "ANYCONNECT")
            put("groupRealm", group)
        }.toString()

        return UnifiedVpnProfile(
            profileName = name,
            protocol = VpnProtocolType.SSL_VPN,
            remoteHost = host,
            remotePort = port,
            configJson = configJson
        )
    }

    fun autoDetectAndParse(content: String, fallbackName: String = "Imported Profile"): UnifiedVpnProfile {
        return when {
            content.contains("[Interface]", ignoreCase = true) -> {
                parseWireGuardConfText(content, fallbackName)
            }
            content.contains("<ca>", ignoreCase = true) ||
            content.contains("client", ignoreCase = true) ||
            content.contains("dev tun", ignoreCase = true) ||
            content.contains("remote ", ignoreCase = true) -> {
                parseOpenVpnText(content, fallbackName)
            }
            content.contains("<AnyConnectProfile>", ignoreCase = true) ||
            content.contains("<HostEntry>", ignoreCase = true) ||
            content.contains("[main]", ignoreCase = true) ||
            content.contains("GroupName=", ignoreCase = true) -> {
                parsePcfOrXmlText(content, fallbackName)
            }
            else -> {
                try {
                    parseWireGuardConfText(content, fallbackName)
                } catch (_: Exception) {
                    parseOpenVpnText(content, fallbackName)
                }
            }
        }
    }
}
