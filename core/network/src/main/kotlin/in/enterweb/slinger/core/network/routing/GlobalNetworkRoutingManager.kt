package `in`.enterweb.slinger.core.network.routing

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.Proxy
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RoutingMode {
    data object Direct : RoutingMode
    data class VpnTunnel(val configName: String) : RoutingMode
    data class ActiveSshSocks5(val bindPort: Int, val bastionHost: String) : RoutingMode
}

@Singleton
class GlobalNetworkRoutingManager @Inject constructor() {

    private val _currentMode = MutableStateFlow<RoutingMode>(RoutingMode.Direct)
    val currentMode: StateFlow<RoutingMode> = _currentMode.asStateFlow()

    fun setRoutingMode(mode: RoutingMode) {
        _currentMode.value = mode
    }

    fun applyProxyToOkHttpClientBuilder(builder: OkHttpClient.Builder): OkHttpClient.Builder {
        val mode = _currentMode.value
        if (mode is RoutingMode.ActiveSshSocks5) {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", mode.bindPort))
            builder.proxy(proxy)
        } else {
            builder.proxy(Proxy.NO_PROXY)
        }
        return builder
    }
}
