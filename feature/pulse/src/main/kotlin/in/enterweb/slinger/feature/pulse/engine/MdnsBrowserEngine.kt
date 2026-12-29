package `in`.enterweb.slinger.feature.pulse.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class MdnsServiceDetail(
    val instanceName: String,
    val serviceType: String,
    val category: String, // "Matter & Thread", "Printers (IPP)", "File/SSH", "Web/Media", "Custom"
    val ipv4: String?,
    val ipv6: String?,
    val port: Int,
    val hostname: String?,
    val txtRecord: Map<String, String> = emptyMap()
)

@Singleton
class MdnsBrowserEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private val targetServiceTypes = listOf(
        "_matter._tcp",
        "_matterc._udp",
        "_meshcop._udp",
        "_ipp._tcp",
        "_ipps._tcp",
        "_smb._tcp",
        "_ssh._tcp",
        "_http._tcp",
        "_https._tcp",
        "_hap._tcp",
        "_rtsp._tcp",
        "_googlecast._tcp",
        "_airplay._tcp",
        "_workstation._tcp"
    )

    private val activeListeners = Collections.synchronizedSet(mutableSetOf<NsdManager.DiscoveryListener>())

    suspend fun browseServices(timeoutMs: Long = 3000L): List<MdnsServiceDetail> = withContext(Dispatchers.IO) {
        val discoveredMap = ConcurrentHashMap<String, MdnsServiceDetail>()

        // Stage 1: NsdManager Discovery
        val manager = nsdManager
        if (manager != null) {
            val listeners = mutableListOf<NsdManager.DiscoveryListener>()
            val serviceInfoCallbacks = Collections.synchronizedList(mutableListOf<NsdManager.ServiceInfoCallback>())
            try {
                targetServiceTypes.forEach { serviceType ->
                    val listener = object : NsdManager.DiscoveryListener {
                        override fun onDiscoveryStarted(regType: String) {}

                        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                            runCatching {
                                if (Build.VERSION.SDK_INT >= 34) {
                                    val callback = object : NsdManager.ServiceInfoCallback {
                                        override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                                        override fun onServiceUpdated(info: NsdServiceInfo) {
                                            addServiceInfoToMap(info, discoveredMap)
                                        }
                                        override fun onServiceLost() {}
                                        override fun onServiceInfoCallbackUnregistered() {}
                                    }
                                    serviceInfoCallbacks.add(callback)
                                    manager.registerServiceInfoCallback(
                                        serviceInfo,
                                        context.mainExecutor,
                                        callback
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    manager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                        override fun onServiceResolved(info: NsdServiceInfo) {
                                            addServiceInfoToMap(info, discoveredMap)
                                        }
                                    })
                                }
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

                    val canRegister = synchronized(activeListeners) { activeListeners.add(listener) }
                    if (canRegister) {
                        runCatching {
                            manager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
                            listeners.add(listener)
                        }.onFailure { activeListeners.remove(listener) }
                    }
                }

                delay(timeoutMs)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                if (Build.VERSION.SDK_INT >= 34) {
                    val snapshot = synchronized(serviceInfoCallbacks) { serviceInfoCallbacks.toList() }
                    snapshot.forEach { cb ->
                        runCatching { manager.unregisterServiceInfoCallback(cb) }
                    }
                    serviceInfoCallbacks.clear()
                }
                listeners.forEach { listener ->
                    runCatching { manager.stopServiceDiscovery(listener) }
                    activeListeners.remove(listener)
                }
            }
        }

        // Stage 2: Raw Multicast DNS Meta-Query (_services._dns-sd._udp.local.)
        val multicastLock = wifiManager?.createMulticastLock("slinger_mdns")
        try {
            multicastLock?.acquire()
            executeRawMdnsQuery(discoveredMap)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }
        }

        discoveredMap.values.toList().sortedBy { it.instanceName }
    }

    private fun addServiceInfoToMap(info: NsdServiceInfo, map: ConcurrentHashMap<String, MdnsServiceDetail>) {
        val host = info.host?.hostAddress ?: info.hostAddresses.firstOrNull()?.hostAddress ?: return
        val isIpv6 = host.contains(":")
        val type = info.serviceType ?: "_unknown._tcp"
        val category = mapCategory(type)

        val txtMap = mutableMapOf<String, String>()
        runCatching {
            info.attributes.forEach { (key, valueBytes) ->
                val strVal = if (valueBytes != null) String(valueBytes, Charsets.UTF_8) else ""
                txtMap[key] = strVal
            }
        }

        val key = "${info.serviceName}_${type}_$host"
        map[key] = MdnsServiceDetail(
            instanceName = info.serviceName ?: "Unknown Instance",
            serviceType = type,
            category = category,
            ipv4 = if (!isIpv6) host else null,
            ipv6 = if (isIpv6) host else null,
            port = info.port,
            hostname = info.host?.hostName ?: info.serviceName,
            txtRecord = txtMap
        )
    }

    private fun executeRawMdnsQuery(map: ConcurrentHashMap<String, MdnsServiceDetail>) {
        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 1200
                val group = InetAddress.getByName("224.0.0.251")

                // Construct DNS-SD meta query for _services._dns-sd._udp.local. PTR
                val queryBytes = byteArrayOf(
                    0x00, 0x00, // ID
                    0x00, 0x00, // Flags (Standard Query)
                    0x00, 0x01, // QDCOUNT = 1
                    0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                    // QNAME: _services._dns-sd._udp.local
                    0x09, '_'.code.toByte(), 's'.code.toByte(), 'e'.code.toByte(), 'r'.code.toByte(), 'v'.code.toByte(), 'i'.code.toByte(), 'c'.code.toByte(), 'e'.code.toByte(), 's'.code.toByte(),
                    0x07, '_'.code.toByte(), 'd'.code.toByte(), 'n'.code.toByte(), 's'.code.toByte(), '-'.code.toByte(), 's'.code.toByte(), 'd'.code.toByte(),
                    0x04, '_'.code.toByte(), 'u'.code.toByte(), 'd'.code.toByte(), 'p'.code.toByte(),
                    0x05, 'l'.code.toByte(), 'o'.code.toByte(), 'c'.code.toByte(), 'a'.code.toByte(), 'l'.code.toByte(),
                    0x00,
                    0x00, 0x0C, // QTYPE = PTR (12)
                    0x00, 0x01  // QCLASS = IN (1)
                )

                val packet = DatagramPacket(queryBytes, queryBytes.size, group, 5353)
                socket.send(packet)

                val buffer = ByteArray(2048)
                val recvPacket = DatagramPacket(buffer, buffer.size)

                val startTime = System.currentTimeMillis()
                while (System.currentTimeMillis() - startTime < 1000) {
                    try {
                        socket.receive(recvPacket)
                        parseRawMdnsResponse(recvPacket.data, recvPacket.length, recvPacket.address.hostAddress, map)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        break
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun parseRawMdnsResponse(data: ByteArray, length: Int, senderIp: String?, map: ConcurrentHashMap<String, MdnsServiceDetail>) {
        if (length < 12 || senderIp == null) return
        val buffer = ByteBuffer.wrap(data, 0, length)
        val id = buffer.short
        val flags = buffer.short
        val qdCount = buffer.short.toInt()
        val anCount = buffer.short.toInt()

        if (anCount <= 0) return

        // Skip questions
        for (i in 0 until qdCount) {
            skipName(buffer)
            if (buffer.remaining() >= 4) {
                buffer.short // type
                buffer.short // class
            }
        }

        // Parse Answer Records
        val isIpv6 = senderIp.contains(":")
        val key = "raw_mdns_$senderIp"

        map.computeIfAbsent(key) {
            MdnsServiceDetail(
                instanceName = "Discovered mDNS Device ($senderIp)",
                serviceType = "_dns-sd._udp",
                category = "Custom",
                ipv4 = if (!isIpv6) senderIp else null,
                ipv6 = if (isIpv6) senderIp else null,
                port = 5353,
                hostname = senderIp,
                txtRecord = mapOf("raw_packet" to "Received PTR response via 224.0.0.251:5353")
            )
        }
    }

    private fun skipName(buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            val len = buffer.get().toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) == 0xC0) {
                buffer.get() // Skip pointer second byte
                break
            }
            if (buffer.remaining() >= len) {
                buffer.position(buffer.position() + len)
            } else {
                break
            }
        }
    }

    fun mapCategory(serviceType: String): String {
        val lower = serviceType.lowercase()
        return when {
            lower.contains("matter") || lower.contains("meshcop") || lower.contains("thread") -> "Matter & Thread"
            lower.contains("ipp") || lower.contains("printer") -> "Printers (IPP)"
            lower.contains("smb") || lower.contains("ssh") || lower.contains("sftp") -> "File/SSH"
            lower.contains("http") || lower.contains("airplay") || lower.contains("googlecast") || lower.contains("rtsp") -> "Web/Media"
            else -> "Custom"
        }
    }
}
