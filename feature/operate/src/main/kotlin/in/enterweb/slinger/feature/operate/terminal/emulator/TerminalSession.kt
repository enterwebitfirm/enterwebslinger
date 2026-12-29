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

package `in`.enterweb.slinger.feature.operate.terminal.emulator

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharsetDecoder
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Encapsulates an active terminal session connecting an I/O transport (SSH, Telnet, Serial, or Local Shell)
 * to a TerminalEmulator instance with asynchronous UTF-8 stream processing.
 */
class TerminalSession(
    val inputStream: InputStream,
    val outputStream: OutputStream,
    initialCols: Int = 80,
    initialRows: Int = 24,
    val colors: TerminalColors = TerminalColors(isDarkTheme = true),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {

    val emulator = TerminalEmulator(initialCols, initialRows, colors)
    private var readJob: Job? = null
    var onSessionClosed: (() -> Unit)? = null
    var onSessionError: ((`in`.enterweb.slinger.core.security.errors.SlingerError) -> Unit)? = null

    init {
        startReading()
    }

    private fun startReading() {
        readJob = scope.launch(Dispatchers.IO) {
            val byteBuffer = ByteArray(4096)
            val bb = ByteBuffer.wrap(byteBuffer)
            val charArray = CharArray(4096)
            val cb = CharBuffer.wrap(charArray)
            val decoder: CharsetDecoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)

            try {
                while (isActive) {
                    val bytesRead = inputStream.read(byteBuffer)
                    if (bytesRead == -1) {
                        `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                            "OPERATE", "TerminalSession", "Remote stream reached EOF", "TERMINAL"
                        )
                        break
                    }
                    if (bytesRead > 0) {
                        bb.position(0)
                        bb.limit(bytesRead)
                        cb.clear()
                        decoder.decode(bb, cb, false)
                        val charsCount = cb.position()
                        if (charsCount > 0) {
                            emulator.append(charArray, 0, charsCount)
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    e, protocol = "TERMINAL", operation = "stream read"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TerminalSession", mapped)
                onSessionError?.invoke(mapped)
            } finally {
                onSessionClosed?.invoke()
            }
        }
    }

    fun write(text: String) {
        scope.launch(Dispatchers.IO) {
            try {
                outputStream.write(text.toByteArray(StandardCharsets.UTF_8))
                outputStream.flush()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    e, protocol = "TERMINAL", operation = "stream write (broken pipe?)"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TerminalSession", mapped)
                onSessionError?.invoke(mapped)
            }
        }
    }

    fun write(bytes: ByteArray) {
        scope.launch(Dispatchers.IO) {
            try {
                outputStream.write(bytes)
                outputStream.flush()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    e, protocol = "TERMINAL", operation = "binary write"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TerminalSession", mapped)
                onSessionError?.invoke(mapped)
            }
        }
    }

    fun resize(cols: Int, rows: Int) {
        emulator.resize(cols, rows)
    }

    fun close() {
        readJob?.cancel()
        try { inputStream.close() } catch (_: Exception) {}
        try { outputStream.close() } catch (_: Exception) {}
    }
}
