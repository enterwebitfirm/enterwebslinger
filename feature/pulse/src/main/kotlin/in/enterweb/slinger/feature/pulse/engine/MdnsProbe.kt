package `in`.enterweb.slinger.feature.pulse.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class MdnsDiscoveredService(
    val ip: String,
    val serviceName: String,
    val serviceType: String,
    val port: Int
)

@Singleton
class MdnsProbe @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val targetServiceTypes = listOf(
        "_http._tcp",
        "_ipp._tcp",
        "_smb._tcp",
        "_ssh._tcp",
        "_rtsp._tcp",
        "_hap._tcp",
        "_googlecast._tcp",
        "_airplay._tcp"
    )

    private val activeListeners = Collections.synchronizedSet(mutableSetOf<NsdManager.DiscoveryListener>())

    /**
     * Discovers active mDNS/Bonjour services across common network protocols.
     * Wrapped in strict listener guards so duplicate registrations and stop failures never crash.
     */
    suspend fun discoverServices(timeoutMs: Long = 1500L): Map<String, List<MdnsDiscoveredService>> = withContext(Dispatchers.IO) {
        val manager = nsdManager ?: return@withContext emptyMap()
        val discoveredMap = ConcurrentHashMap<String, MutableList<MdnsDiscoveredService>>()
        val currentSessionListeners = mutableListOf<NsdManager.DiscoveryListener>()

        try {
            targetServiceTypes.forEach { serviceType ->
                val listener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) {}

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        runCatching {
                            manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}

                                override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                                    val host = resolvedInfo.host?.hostAddress ?: return
                                    val entry = MdnsDiscoveredService(
                                        ip = host,
                                        serviceName = resolvedInfo.serviceName,
                                        serviceType = resolvedInfo.serviceType,
                                        port = resolvedInfo.port
                                    )
                                    discoveredMap.computeIfAbsent(host) { mutableListOf() }.add(entry)
                                }
                            })
                        }
                    }

                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onDiscoveryStopped(serviceType: String) {
                        activeListeners.remove(this)
                    }
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        activeListeners.remove(this)
                    }
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                        activeListeners.remove(this)
                    }
                }

                val canRegister = synchronized(activeListeners) {
                    if (!activeListeners.contains(listener)) {
                        activeListeners.add(listener)
                        true
                    } else {
                        false
                    }
                }

                if (canRegister) {
                    runCatching {
                        manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                        currentSessionListeners.add(listener)
                    }.onFailure {
                        activeListeners.remove(listener)
                    }
                }
            }

            delay(timeoutMs)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Guard against unexpected errors
        } finally {
            currentSessionListeners.forEach { listener ->
                runCatching {
                    manager.stopServiceDiscovery(listener)
                }
                activeListeners.remove(listener)
            }
        }

        discoveredMap
    }
}
