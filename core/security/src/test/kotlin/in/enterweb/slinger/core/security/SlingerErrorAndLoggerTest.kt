package `in`.enterweb.slinger.core.security

import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper
import `in`.enterweb.slinger.core.security.errors.SlingerHttpException
import `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException
import `in`.enterweb.slinger.core.security.logging.LogSeverity
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.EOFException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.KeyStoreException

class SlingerErrorAndLoggerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        SlingerLogger.resetForTesting(null)
    }

    @Test
    fun errorMapper_mapsTimeoutDnsAndAuthErrors() {
        val timeout = SlingerErrorMapper.fromThrowable(SocketTimeoutException("read timed out"), "HTTPS", "poll")
        assertTrue(timeout is SlingerError.NetworkTimeout)
        assertEquals(RecoveryAction.RETRY, timeout.recoveryAction)
        assertEquals("ERR_SOCKET_TIMEOUT", timeout.code)

        val dns = SlingerErrorMapper.fromThrowable(UnknownHostException("fw.invalid"), "DNS")
        assertTrue(dns is SlingerError.NetworkTimeout)
        assertEquals("ERR_DNS_RESOLUTION", dns.code)

        val auth401 = SlingerErrorMapper.fromThrowable(
            SlingerHttpException(401, "Sophos", "10.0.0.1", "Unauthorized")
        )
        assertTrue(auth401 is SlingerError.AuthFailure)
        assertEquals("ERR_HTTP_401", auth401.code)
        assertEquals(RecoveryAction.CHECK_CREDENTIALS, auth401.recoveryAction)

        val auth403 = SlingerErrorMapper.fromHttpStatus(403, "FortiGate", "10.0.0.2")
        assertTrue(auth403 is SlingerError.AuthFailure)
        assertEquals("ERR_HTTP_403", auth403.code)
    }

    @Test
    fun errorMapper_mapsRateLimitServerErrorDisconnectHostKeyPermissionKeystoreUnsupported() {
        val rateLimit = SlingerErrorMapper.fromHttpStatus(429, "MikroTik", "192.168.88.1", retryAfterSeconds = 12)
        assertTrue(rateLimit is SlingerError.ProtocolMismatch)
        assertEquals("ERR_HTTP_429", rateLimit.code)
        assertTrue(rateLimit.userMessage.contains("12s"))

        val srv503 = SlingerErrorMapper.fromHttpStatus(503, "OPNsense", "192.168.1.1")
        assertTrue(srv503 is SlingerError.ProtocolMismatch)
        assertEquals("ERR_HTTP_503", srv503.code)

        val eof = SlingerErrorMapper.fromThrowable(EOFException("broken pipe"), "SSH")
        assertTrue(eof is SlingerError.ProtocolMismatch)
        assertEquals("ERR_CONNECTION_DROPPED", eof.code)

        val hostKey = SlingerErrorMapper.fromThrowable(
            SshHostKeyMismatchException("10.0.0.5", 22, "SHA256:aaa", "SHA256:bbb")
        )
        assertTrue(hostKey is SlingerError.ProtocolMismatch)
        assertEquals("ERR_SSH_HOST_KEY_MISMATCH", hostKey.code)
        assertEquals(RecoveryAction.VERIFY_CERTIFICATE, hostKey.recoveryAction)

        val perm = SlingerErrorMapper.fromThrowable(SecurityException("ACCESS_LOCAL_NETWORK denied"), "LAN")
        assertTrue(perm is SlingerError.PermissionDenied)
        assertEquals(RecoveryAction.GRANT_PERMISSION, perm.recoveryAction)

        val ks = SlingerErrorMapper.fromThrowable(KeyStoreException("TEE locked"), "VAULT")
        assertTrue(ks is SlingerError.KeystoreFailure)

        val unsup = SlingerErrorMapper.fromThrowable(UnsupportedOperationException("No native RDP"), "RDP")
        assertTrue(unsup is SlingerError.UnsupportedDevice)
    }

    @Test(expected = CancellationException::class)
    fun errorMapper_alwaysRethrowsCancellationException() {
        SlingerErrorMapper.fromThrowable(CancellationException("cancelled"), "LAN")
    }

    @Test
    fun logger_redactsBeforeBufferingAndFiltersByHubAndSeverity() {
        SlingerLogger.i("DEFEND", "VPN", "Connecting with password=SecretVpnPassword123 to 10.20.30.40:51820", "WIREGUARD", latencyMs = 45)
        SlingerLogger.w("PULSE", "LanScanner", "ARP unavailable on /proc/net/arp", "ARP", errorCode = "ERR_ARP_RESTRICTED")
        SlingerLogger.e("PULSE", "FirewallHub", "Sophos HTTP 401 token=sk-abcdefghijklmnopqrstuvwx", "SOPHOS", errorCode = "ERR_HTTP_401")

        val all = SlingerLogger.getEntries()
        assertEquals(3, all.size)

        val export = SlingerLogger.exportFormattedText()
        assertFalse(export.contains("SecretVpnPassword123"))
        assertFalse(export.contains("sk-abcdefghijklmnopqrstuvwx"))
        assertTrue(export.contains("10.20.30.40:51820"))
        assertTrue(export.contains("ERR_HTTP_401"))

        val pulseErrors = SlingerLogger.getEntries(hubFilter = "PULSE", minSeverity = LogSeverity.ERROR)
        assertEquals(1, pulseErrors.size)
        assertEquals("FirewallHub", pulseErrors.first().module)

        val aiOpsBlock = SlingerLogger.getRecentForAiOps(limit = 2, minSeverity = LogSeverity.WARN)
        assertTrue(aiOpsBlock.contains("LanScanner"))
        assertTrue(aiOpsBlock.contains("FirewallHub"))
        assertFalse(aiOpsBlock.contains("SecretVpnPassword123"))
    }

    @Test
    fun logger_persistsAndFlushesToDiskSynchronously() {
        val logDir = tempFolder.newFolder("logs")
        SlingerLogger.init(logDir)
        SlingerLogger.e("SYSTEM", "CrashTest", "Fatal with api_key=AIzaSyD-1234567890abcdefghijklmnopqrstuv", errorCode = "ERR_FATAL")
        SlingerLogger.flushSync()

        val diskBytes = SlingerLogger.getDiskUsageBytes()
        assertTrue(diskBytes > 0L)
        val content = java.io.File(logDir, "slinger_diag.log").readText()
        assertFalse(content.contains("AIzaSyD-1234567890abcdefghijklmnopqrstuv"))
        assertTrue(content.contains("ERR_FATAL"))
    }
}
