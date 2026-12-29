package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class SpfAuditResult(
    val spfRecord: String,
    val lookupCount: Int,
    val isValidDepth: Boolean,
    val mechanisms: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

data class DkimAuditResult(
    val selector: String,
    val publicKeyFound: Boolean,
    val keyAlgorithm: String,
    val rawRecord: String
)

data class DmarcAuditResult(
    val policy: String,
    val subdomainPolicy: String,
    val percentage: Int,
    val ruaReportingUri: String,
    val isStrict: Boolean,
    val rawRecord: String
)

data class RblCheckResult(
    val zone: String,
    val isListed: Boolean,
    val returnCode: String? = null
)

data class SmtpStartTlsResult(
    val host: String,
    val banner: String,
    val startTlsSupported: Boolean,
    val tlsCipher: String? = null,
    val tlsVersion: String? = null,
    val isSuccess: Boolean
)

data class ReceivedHop(
    val fromHost: String,
    val byHost: String,
    val timestamp: String,
    val delaySeconds: Long
)

@Singleton
class EmailDeliverabilityEngine @Inject constructor(
    private val dnsEngine: DnsEngine
) {

    private val rblZones = listOf(
        "zen.spamhaus.org", "bl.spamcop.net", "b.barracudacentral.org",
        "dnsbl.sorbs.net", "spam.dnsbl.sorbs.net", "cbl.abuseat.org",
        "ix.dnsbl.manitu.net", "truncate.gbudb.net", "bl.mailspike.net",
        "psbl.surriel.com", "dnsbl-1.uceprotect.net", "dnsbl-2.uceprotect.net",
        "dnsbl-3.uceprotect.net", "backscatterer.org", "all.s5h.net",
        "rbl.interserver.net", "hostkarma.junkemailfilter.com", "bl.blocklist.de",
        "mail-abuse.com", "spambot.bls.digibase.ca", "rbl.megarbl.net",
        "ubl.unsubscore.com", "bl.nordspam.com", "dnsbl.dronebl.org",
        "dyna.spamrats.com", "noptr.spamrats.com", "spam.spamrats.com",
        "auth.spamrats.com", "relays.nether.net", "bl.tiopan.com",
        "dnsbl.rv-soft.info", "access.redhawk.org", "blackholes.wirehub.net",
        "dnsbl.anticaptcha.net", "rbl.efnetrbl.org", "tor.dan.me.uk",
        "exitnodes.tor.dnsbl.sectoor.de", "dnsbl.calivent.com.pe",
        "dnsbl.zapbl.net", "ip.v4bl.org", "netscan.rbl.blockedservers.com",
        "spam.pedantic.org", "rbl.schulte.org", "virbl.dnsbl.bit.nl",
        "bl.spameatingmonkey.net", "uribl.spameatingmonkey.net",
        "backscatter.spameatingmonkey.net", "netblock.pedantic.org",
        "query.bondedsender.org", "plus.bondedsender.org"
    )

    fun auditSpf(spfRecord: String): SpfAuditResult {
        val terms = spfRecord.split("\\s+".toRegex()).filter { it.isNotBlank() }
        val mechanisms = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        var lookupCount = 0

        for (term in terms) {
            val clean = term.lowercase().removePrefix("+").removePrefix("-").removePrefix("~").removePrefix("?")
            mechanisms.add(term)

            when {
                clean.startsWith("include:") -> {
                    lookupCount++
                }
                clean.startsWith("redirect=") -> {
                    lookupCount++
                }
                clean.startsWith("exists:") -> {
                    lookupCount++
                }
                clean.startsWith("ptr") -> {
                    lookupCount++
                    warnings.add("PTR mechanism is deprecated (RFC 7208 Section 5.5).")
                }
                clean == "a" || clean.startsWith("a:") || clean.startsWith("a/") -> {
                    lookupCount++
                }
                clean == "mx" || clean.startsWith("mx:") || clean.startsWith("mx/") -> {
                    lookupCount++
                }
            }
        }

        if (lookupCount > 10) {
            warnings.add("Exceeds 10-DNS-lookup limit ($lookupCount lookups). SPF evaluation will return Permerror!")
        }

        return SpfAuditResult(
            spfRecord = spfRecord,
            lookupCount = lookupCount,
            isValidDepth = lookupCount <= 10,
            mechanisms = mechanisms,
            warnings = warnings
        )
    }

    suspend fun auditDomainDkim(domain: String, selector: String = "google"): DkimAuditResult = withContext(Dispatchers.IO) {
        val dkimName = "$selector._domainkey.$domain"
        val records = dnsEngine.queryDoH(dkimName, "TXT")
        val dkimRecord = records.firstOrNull { it.value.contains("v=DKIM1", ignoreCase = true) || it.value.contains("p=", ignoreCase = true) }?.value ?: ""

        val hasKey = dkimRecord.contains("p=") && !dkimRecord.contains("p=;")
        val algo = if (dkimRecord.contains("k=ed25519", ignoreCase = true)) "Ed25519" else "RSA"

        DkimAuditResult(
            selector = selector,
            publicKeyFound = hasKey,
            keyAlgorithm = algo,
            rawRecord = dkimRecord.ifEmpty { "No DKIM key found at $dkimName" }
        )
    }

    suspend fun auditDomainDmarc(domain: String): DmarcAuditResult = withContext(Dispatchers.IO) {
        val dmarcName = "_dmarc.$domain"
        val records = dnsEngine.queryDoH(dmarcName, "TXT")
        val record = records.firstOrNull { it.value.contains("v=DMARC1", ignoreCase = true) }?.value ?: ""

        var policy = "none"
        var subPolicy = "none"
        var pct = 100
        var rua = ""

        if (record.isNotBlank()) {
            val tags = record.split(";").map { it.trim() }
            for (tag in tags) {
                val parts = tag.split("=")
                if (parts.size == 2) {
                    val k = parts[0].trim().lowercase()
                    val v = parts[1].trim()
                    when (k) {
                        "p" -> policy = v
                        "sp" -> subPolicy = v
                        "pct" -> pct = v.toIntOrNull() ?: 100
                        "rua" -> rua = v
                    }
                }
            }
        }

        DmarcAuditResult(
            policy = policy,
            subdomainPolicy = subPolicy.ifEmpty { policy },
            percentage = pct,
            ruaReportingUri = rua.ifEmpty { "None" },
            isStrict = policy == "reject" || policy == "quarantine",
            rawRecord = record.ifEmpty { "No DMARC policy published at $dmarcName" }
        )
    }

    suspend fun checkRbls(ip: String): List<RblCheckResult> = coroutineScope {
        val octets = ip.split(".")
        if (octets.size != 4) return@coroutineScope emptyList()
        val reversedIp = "${octets[3]}.${octets[2]}.${octets[1]}.${octets[0]}"

        val semaphore = Semaphore(20)
        rblZones.map { zone ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val lookupHost = "$reversedIp.$zone"
                    try {
                        val addr = InetAddress.getByName(lookupHost)
                        val returnCode = addr.hostAddress
                        RblCheckResult(zone = zone, isListed = true, returnCode = returnCode)
                    } catch (_: Exception) {
                        RblCheckResult(zone = zone, isListed = false)
                    }
                }
            }
        }.awaitAll()
    }

    suspend fun probeSmtpStartTls(host: String, port: Int = 25): SmtpStartTlsResult = withContext(Dispatchers.IO) {
        var banner = ""
        var startTls = false
        var cipher: String? = null
        var version: String? = null
        var success = false

        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 4000
                BufferedReader(InputStreamReader(socket.getInputStream())).use { reader ->
                    OutputStreamWriter(socket.getOutputStream()).use { writer ->
                        banner = reader.readLine() ?: ""
                        writer.write("EHLO slinger.enterweb.in\r\n")
                        writer.flush()

                        var line: String?
                        while (reader.readLine().also { line = it } != null) {
                            if (line?.contains("STARTTLS", ignoreCase = true) == true) {
                                startTls = true
                            }
                            if (line?.startsWith("250 ") == true) break
                        }

                        if (startTls) {
                            writer.write("STARTTLS\r\n")
                            writer.flush()
                            val response = reader.readLine() ?: ""
                            if (response.startsWith("220")) {
                                val sslSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                                (sslSocketFactory.createSocket(
                                    socket,
                                    host,
                                    port,
                                    true
                                ) as SSLSocket).use { sslSocket ->
                                    sslSocket.soTimeout = 4000
                                    sslSocket.startHandshake()
                                    cipher = sslSocket.session.cipherSuite
                                    version = sslSocket.session.protocol
                                    success = true
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (banner.isEmpty()) banner = "Connection error: ${e.message}"
        }

        SmtpStartTlsResult(
            host = host,
            banner = banner,
            startTlsSupported = startTls,
            tlsCipher = cipher,
            tlsVersion = version,
            isSuccess = success
        )
    }

    fun parseReceivedHeaders(rawHeaders: String): List<ReceivedHop> {
        val hops = mutableListOf<ReceivedHop>()
        val lines = rawHeaders.split("\n")
        val receivedBlocks = mutableListOf<String>()
        var currentBlock = StringBuilder()

        for (line in lines) {
            if (line.startsWith("Received:", ignoreCase = true)) {
                if (currentBlock.isNotEmpty()) {
                    receivedBlocks.add(currentBlock.toString().trim())
                }
                currentBlock = StringBuilder(line.removePrefix("Received:").trim())
            } else if (currentBlock.isNotEmpty() && (line.startsWith(" ") || line.startsWith("\t"))) {
                currentBlock.append(" ").append(line.trim())
            }
        }
        if (currentBlock.isNotEmpty()) {
            receivedBlocks.add(currentBlock.toString().trim())
        }

        val dateFormat = SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US)
        var prevTimeMs: Long? = null

        // Received headers are in reverse order (newest first)
        for (block in receivedBlocks.reversed()) {
            val fromMatch = Regex("""from\s+([^\s;]+)""", RegexOption.IGNORE_CASE).find(block)
            val byMatch = Regex("""by\s+([^\s;]+)""", RegexOption.IGNORE_CASE).find(block)
            val dateStr = block.substringAfterLast(";", "").trim()

            val fromHost = fromMatch?.groupValues?.get(1) ?: "Unknown"
            val byHost = byMatch?.groupValues?.get(1) ?: "Unknown"

            var delaySec = 0L
            try {
                val parsedDate = dateFormat.parse(dateStr)
                if (parsedDate != null) {
                    val timeMs = parsedDate.time
                    if (prevTimeMs != null) {
                        delaySec = (timeMs - prevTimeMs) / 1000
                    }
                    prevTimeMs = timeMs
                }
            } catch (_: Exception) {}

            hops.add(
                ReceivedHop(
                    fromHost = fromHost,
                    byHost = byHost,
                    timestamp = dateStr.ifEmpty { "Timestamp N/A" },
                    delaySeconds = delaySec.coerceAtLeast(0)
                )
            )
        }

        return hops
    }
}
