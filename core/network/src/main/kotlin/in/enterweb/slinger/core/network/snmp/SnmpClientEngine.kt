package `in`.enterweb.slinger.core.network.snmp

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.snmp4j.CommunityTarget
import org.snmp4j.PDU
import org.snmp4j.ScopedPDU
import org.snmp4j.Snmp
import org.snmp4j.Target
import org.snmp4j.UserTarget
import org.snmp4j.event.ResponseEvent
import org.snmp4j.mp.MPv3
import org.snmp4j.mp.SnmpConstants
import org.snmp4j.security.AuthHMAC128SHA224
import org.snmp4j.security.AuthHMAC192SHA256
import org.snmp4j.security.AuthHMAC256SHA384
import org.snmp4j.security.AuthHMAC384SHA512
import org.snmp4j.security.AuthMD5
import org.snmp4j.security.AuthSHA
import org.snmp4j.security.Priv3DES
import org.snmp4j.security.PrivAES128
import org.snmp4j.security.PrivAES192
import org.snmp4j.security.PrivAES256
import org.snmp4j.security.PrivDES
import org.snmp4j.security.SecurityModels
import org.snmp4j.security.SecurityProtocols
import org.snmp4j.security.USM
import org.snmp4j.security.UsmUser
import org.snmp4j.smi.Address
import org.snmp4j.smi.GenericAddress
import org.snmp4j.smi.OID
import org.snmp4j.smi.OctetString
import org.snmp4j.smi.VariableBinding
import org.snmp4j.transport.DefaultUdpTransportMapping
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

open class SlingerUdpTransportMapping : DefaultUdpTransportMapping() {
    val boundDatagramSocket: DatagramSocket? get() = this.socket
}

enum class SnmpVersion {
    V1, V2C, V3
}

enum class SnmpSecurityLevel {
    NO_AUTH_NO_PRIV,
    AUTH_NO_PRIV,
    AUTH_PRIV
}

enum class SnmpAuthProtocol {
    NONE, MD5, SHA1, SHA224, SHA256, SHA384, SHA512
}

enum class SnmpPrivProtocol {
    NONE, DES, TRIPLE_DES, AES128, AES192, AES256
}

data class SnmpCredentials(
    val version: SnmpVersion = SnmpVersion.V2C,
    val community: String = "public",
    val securityName: String = "",
    val securityLevel: SnmpSecurityLevel = SnmpSecurityLevel.NO_AUTH_NO_PRIV,
    val authProtocol: SnmpAuthProtocol = SnmpAuthProtocol.NONE,
    val authPassphrase: String = "",
    val privProtocol: SnmpPrivProtocol = SnmpPrivProtocol.NONE,
    val privPassphrase: String = "",
    val timeoutMs: Long = 3000L,
    val retries: Int = 1
)

data class SnmpVariableEntry(
    val oid: String,
    val value: String,
    val syntax: String
)

@Singleton
class SnmpClientEngine @Inject constructor(
    @param:ApplicationContext private val context: Context
) {

    private val configuredUsers = ConcurrentHashMap<String, Boolean>()
    private var isUsmConfigured = false

    private fun ensureUsmInitialized(snmp: Snmp) {
        if (isUsmConfigured) return
        synchronized(this) {
            if (isUsmConfigured) return
            SecurityProtocols.getInstance().addDefaultProtocols()
            val usm = USM(SecurityProtocols.getInstance(), OctetString(MPv3.createLocalEngineID()), 0)
            SecurityModels.getInstance().addSecurityModel(usm)
            isUsmConfigured = true
        }
    }

    private fun registerUsmUserIfNeeded(snmp: Snmp, creds: SnmpCredentials) {
        if (creds.version != SnmpVersion.V3 || creds.securityName.isBlank()) return
        val userKey = "${creds.securityName}:${creds.securityLevel}:${creds.authProtocol}:${creds.privProtocol}"
        if (configuredUsers.containsKey(userKey)) return

        val authOid = when (creds.authProtocol) {
            SnmpAuthProtocol.NONE -> null
            SnmpAuthProtocol.MD5 -> AuthMD5.ID
            SnmpAuthProtocol.SHA1 -> AuthSHA.ID
            SnmpAuthProtocol.SHA224 -> AuthHMAC128SHA224.ID
            SnmpAuthProtocol.SHA256 -> AuthHMAC192SHA256.ID
            SnmpAuthProtocol.SHA384 -> AuthHMAC256SHA384.ID
            SnmpAuthProtocol.SHA512 -> AuthHMAC384SHA512.ID
        }

        val privOid = when (creds.privProtocol) {
            SnmpPrivProtocol.NONE -> null
            SnmpPrivProtocol.DES -> PrivDES.ID
            SnmpPrivProtocol.TRIPLE_DES -> Priv3DES.ID
            SnmpPrivProtocol.AES128 -> PrivAES128.ID
            SnmpPrivProtocol.AES192 -> PrivAES192.ID
            SnmpPrivProtocol.AES256 -> PrivAES256.ID
        }

        val authPass = if (creds.authPassphrase.isNotEmpty()) OctetString(creds.authPassphrase) else null
        val privPass = if (creds.privPassphrase.isNotEmpty()) OctetString(creds.privPassphrase) else null

        val usmUser = UsmUser(OctetString(creds.securityName), authOid, authPass, privOid, privPass)
        snmp.usm?.addUser(usmUser)
        configuredUsers[userKey] = true
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun createTransportMapping(): SlingerUdpTransportMapping {
        val transport = SlingerUdpTransportMapping()
        // Android 17 Local Network socket binding
        if (Build.VERSION.SDK_INT >= 37) {
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                val activeNet = cm?.activeNetwork
                val dSocket = transport.boundDatagramSocket
                if (activeNet != null && dSocket != null) {
                    activeNet.bindSocket(dSocket)
                }
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "PULSE", "SNMP", "Local network socket bind skipped: ${e.message}", "SNMP"
                )
            }
        }
        return transport
    }

    /**
     * Executes single GET request for multiple OIDs.
     */
    suspend fun get(
        host: String,
        port: Int = 161,
        oids: List<String>,
        creds: SnmpCredentials = SnmpCredentials()
    ): Map<String, String> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val transport = createTransportMapping()
        val snmp = Snmp(transport)
        try {
            ensureUsmInitialized(snmp)
            registerUsmUserIfNeeded(snmp, creds)
            transport.listen()

            val target = buildTarget(host, port, creds)
            val pdu = createPdu(creds)
            pdu.type = PDU.GET
            for (oidStr in oids) {
                try {
                    pdu.add(VariableBinding(OID(oidStr)))
                } catch (oidEx: Exception) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                        "PULSE", "SNMP", "Skipping malformed OID '$oidStr': ${oidEx.message}", "SNMP", errorCode = "ERR_SNMP_OID"
                    )
                }
            }
            if (pdu.variableBindings.isEmpty()) return@withContext emptyMap()

            val responseEvent: ResponseEvent<Address>? = snmp.send(pdu, target)
            val responsePdu = responseEvent?.response ?: run {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "PULSE", "SNMP", "No SNMP response from $host:$port (${oids.size} OIDs)", "SNMP",
                    latencyMs = System.currentTimeMillis() - startMs, errorCode = "ERR_SNMP_TIMEOUT"
                )
                return@withContext emptyMap()
            }

            val resultMap = mutableMapOf<String, String>()
            for (vb in responsePdu.variableBindings) {
                val oid = vb.oid.toString()
                val value = vb.variable.toString()
                if (!value.equals("Null", ignoreCase = true) && !value.equals("noSuchObject", ignoreCase = true) && !value.equals("noSuchInstance", ignoreCase = true)) {
                    resultMap[oid] = value
                }
            }
            resultMap
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "PULSE", "SNMP", "SNMP GET failed on $host:$port: ${e.javaClass.simpleName} - ${e.message}", "SNMP",
                latencyMs = System.currentTimeMillis() - startMs, errorCode = "ERR_SNMP_GET"
            )
            emptyMap()
        } finally {
            try { snmp.close() } catch (_: Exception) {}
            try { transport.close() } catch (_: Exception) {}
        }
    }

    /**
     * Performs a high-speed SNMP Walk using GETBULK for v2c/v3 and GETNEXT for v1,
     * equipped with strict lexicographical loop-detection to prevent infinite loops.
     */
    suspend fun walk(
        host: String,
        port: Int = 161,
        rootOid: String,
        creds: SnmpCredentials = SnmpCredentials(),
        maxRepetitions: Int = 25,
        maxEntries: Int = 2000
    ): List<SnmpVariableEntry> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SnmpVariableEntry>()
        val visitedOids = HashSet<String>()
        val transport = createTransportMapping()
        val snmp = Snmp(transport)

        try {
            ensureUsmInitialized(snmp)
            registerUsmUserIfNeeded(snmp, creds)
            transport.listen()

            val target = buildTarget(host, port, creds)
            val root = OID(rootOid)
            var currentOid = root
            var completed = false

            while (!completed && results.size < maxEntries) {
                val pdu = createPdu(creds)
                val isBulkSupported = creds.version != SnmpVersion.V1
                if (isBulkSupported) {
                    pdu.type = PDU.GETBULK
                    pdu.nonRepeaters = 0
                    pdu.maxRepetitions = maxRepetitions
                } else {
                    pdu.type = PDU.GETNEXT
                }

                pdu.add(VariableBinding(currentOid))
                val responseEvent: ResponseEvent<Address>? = snmp.send(pdu, target)
                val responsePdu = responseEvent?.response

                if (responsePdu == null || responsePdu.variableBindings.isEmpty()) {
                    break
                }

                var batchAdded = 0
                for (vb in responsePdu.variableBindings) {
                    val nextOid = vb.oid
                    val oidStr = nextOid.toString()

                    // Loop detection 1: OID must be lexicographically strictly greater than current
                    if (nextOid <= currentOid) {
                        completed = true
                        break
                    }
                    // Loop detection 2: Must be within root OID subtree
                    if (!nextOid.startsWith(root)) {
                        completed = true
                        break
                    }
                    // Loop detection 3: Must not have visited this OID before
                    if (!visitedOids.add(oidStr)) {
                        completed = true
                        break
                    }

                    val varObj = vb.variable
                    val valueStr = varObj.toString()
                    val syntaxStr = varObj.syntaxString ?: "Unknown"

                    if (!valueStr.equals("Null", ignoreCase = true) && !valueStr.equals("endOfMibView", ignoreCase = true)) {
                        results.add(SnmpVariableEntry(oidStr, valueStr, syntaxStr))
                        batchAdded++
                    }

                    currentOid = nextOid
                }

                if (batchAdded == 0) {
                    break
                }
            }

            results
        } catch (e: Exception) {
            results
        } finally {
            try { snmp.close() } catch (_: Exception) {}
            try { transport.close() } catch (_: Exception) {}
        }
    }

    /**
     * Executes SNMP SET request for a given OID and string value.
     */
    suspend fun set(
        host: String,
        port: Int = 161,
        oidStr: String,
        value: String,
        syntax: String = "OCTET_STRING",
        creds: SnmpCredentials = SnmpCredentials()
    ): Boolean = withContext(Dispatchers.IO) {
        val transport = createTransportMapping()
        val snmp = Snmp(transport)
        try {
            ensureUsmInitialized(snmp)
            registerUsmUserIfNeeded(snmp, creds)
            transport.listen()

            val target = buildTarget(host, port, creds)
            val pdu = createPdu(creds)
            pdu.type = PDU.SET

            val oid = OID(oidStr)
            val variable: org.snmp4j.smi.Variable = when (syntax.uppercase()) {
                "INTEGER", "INT" -> org.snmp4j.smi.Integer32(value.toIntOrNull() ?: 0)
                "IPADDRESS", "IP" -> org.snmp4j.smi.IpAddress(value)
                "OID" -> OID(value)
                else -> OctetString(value)
            }
            pdu.add(VariableBinding(oid, variable))

            val responseEvent = snmp.send(pdu, target)
            val responsePdu = responseEvent?.response
            responsePdu != null && responsePdu.errorStatus == PDU.noError
        } catch (e: Exception) {
            false
        } finally {
            try { snmp.close() } catch (_: Exception) {}
            try { transport.close() } catch (_: Exception) {}
        }
    }

    private fun buildTarget(host: String, port: Int, creds: SnmpCredentials): Target<Address> {
        val address = GenericAddress.parse("udp:$host/$port")
        return if (creds.version == SnmpVersion.V3) {
            val userTarget = UserTarget<Address>()
            userTarget.address = address
            userTarget.retries = creds.retries
            userTarget.timeout = creds.timeoutMs
            userTarget.version = SnmpConstants.version3
            userTarget.securityName = OctetString(creds.securityName)
            userTarget.securityLevel = when (creds.securityLevel) {
                SnmpSecurityLevel.NO_AUTH_NO_PRIV -> org.snmp4j.security.SecurityLevel.NOAUTH_NOPRIV
                SnmpSecurityLevel.AUTH_NO_PRIV -> org.snmp4j.security.SecurityLevel.AUTH_NOPRIV
                SnmpSecurityLevel.AUTH_PRIV -> org.snmp4j.security.SecurityLevel.AUTH_PRIV
            }
            userTarget
        } else {
            val commTarget = CommunityTarget<Address>()
            commTarget.community = OctetString(creds.community)
            commTarget.address = address
            commTarget.retries = creds.retries
            commTarget.timeout = creds.timeoutMs
            commTarget.version = if (creds.version == SnmpVersion.V1) SnmpConstants.version1 else SnmpConstants.version2c
            commTarget
        }
    }

    private fun createPdu(creds: SnmpCredentials): PDU {
        return if (creds.version == SnmpVersion.V3) {
            ScopedPDU()
        } else {
            PDU()
        }
    }
}
