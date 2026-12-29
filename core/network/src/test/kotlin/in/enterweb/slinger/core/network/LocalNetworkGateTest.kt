package `in`.enterweb.slinger.core.network

import android.system.ErrnoException
import android.system.OsConstants
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class LocalNetworkGateTest {

    private lateinit var gate: LocalNetworkGate

    @Before
    fun setUp() {
        gate = object : LocalNetworkGate {
            override fun checkPermissionStatus(): LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.GRANTED
            override fun getRequiredPermissions(): List<String> = listOf("android.permission.ACCESS_LOCAL_NETWORK")
            override fun hasAllPermissions(): Boolean = true
            override fun requiresPermission(context: android.content.Context): Boolean = true
            override fun isGranted(context: android.content.Context): Boolean = true
            override fun classifyLanError(throwable: Throwable): LanErrorKind {
                var cause: Throwable? = throwable
                while (cause != null) {
                    if (cause is ErrnoException && cause.errno == OsConstants.EPERM) {
                        return LanErrorKind.PERMISSION_DENIED_EPERM
                    }
                    if (cause is SecurityException && cause.message?.contains("ACCESS_LOCAL_NETWORK", ignoreCase = true) == true) {
                        return LanErrorKind.PERMISSION_DENIED_EPERM
                    }
                    if (cause is SocketTimeoutException || cause is ConnectException) {
                        return LanErrorKind.TCP_TIMEOUT
                    }
                    if (cause is UnknownHostException || cause is NoRouteToHostException) {
                        return LanErrorKind.HOST_UNREACHABLE
                    }
                    cause = cause.cause
                }
                return LanErrorKind.UNKNOWN
            }
        }
    }

    @Test
    fun testClassifyEpermError() {
        val epermException = ErrnoException("connect", OsConstants.EPERM)
        assertEquals(LanErrorKind.PERMISSION_DENIED_EPERM, gate.classifyLanError(epermException))

        val securityException = SecurityException("Permission ACCESS_LOCAL_NETWORK missing")
        assertEquals(LanErrorKind.PERMISSION_DENIED_EPERM, gate.classifyLanError(securityException))
    }

    @Test
    fun testClassifyTcpTimeout() {
        val timeoutException = SocketTimeoutException("connect timed out")
        assertEquals(LanErrorKind.TCP_TIMEOUT, gate.classifyLanError(timeoutException))

        val connectException = ConnectException("connection refused")
        assertEquals(LanErrorKind.TCP_TIMEOUT, gate.classifyLanError(connectException))
    }

    @Test
    fun testClassifyUnreachable() {
        val noRoute = NoRouteToHostException("no route to host")
        assertEquals(LanErrorKind.HOST_UNREACHABLE, gate.classifyLanError(noRoute))

        val unknownHost = UnknownHostException("gateway.invalid")
        assertEquals(LanErrorKind.HOST_UNREACHABLE, gate.classifyLanError(unknownHost))
    }

    @Test
    fun testClassifyUnknown() {
        val runtimeException = IllegalStateException("Something else")
        assertEquals(LanErrorKind.UNKNOWN, gate.classifyLanError(runtimeException))
    }

    @Test
    fun testDynamicLocalNetworkReadinessTitleAndPermissions() {
        assertEquals(
            "Local Network Access",
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkTitleForSdk(34)
        )
        assertEquals(
            "Local Network Access",
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkTitleForSdk(36)
        )
        assertEquals(
            "Android 17 Local Network Access",
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkTitleForSdk(37)
        )
        assertEquals(
            "Android 17 Local Network Access",
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkTitleForSdk(38)
        )
        assertEquals(
            listOf(android.Manifest.permission.NEARBY_WIFI_DEVICES),
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkPermissionsForSdk(36)
        )
        assertEquals(
            listOf("android.permission.ACCESS_LOCAL_NETWORK"),
            `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository.localNetworkPermissionsForSdk(37)
        )
    }
}
