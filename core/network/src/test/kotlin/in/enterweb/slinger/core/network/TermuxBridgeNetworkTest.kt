package `in`.enterweb.slinger.core.network

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TermuxBridgeNetworkTest {

    @Test
    fun testTermuxCommandRequestEquality() {
        val req1 = TermuxCommandRequest(
            executablePath = "/data/data/com.termux/files/usr/bin/nmap",
            arguments = arrayOf("-sV", "192.168.1.1"),
            workDir = "/data/data/com.termux/files/home",
            inBackground = true
        )
        val req2 = TermuxCommandRequest(
            executablePath = "/data/data/com.termux/files/usr/bin/nmap",
            arguments = arrayOf("-sV", "192.168.1.1"),
            workDir = "/data/data/com.termux/files/home",
            inBackground = true
        )

        assertEquals(req1, req2)
        assertEquals(req1.hashCode(), req2.hashCode())
    }

    @Test
    fun testBuildRunCommandIntent() {
        val mockContext = mock(Context::class.java)
        val detector = object : TermuxEnvironmentDetector {
            override suspend fun detectEnvironment(host: String, port: Int): TermuxEnvironmentStatus =
                TermuxEnvironmentStatus(isInstalled = true, isRunCommandAvailable = true, isRunCommandPermissionGranted = true, isSshdReachable = true)
            override fun isTermuxInstalled(): Boolean = true
            override fun isRunCommandServiceAvailable(): Boolean = true
            override fun isRunCommandPermissionGranted(): Boolean = true
            override suspend fun checkSshdReachable(host: String, port: Int, timeoutMs: Int): Boolean = true
        }

        val client = TermuxRunCommandClientImpl(mockContext, detector)
        val request = TermuxCommandRequest(
            executablePath = "/data/data/com.termux/files/usr/bin/dig",
            arguments = arrayOf("example.com", "+short"),
            workDir = "/data/data/com.termux/files/home",
            inBackground = true
        )

        val intent = client.buildRunCommandIntent(request)
        assertEquals("com.termux.RUN_COMMAND", intent.action)
        assertEquals("com.termux", intent.component?.packageName)
        assertEquals("com.termux.app.RunCommandService", intent.component?.className)
        assertEquals("/data/data/com.termux/files/usr/bin/dig", intent.getStringExtra("com.termux.RUN_COMMAND_PATH"))
        assertEquals(true, intent.getBooleanExtra("com.termux.RUN_COMMAND_BACKGROUND", false))
        assertEquals("/data/data/com.termux/files/home", intent.getStringExtra("com.termux.RUN_COMMAND_WORKDIR"))
    }

    @Test
    fun testExecuteCommandWhenNotInstalled() = runBlocking {
        val mockContext = mock(Context::class.java)
        val detector = object : TermuxEnvironmentDetector {
            override suspend fun detectEnvironment(host: String, port: Int): TermuxEnvironmentStatus =
                TermuxEnvironmentStatus(isInstalled = false, isRunCommandAvailable = false, isRunCommandPermissionGranted = false, isSshdReachable = false)
            override fun isTermuxInstalled(): Boolean = false
            override fun isRunCommandServiceAvailable(): Boolean = false
            override fun isRunCommandPermissionGranted(): Boolean = false
            override suspend fun checkSshdReachable(host: String, port: Int, timeoutMs: Int): Boolean = false
        }

        val client = TermuxRunCommandClientImpl(mockContext, detector)
        val result = client.executeCommand(TermuxCommandRequest("nmap"))
        assertNotNull(result.errorMessage)
        assertTrue(result.errorMessage!!.contains("not installed"))
    }

    @Test
    fun testExecuteCommandWhenPermissionDenied() = runBlocking {
        val mockContext = mock(Context::class.java)
        val detector = object : TermuxEnvironmentDetector {
            override suspend fun detectEnvironment(host: String, port: Int): TermuxEnvironmentStatus =
                TermuxEnvironmentStatus(isInstalled = true, isRunCommandAvailable = true, isRunCommandPermissionGranted = false, isSshdReachable = false)
            override fun isTermuxInstalled(): Boolean = true
            override fun isRunCommandServiceAvailable(): Boolean = true
            override fun isRunCommandPermissionGranted(): Boolean = false
            override suspend fun checkSshdReachable(host: String, port: Int, timeoutMs: Int): Boolean = false
        }

        val client = TermuxRunCommandClientImpl(mockContext, detector)
        val result = client.executeCommand(TermuxCommandRequest("nmap"))
        assertNotNull(result.errorMessage)
        assertTrue(result.errorMessage!!.contains("permission is not granted"))
    }
}
