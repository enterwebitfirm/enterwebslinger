package `in`.enterweb.slinger.core.network.routing

import kotlinx.serialization.Serializable

enum class InterfaceBindingMode {
    SYSTEM_DEFAULT,
    WIFI_ONLY,
    ETHERNET_ONLY,
    CELLULAR_ONLY,
    VPN_ONLY
}

enum class ProxyMode {
    DIRECT,
    HTTP_HTTPS,
    SOCKS5,
    ACTIVE_SSH_SOCKS5
}

@Serializable
data class NetworkRoutingConfig(
    val interfaceBindingMode: InterfaceBindingMode = InterfaceBindingMode.SYSTEM_DEFAULT,
    val proxyMode: ProxyMode = ProxyMode.DIRECT,
    val proxyHost: String = "127.0.0.1",
    val proxyPort: Int = 1080,
    val proxyUsername: String? = null,
    val bypassList: List<String> = ProxyBypassMatcher.DEFAULT_BYPASS_LIST,
    val activeSshSocksPort: Int? = null
) {
    val isRoutingModified: Boolean
        get() = interfaceBindingMode != InterfaceBindingMode.SYSTEM_DEFAULT || proxyMode != ProxyMode.DIRECT
}

data class NetworkInterfaceInfo(
    val name: String,
    val type: String,
    val ipAddress: String?,
    val isConnected: Boolean,
    val isMetered: Boolean
)

data class EgressTestResult(
    val success: Boolean,
    val egressIp: String?,
    val rttMs: Long,
    val boundInterface: String,
    val proxyUsed: String?,
    val errorMessage: String? = null
)
