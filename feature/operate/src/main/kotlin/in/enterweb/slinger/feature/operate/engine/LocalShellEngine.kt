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

package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Spawns an interactive Android Local Shell (/system/bin/sh) using ProcessBuilder,
 * connects I/O to a TerminalSession, and tracks lifetime in ActiveSessionRegistry.
 * 100% Play Store compliant and unrooted.
 */
@Singleton
class LocalShellEngine @Inject constructor(
    private val activeSessionRegistry: ActiveSessionRegistry
) {

    private val liveProcesses = ConcurrentHashMap<String, Process>()
    private val liveSessions = ConcurrentHashMap<String, TerminalSession>()

    suspend fun openLocalShell(
        shellPath: String = "/system/bin/sh",
        initialCols: Int = 80,
        initialRows: Int = 24,
        isDarkTheme: Boolean = true,
        scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
    ): TerminalSession = withContext(Dispatchers.IO) {
        val sessionId = "sh-${UUID.randomUUID().toString().take(8)}"
        val actualShell = if (File(shellPath).exists()) {
            shellPath
        } else if (System.getProperty("os.name")?.lowercase()?.contains("win") == true) {
            "cmd.exe"
        } else if (File("/bin/sh").exists()) {
            "/bin/sh"
        } else {
            shellPath
        }

        val pb = ProcessBuilder(actualShell)
        pb.redirectErrorStream(true)

        val env = pb.environment()
        env["TERM"] = "xterm-256color"
        env["PATH"] = "/system/bin:/system/xbin"
        val workingDir = File(actualShell).parentFile?.takeIf { it.exists() }
            ?: File(System.getProperty("user.dir") ?: ".")
        pb.directory(workingDir)

        val process = pb.start()
        liveProcesses[sessionId] = process

        val session = TerminalSession(
            inputStream = process.inputStream,
            outputStream = process.outputStream,
            initialCols = initialCols,
            initialRows = initialRows,
            colors = TerminalColors(isDarkTheme = isDarkTheme),
            scope = scope
        )

        session.onSessionClosed = {
            closeSession(sessionId)
        }

        liveSessions[sessionId] = session

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = sessionId,
                sessionType = SessionType.LocalShell(shellPath),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        session
    }

    fun closeSession(sessionId: String) {
        liveSessions.remove(sessionId)?.close()
        liveProcesses.remove(sessionId)?.let { proc ->
            try {
                proc.destroy()
            } catch (_: Exception) {}
        }
        activeSessionRegistry.unregisterSession(sessionId)
    }

    fun getSession(sessionId: String): TerminalSession? = liveSessions[sessionId]
}
