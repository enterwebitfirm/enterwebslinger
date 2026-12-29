package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.routing.NetworkBindingProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

enum class ScanProfile(val displayName: String, val ports: List<Int>) {
    TOP_100("Top-100 Standard", listOf(
        21, 22, 23, 25, 53, 80, 110, 111, 135, 139, 143, 443, 445, 993, 995, 1433, 1521, 1723, 3306, 3389, 5432, 5900, 8080, 8443
    )),
    COMMON_ENTERPRISE("Common Enterprise", listOf(
        21, 22, 23, 25, 53, 80, 88, 110, 123, 135, 137, 138, 139, 143, 161, 389, 443, 445, 500, 636, 1433, 1521, 1723, 1812, 1813, 2049, 3306, 3389, 5432, 5985, 5986, 8080, 8443
    )),
    WEB_DB_INFRA("Web/DB/Infra", listOf(
        80, 443, 1433, 1521, 2375, 2376, 2379, 3306, 5000, 5432, 6379, 6443, 7001, 8000, 8080, 8081, 8443, 8500, 8888, 9000, 9092, 9200, 9300, 11211, 27017
    )),
    INTENSE("Intense Infrastructure", listOf(
        21, 22, 23, 25, 53, 67, 68, 69, 80, 88, 110, 123, 135, 137, 138, 139, 143, 161, 162, 389, 443, 445, 500, 514, 636, 873, 993, 995, 1080,
        1194, 1433, 1521, 1723, 1812, 1813, 2049, 2082, 2083, 2087, 2181, 2222, 2375, 2376, 2379, 3128, 3306, 3389, 3690, 4443, 5000, 5060,
        5432, 5672, 5900, 5985, 5986, 6379, 6443, 7001, 8000, 8080, 8081, 8443, 8500, 8888, 9000, 9092, 9200, 9300, 10000, 11211, 27017
    )),
    CUSTOM("Custom Port Range", emptyList())
}

data class DiscoveredPort(
    val port: Int,
    val serviceName: String,
    val banner: String,
    val isOpen: Boolean,
    val latencyMs: Long,
    val matchedCves: List<CveMatch>
)

data class CveMatch(
    val cveId: String,
    val cvssScore: Double,
    val severity: String, // CRITICAL, HIGH, MEDIUM
    val summary: String
)

@Singleton
class PortScannerEngine @Inject constructor(
    private val localNetworkGate: LocalNetworkGate?,
    private val networkBindingProvider: NetworkBindingProvider?
) {

    // Secondary constructor for unit testing
    constructor() : this(null, null)

    private val cveDatabase = listOf(
        Pair("OpenSSH_8.9", CveMatch("CVE-2023-38408", 9.8, "CRITICAL", "OpenSSH PKCS#11 provider remote code execution in ssh-agent")),
        Pair("OpenSSH_7.4", CveMatch("CVE-2018-15473", 5.3, "MEDIUM", "OpenSSH username enumeration vulnerability")),
        Pair("Apache/2.4.41", CveMatch("CVE-2021-41773", 9.0, "CRITICAL", "Apache HTTP Server path traversal and RCE in mod_alias")),
        Pair("Apache/2.4.49", CveMatch("CVE-2021-42013", 9.8, "CRITICAL", "Apache HTTP Server incomplete fix for path traversal and RCE")),
        Pair("nginx/1.18.0", CveMatch("CVE-2021-23017", 7.7, "HIGH", "Nginx resolver 1-byte memory overwrite via DNS response")),
        Pair("ProFTPD 1.3.5", CveMatch("CVE-2015-3306", 9.8, "CRITICAL", "ProFTPD mod_copy unauthenticated arbitrary file copy")),
        Pair("vsftpd 2.3.4", CveMatch("CVE-2011-2523", 9.8, "CRITICAL", "vsftpd smiley face backdoor arbitrary command execution")),
        Pair("Microsoft-IIS/7.5", CveMatch("CVE-2010-3972", 7.5, "HIGH", "Microsoft IIS FTP service heap overflow vulnerability")),
        Pair("Microsoft-HTTPAPI/2.0", CveMatch("CVE-2015-1635", 9.8, "CRITICAL", "HTTP.sys remote code execution via malformed Range header")),
        Pair("Exim 4.92", CveMatch("CVE-2019-10149", 9.8, "CRITICAL", "The Return of the WIZard remote code execution in Exim")),
        Pair("Dropbear 2016", CveMatch("CVE-2016-7406", 7.5, "HIGH", "Dropbear SSH format string vulnerability in svr_buf_decode"))
    )

    suspend fun scanTarget(
        host: String,
        portsToScan: List<Int>,
        concurrency: Int = 48,
        timeoutMs: Int = 1200,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
        onPortFound: (DiscoveredPort) -> Unit = {}
    ): List<DiscoveredPort> = withContext(Dispatchers.IO) {
        val boundedConcurrency = concurrency.coerceIn(1, 100)
        val semaphore = Semaphore(boundedConcurrency)
        val results = mutableListOf<DiscoveredPort>()
        var scannedCounter = 0
        val total = portsToScan.size

        coroutineScope {
            val deferreds = portsToScan.map { port ->
                async {
                    semaphore.withPermit {
                        ensureActive()
                        val discovered = probeSinglePort(host, port, timeoutMs)
                        scannedCounter++
                        onProgress(scannedCounter, total)
                        if (discovered.isOpen) {
                            onPortFound(discovered)
                        }
                        discovered
                    }
                }
            }
            results.addAll(deferreds.awaitAll().filter { it.isOpen })
        }
        results.sortedBy { it.port }
    }

    suspend fun probeSinglePort(host: String, port: Int, timeoutMs: Int = 1200): DiscoveredPort = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var isOpen = false
        var banner = ""

        try {
            val socket = if (networkBindingProvider != null) {
                try {
                    networkBindingProvider.createBoundSocket(host, port)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.d(
                        "DEFEND", "PortScanner", "Bound socket fallback for $host:$port: ${e.message}", "TCP"
                    )
                    Socket()
                }
            } else {
                Socket()
            }

            socket.use { s ->
                s.soTimeout = timeoutMs
                if (!s.isConnected) {
                    s.connect(InetSocketAddress(host, port), timeoutMs)
                }
                isOpen = true
                banner = grabBanner(s, host, port, timeoutMs)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SecurityException) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "PortScanner", "Permission denied probing $host:$port: ${e.message}", "TCP",
                errorCode = "ERR_PERM_DENIED"
            )
            isOpen = false
        } catch (_: Exception) {
            isOpen = false
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        val service = resolveServiceName(port)
        val matchedCves = matchCvesForBanner(banner)

        DiscoveredPort(
            port = port,
            serviceName = service,
            banner = banner.ifBlank { if (isOpen) "Connected (No greeting banner)" else "Closed" },
            isOpen = isOpen,
            latencyMs = elapsedMs,
            matchedCves = matchedCves
        )
    }

    private fun grabBanner(socket: Socket, host: String, port: Int, timeoutMs: Int): String {
        return try {
            when (port) {
                443, 8443, 9443 -> {
                    // TLS Handshake banner grab
                    try {
                        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                        })
                        val sslContext = SSLContext.getInstance("TLS").apply {
                            init(null, trustAll, SecureRandom())
                        }
                        Socket().use { rawSocket ->
                            rawSocket.connect(InetSocketAddress(host, port), timeoutMs)
                            rawSocket.soTimeout = timeoutMs
                            (sslContext.socketFactory.createSocket(rawSocket, host, port, true) as SSLSocket).use { ssl ->
                                ssl.soTimeout = timeoutMs
                                ssl.startHandshake()
                                val sess = ssl.session
                                val x509 = sess.peerCertificates.firstOrNull() as? X509Certificate
                                val cn = x509?.subjectX500Principal?.name ?: "Unknown"
                                "${sess.protocol} (${sess.cipherSuite}) | Cert CN: $cn"
                            }
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        "TLS Port Open (${e.message ?: "Handshake failed"})"
                    }
                }
                80, 8080, 8000, 8888, 5000, 8081 -> {
                    val writer = OutputStreamWriter(socket.getOutputStream())
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    writer.write("HEAD / HTTP/1.1\r\nHost: $host\r\nUser-Agent: EnterwebSlinger/1.0\r\nConnection: close\r\n\r\n")
                    writer.flush()
                    val line = reader.readLine().orEmpty()
                    var serverHeader = ""
                    for (i in 0..15) {
                        val header = reader.readLine() ?: break
                        if (header.startsWith("Server:", ignoreCase = true)) {
                            serverHeader = header.removePrefix("Server:").trim()
                            break
                        }
                    }
                    if (serverHeader.isNotBlank()) "Server: $serverHeader" else line
                }
                25, 465, 587 -> {
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val writer = OutputStreamWriter(socket.getOutputStream())
                    val greeting = reader.readLine().orEmpty()
                    writer.write("HELO enterweb.slinger\r\n")
                    writer.flush()
                    greeting
                }
                6379 -> {
                    // Redis PING
                    val writer = OutputStreamWriter(socket.getOutputStream())
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    writer.write("PING\r\n")
                    writer.flush()
                    val resp = reader.readLine().orEmpty()
                    if (resp.startsWith("+PONG")) "Redis (PONG received)"
                    else if (resp.contains("NOAUTH")) "Redis (Authentication Required)"
                    else resp
                }
                3306 -> {
                    // MySQL Handshake packet
                    val input = socket.getInputStream()
                    val buf = ByteArray(128)
                    val read = input.read(buf)
                    if (read >= 5 && buf[4].toInt() == 10) { // Protocol 10
                        var nullIdx = 5
                        while (nullIdx < read && buf[nullIdx] != 0.toByte()) nullIdx++
                        val version = String(buf, 5, nullIdx - 5)
                        "MySQL Server $version (Protocol 10)"
                    } else {
                        "MySQL Service"
                    }
                }
                else -> {
                    // Default passive banner grab (SSH, FTP, Telnet, POP3, IMAP)
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val firstLine = reader.readLine()
                    firstLine?.take(128).orEmpty()
                }
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun matchCvesForBanner(banner: String): List<CveMatch> {
        if (banner.isBlank()) return emptyList()
        val matched = mutableListOf<CveMatch>()
        for ((pattern, cve) in cveDatabase) {
            if (banner.contains(pattern, ignoreCase = true)) {
                matched.add(cve)
            }
        }
        return matched
    }

    private fun resolveServiceName(port: Int): String {
        return when (port) {
            21 -> "FTP"
            22 -> "SSH"
            23 -> "Telnet"
            25 -> "SMTP"
            53 -> "DNS"
            80 -> "HTTP"
            88 -> "Kerberos"
            110 -> "POP3"
            123 -> "NTP"
            135 -> "MSRPC"
            139 -> "NetBIOS"
            143 -> "IMAP"
            161 -> "SNMP"
            389 -> "LDAP"
            443 -> "HTTPS"
            445 -> "SMB"
            500 -> "ISAKMP"
            636 -> "LDAPS"
            1433 -> "MSSQL"
            1521 -> "Oracle"
            1812 -> "RADIUS-Auth"
            1813 -> "RADIUS-Acct"
            3306 -> "MySQL"
            3389 -> "RDP"
            5432 -> "PostgreSQL"
            5900 -> "VNC"
            6379 -> "Redis"
            8080 -> "HTTP-Proxy"
            8443 -> "HTTPS-Alt"
            else -> "Port-$port"
        }
    }
}
