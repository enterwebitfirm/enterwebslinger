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

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.network.TermuxCommandRequest
import `in`.enterweb.slinger.core.network.TermuxCommandResult
import `in`.enterweb.slinger.core.network.TermuxEnvironmentDetector
import `in`.enterweb.slinger.core.network.TermuxEnvironmentStatus
import `in`.enterweb.slinger.core.network.TermuxRunCommandClient
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.operate.data.OperateRepository
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class TermuxConnectionMode {
    SSH_LOCAL,
    RUN_COMMAND_INTENT
}

data class TermuxBridgeUiState(
    val environmentStatus: TermuxEnvironmentStatus = TermuxEnvironmentStatus(
        isInstalled = false,
        isRunCommandAvailable = false,
        isRunCommandPermissionGranted = false,
        isSshdReachable = false
    ),
    val isDetecting: Boolean = false,
    val selectedMode: TermuxConnectionMode = TermuxConnectionMode.SSH_LOCAL,
    // Mode A: SSH Localhost
    val isSshConnecting: Boolean = false,
    val isSshConnected: Boolean = false,
    val sshHost: String = "127.0.0.1",
    val sshPort: Int = 8022,
    val sshUser: String = "termux",
    val activeSession: TerminalSession? = null,
    // Mode B: RUN_COMMAND Intent
    val commandPath: String = "/data/data/com.termux/files/usr/bin/nmap",
    val commandArgs: String = "-sV 127.0.0.1",
    val workDir: String = "/data/data/com.termux/files/home",
    val runInBackground: Boolean = true,
    val isExecutingCommand: Boolean = false,
    val lastCommandResult: TermuxCommandResult? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class TermuxBridgeViewModel @Inject constructor(
    private val environmentDetector: TermuxEnvironmentDetector,
    private val runCommandClient: TermuxRunCommandClient,
    private val operateRepository: OperateRepository,
    private val activeSessionRegistry: ActiveSessionRegistry
) : ViewModel() {

    private val _uiState = MutableStateFlow(TermuxBridgeUiState())
    val uiState: StateFlow<TermuxBridgeUiState> = _uiState.asStateFlow()

    init {
        refreshEnvironment()
    }

    fun refreshEnvironment() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDetecting = true, statusMessage = "Detecting Termux environment...")
            val status = environmentDetector.detectEnvironment(
                host = _uiState.value.sshHost,
                port = _uiState.value.sshPort
            )
            _uiState.value = _uiState.value.copy(
                environmentStatus = status,
                isDetecting = false,
                statusMessage = if (!status.isInstalled) {
                    "Termux app not detected. Install Termux to enable local Linux tools."
                } else if (status.isSshdReachable) {
                    "Termux SSHD active on ${_uiState.value.sshHost}:${_uiState.value.sshPort}"
                } else {
                    "Termux detected. Start SSH daemon (sshd) for Mode A or grant RUN_COMMAND for Mode B."
                }
            )
        }
    }

    fun selectMode(mode: TermuxConnectionMode) {
        _uiState.value = _uiState.value.copy(selectedMode = mode)
    }

    fun setSshCredentials(host: String, port: Int, user: String) {
        _uiState.value = _uiState.value.copy(sshHost = host, sshPort = port, sshUser = user)
    }

    fun connectTermuxSsh(password: String? = null, isDarkTheme: Boolean = true) {
        if (_uiState.value.isSshConnecting) return
        val errorHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                throwable, protocol = "SSH", operation = "Termux SSH connect"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TermuxBridge", mapped)
            _uiState.value = _uiState.value.copy(
                isSshConnecting = false,
                isSshConnected = false,
                statusMessage = "${mapped.userMessage} [${mapped.code}]"
            )
        }

        viewModelScope.launch(errorHandler) {
            val currentHost = _uiState.value.sshHost
            val currentPort = _uiState.value.sshPort
            val currentUser = _uiState.value.sshUser.ifBlank { "termux" }

            _uiState.value = _uiState.value.copy(
                isSshConnecting = true,
                statusMessage = "Connecting to Termux SSH on $currentHost:$currentPort as $currentUser..."
            )
            try {
                val session = operateRepository.openSshTerminalSession(
                    host = currentHost,
                    port = currentPort,
                    username = currentUser,
                    password = password,
                    termType = "xterm-256color",
                    isDarkTheme = isDarkTheme,
                    isTermux = true
                )
                session.onSessionError = { err ->
                    _uiState.value = _uiState.value.copy(
                        isSshConnected = false,
                        activeSession = null,
                        statusMessage = "Session error [${err.code}]: ${err.userMessage}"
                    )
                }
                session.onSessionClosed = {
                    _uiState.value = _uiState.value.copy(isSshConnected = false, activeSession = null)
                }
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                    "OPERATE", "TermuxBridge", "Connected SSH session to $currentHost:$currentPort", "SSH"
                )
                _uiState.value = _uiState.value.copy(
                    isSshConnecting = false,
                    isSshConnected = true,
                    activeSession = session,
                    statusMessage = "Termux SSH session active as $currentUser@$currentHost:$currentPort"
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    e, protocol = "SSH", operation = "Termux SSH connect $currentHost:$currentPort"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TermuxBridge", mapped)
                _uiState.value = _uiState.value.copy(
                    isSshConnecting = false,
                    isSshConnected = false,
                    statusMessage = "${mapped.userMessage} [${mapped.code}]"
                )
            }
        }
    }

    fun disconnectTermuxSsh() {
        _uiState.value.activeSession?.close()
        _uiState.value = _uiState.value.copy(isSshConnected = false, activeSession = null, statusMessage = "Termux SSH disconnected.")
    }

    override fun onCleared() {
        _uiState.value.activeSession?.close()
        super.onCleared()
    }

    fun sendPresetCommand(command: String) {
        val session = _uiState.value.activeSession
        if (session != null) {
            session.write("$command\r")
        }
    }

    fun updateCommandForm(path: String, args: String, dir: String, inBackground: Boolean) {
        _uiState.value = _uiState.value.copy(
            commandPath = path,
            commandArgs = args,
            workDir = dir,
            runInBackground = inBackground
        )
    }

    fun executeRunCommand() {
        if (_uiState.value.isExecutingCommand) return
        viewModelScope.launch {
            val currentState = _uiState.value
            _uiState.value = currentState.copy(isExecutingCommand = true, statusMessage = "Dispatching RUN_COMMAND to Termux...")

            val argList = if (currentState.commandArgs.isNotBlank()) {
                currentState.commandArgs.trim().split(Regex("\\s+")).toTypedArray()
            } else {
                emptyArray()
            }

            val request = TermuxCommandRequest(
                executablePath = currentState.commandPath.trim(),
                arguments = argList,
                workDir = currentState.workDir.ifBlank { null },
                inBackground = currentState.runInBackground
            )

            val result = runCommandClient.executeCommand(request)
            _uiState.value = _uiState.value.copy(
                isExecutingCommand = false,
                lastCommandResult = result,
                statusMessage = if (result.errorMessage != null) {
                    "Error: ${result.errorMessage}"
                } else {
                    "Completed with exit code ${result.exitCode} in ${result.executionTimeMs}ms"
                }
            )
        }
    }
}
