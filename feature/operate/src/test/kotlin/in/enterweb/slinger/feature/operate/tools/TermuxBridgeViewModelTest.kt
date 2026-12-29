/*
 * Copyright (C) 2026 Enterweb & The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package `in`.enterweb.slinger.feature.operate.tools

import android.app.PendingIntent
import android.content.Intent
import `in`.enterweb.slinger.core.network.TermuxCommandRequest
import `in`.enterweb.slinger.core.network.TermuxCommandResult
import `in`.enterweb.slinger.core.network.TermuxEnvironmentDetector
import `in`.enterweb.slinger.core.network.TermuxEnvironmentStatus
import `in`.enterweb.slinger.core.network.TermuxRunCommandClient
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.operate.data.OperateRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock

@OptIn(ExperimentalCoroutinesApi::class)
class TermuxBridgeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val mockRepo = mock(OperateRepository::class.java)

    private val fakeRegistry = object : ActiveSessionRegistry {
        override val activeSessions: StateFlow<List<ActiveSession>> = MutableStateFlow(emptyList())
        override fun registerSession(session: ActiveSession) {}
        override fun unregisterSession(sessionId: String) {}
        override fun getSession(sessionId: String): ActiveSession? = null
    }

    private val fakeDetector = object : TermuxEnvironmentDetector {
        var isInstalled = true
        var isRunCmdAvail = true
        var isRunCmdPerm = true
        var isSshdUp = true

        override suspend fun detectEnvironment(host: String, port: Int): TermuxEnvironmentStatus {
            return TermuxEnvironmentStatus(
                isInstalled = isInstalled,
                isRunCommandAvailable = isRunCmdAvail,
                isRunCommandPermissionGranted = isRunCmdPerm,
                isSshdReachable = isSshdUp,
                packageVersionName = "0.118.0"
            )
        }
        override fun isTermuxInstalled(): Boolean = isInstalled
        override fun isRunCommandServiceAvailable(): Boolean = isRunCmdAvail
        override fun isRunCommandPermissionGranted(): Boolean = isRunCmdPerm
        override suspend fun checkSshdReachable(host: String, port: Int, timeoutMs: Int): Boolean = isSshdUp
    }

    private val fakeRunCommandClient = object : TermuxRunCommandClient {
        override fun buildRunCommandIntent(request: TermuxCommandRequest, resultPendingIntent: PendingIntent?): Intent {
            return Intent("com.termux.RUN_COMMAND")
        }

        override suspend fun executeCommand(request: TermuxCommandRequest, timeoutMs: Long): TermuxCommandResult {
            return TermuxCommandResult(
                stdout = "Nmap scan report for 127.0.0.1\nHost is up.",
                stderr = "",
                exitCode = 0,
                executionTimeMs = 120L
            )
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialEnvironmentDetection() = runTest(testDispatcher) {
        val viewModel = TermuxBridgeViewModel(
            environmentDetector = fakeDetector,
            runCommandClient = fakeRunCommandClient,
            operateRepository = mockRepo,
            activeSessionRegistry = fakeRegistry
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.environmentStatus.isInstalled)
        assertTrue(state.environmentStatus.isSshdReachable)
        assertEquals("0.118.0", state.environmentStatus.packageVersionName)
    }

    @Test
    fun testModeSelection() = runTest(testDispatcher) {
        val viewModel = TermuxBridgeViewModel(
            environmentDetector = fakeDetector,
            runCommandClient = fakeRunCommandClient,
            operateRepository = mockRepo,
            activeSessionRegistry = fakeRegistry
        )
        advanceUntilIdle()

        assertEquals(TermuxConnectionMode.SSH_LOCAL, viewModel.uiState.value.selectedMode)
        viewModel.selectMode(TermuxConnectionMode.RUN_COMMAND_INTENT)
        assertEquals(TermuxConnectionMode.RUN_COMMAND_INTENT, viewModel.uiState.value.selectedMode)
    }

    @Test
    fun testExecuteRunCommandSuccess() = runTest(testDispatcher) {
        val viewModel = TermuxBridgeViewModel(
            environmentDetector = fakeDetector,
            runCommandClient = fakeRunCommandClient,
            operateRepository = mockRepo,
            activeSessionRegistry = fakeRegistry
        )
        advanceUntilIdle()

        viewModel.updateCommandForm("nmap", "-sV 127.0.0.1", "/data/data/com.termux/files/home", true)
        viewModel.executeRunCommand()
        advanceUntilIdle()

        val result = viewModel.uiState.value.lastCommandResult
        assertNotNull(result)
        assertEquals(0, result?.exitCode)
        assertTrue(result?.stdout?.contains("Nmap scan report") == true)
    }
}
