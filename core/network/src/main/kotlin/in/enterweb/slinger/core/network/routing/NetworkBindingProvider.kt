package `in`.enterweb.slinger.core.network.routing

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.security.CredentialVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.SocketFactory

@Singleton
class NetworkBindingProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentialVault: CredentialVault
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val prefs: SharedPreferences = context.getSharedPreferences("slinger_network_routing_prefs", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<NetworkRoutingConfig> = _config.asStateFlow()

    private val _boundNetwork = MutableStateFlow<Network?>(null)
    val boundNetwork: StateFlow<Network?> = _boundNetwork.asStateFlow()

    private val _interfaces = MutableStateFlow<List<NetworkInterfaceInfo>>(emptyList())
    val interfaces: StateFlow<List<NetworkInterfaceInfo>> = _interfaces.asStateFlow()

    private var activeCallback: ConnectivityManager.NetworkCallback? = null

    init {
        scope.launch {
            applyInterfaceBinding(_config.value.interfaceBindingMode)
            refreshInterfaces()
        }
    }

    private fun loadConfig(): NetworkRoutingConfig {
        val storedJson = prefs.getString(KEY_ROUTING_CONFIG, null)
        return if (!storedJson.isNullOrBlank()) {
            try {
                json.decodeFromString<NetworkRoutingConfig>(storedJson)
            } catch (_: Exception) {
                NetworkRoutingConfig()
            }
        } else {
            NetworkRoutingConfig()
        }
    }

    fun updateConfig(newConfig: NetworkRoutingConfig) {
        val previousBinding = _config.value.interfaceBindingMode
        _config.value = newConfig
        prefs.edit { putString(KEY_ROUTING_CONFIG, json.encodeToString(newConfig)) }

        if (previousBinding != newConfig.interfaceBindingMode) {
            scope.launch {
                applyInterfaceBinding(newConfig.interfaceBindingMode)
            }
        }
    }

    suspend fun saveProxyPassword(password: String) {
        credentialVault.storeSecret("bastion_proxy_password", password)
    }

    suspend fun getProxyPassword(): String? {
        return credentialVault.getSecret("bastion_proxy_password")
    }

    private fun applyInterfaceBinding(mode: InterfaceBindingMode) {
        activeCallback?.let {
            try {
                cm.unregisterNetworkCallback(it)
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                    "SYSTEM", "NetworkBinding", "Previous network callback already unregistered: ${e.message}"
                )
            }
            activeCallback = null
        }

        if (mode == InterfaceBindingMode.SYSTEM_DEFAULT) {
            _boundNetwork.value = null
            return
        }

        val transportType = when (mode) {
            InterfaceBindingMode.WIFI_ONLY -> NetworkCapabilities.TRANSPORT_WIFI
            InterfaceBindingMode.ETHERNET_ONLY -> NetworkCapabilities.TRANSPORT_ETHERNET
            InterfaceBindingMode.CELLULAR_ONLY -> NetworkCapabilities.TRANSPORT_CELLULAR
            InterfaceBindingMode.VPN_ONLY -> NetworkCapabilities.TRANSPORT_VPN
            InterfaceBindingMode.SYSTEM_DEFAULT -> null
        } ?: return

        val request = NetworkRequest.Builder()
            .addTransportType(transportType)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _boundNetwork.value = network
                refreshInterfaces()
            }

            override fun onLost(network: Network) {
                if (_boundNetwork.value == network) {
                    _boundNetwork.value = null
                }
                refreshInterfaces()
            }
        }

        try {
            cm.requestNetwork(request, callback)
            activeCallback = callback
        } catch (_: SecurityException) {
            // Missing CHANGE_NETWORK_STATE
        }
    }

    fun refreshInterfaces() {
        val list = mutableListOf<NetworkInterfaceInfo>()
        try {
            @Suppress("DEPRECATION")
            val allNetworks = cm.allNetworks
            for (net in allNetworks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                val linkProps = cm.getLinkProperties(net)
                val ip = linkProps?.linkAddresses?.firstOrNull()?.address?.hostAddress

                val typeName = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    else -> "Other"
                }

                list.add(
                    NetworkInterfaceInfo(
                        name = linkProps?.interfaceName ?: typeName,
                        type = typeName,
                        ipAddress = ip,
                        isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                        isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    )
                )
            }
        } catch (_: SecurityException) {
            // Missing ACCESS_NETWORK_STATE on restricted environments
        }
        _interfaces.value = list
    }

    fun createBoundSocket(targetHost: String, targetPort: Int): Socket {
        val currentConfig = _config.value
        val isBypassed = ProxyBypassMatcher.isBypassed(targetHost, currentConfig.bypassList)

        val net = _boundNetwork.value
        val socket = if (isBypassed || currentConfig.proxyMode == ProxyMode.DIRECT) {
            net?.socketFactory?.createSocket() ?: Socket()
        } else if (currentConfig.proxyMode == ProxyMode.SOCKS5 || currentConfig.proxyMode == ProxyMode.ACTIVE_SSH_SOCKS5) {
            val proxyPort = if (currentConfig.proxyMode == ProxyMode.ACTIVE_SSH_SOCKS5) {
                currentConfig.activeSshSocksPort ?: currentConfig.proxyPort
            } else {
                currentConfig.proxyPort
            }
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress(currentConfig.proxyHost, proxyPort))
            Socket(proxy).also { net?.bindSocket(it) }
        } else {
            net?.socketFactory?.createSocket() ?: Socket()
        }

        return socket
    }

    fun bindDatagramSocket(socket: DatagramSocket) {
        _boundNetwork.value?.bindSocket(socket)
    }

    fun resolveHost(host: String): List<InetAddress> {
        return _boundNetwork.value?.getAllByName(host)?.toList()
            ?: InetAddress.getAllByName(host).toList()
    }

    fun getOkHttpClient(): OkHttpClient {
        val currentConfig = _config.value
        val net = _boundNetwork.value

        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)

        if (net != null) {
            builder.socketFactory(net.socketFactory)
            builder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    return try {
                        net.getAllByName(hostname).toList()
                    } catch (_: Exception) {
                        Dns.SYSTEM.lookup(hostname)
                    }
                }
            })
        }

        builder.proxySelector(object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host ?: return listOf(Proxy.NO_PROXY)
                if (ProxyBypassMatcher.isBypassed(host, currentConfig.bypassList) || currentConfig.proxyMode == ProxyMode.DIRECT) {
                    return listOf(Proxy.NO_PROXY)
                }

                return when (currentConfig.proxyMode) {
                    ProxyMode.SOCKS5 -> {
                        listOf(Proxy(Proxy.Type.SOCKS, InetSocketAddress(currentConfig.proxyHost, currentConfig.proxyPort)))
                    }
                    ProxyMode.ACTIVE_SSH_SOCKS5 -> {
                        val port = currentConfig.activeSshSocksPort ?: currentConfig.proxyPort
                        listOf(Proxy(Proxy.Type.SOCKS, InetSocketAddress(currentConfig.proxyHost, port)))
                    }
                    ProxyMode.HTTP_HTTPS -> {
                        listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress(currentConfig.proxyHost, currentConfig.proxyPort)))
                    }
                    ProxyMode.DIRECT -> listOf(Proxy.NO_PROXY)
                }
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
        })

        return builder.build()
    }

    suspend fun testEgressRouting(): EgressTestResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val client = getOkHttpClient()
        val currentConfig = _config.value

        val endpoints = listOf(
            "https://api.ipify.org?format=text",
            "https://icanhazip.com",
            "https://ifconfig.me/ip"
        )

        var resolvedIp: String? = null
        var lastError: String? = null

        for (url in endpoints) {
            try {
                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        resolvedIp = response.body?.string()?.trim()
                        if (!resolvedIp.isNullOrBlank()) {
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                lastError = e.message
            }
        }

        val rtt = System.currentTimeMillis() - startTime
        val boundName = currentConfig.interfaceBindingMode.name
        val proxyUsed = if (currentConfig.proxyMode != ProxyMode.DIRECT) {
            "${currentConfig.proxyMode.name} (${currentConfig.proxyHost}:${currentConfig.proxyPort})"
        } else {
            null
        }

        if (resolvedIp != null) {
            EgressTestResult(
                success = true,
                egressIp = resolvedIp,
                rttMs = rtt,
                boundInterface = boundName,
                proxyUsed = proxyUsed
            )
        } else {
            EgressTestResult(
                success = false,
                egressIp = null,
                rttMs = rtt,
                boundInterface = boundName,
                proxyUsed = proxyUsed,
                errorMessage = lastError ?: "Could not reach egress test servers via bound path."
            )
        }
    }

    companion object {
        private const val KEY_ROUTING_CONFIG = "key_network_routing_config"
    }
}
