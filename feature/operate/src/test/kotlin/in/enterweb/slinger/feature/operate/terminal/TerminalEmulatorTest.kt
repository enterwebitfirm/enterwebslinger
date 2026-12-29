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

package `in`.enterweb.slinger.feature.operate.terminal

import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalEmulator
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TerminalEmulatorTest {

    private lateinit var emulator: TerminalEmulator

    @Before
    fun setUp() {
        emulator = TerminalEmulator(cols = 80, rows = 24)
    }

    @Test
    fun testPlainTextAppendAndNewline() {
        emulator.append("Hello Slinger!\r\nLine 2")
        val row0 = emulator.activeBuffer.getScreenRow(0)
        val row1 = emulator.activeBuffer.getScreenRow(1)

        assertEquals("Hello Slinger!", row0?.getTrimmedText())
        assertEquals("Line 2", row1?.getTrimmedText())
        assertEquals(6, emulator.cursorCol)
        assertEquals(1, emulator.cursorRow)
    }

    @Test
    fun testCursorRepositioningCsi() {
        // Move cursor to row 5, col 10 (1-based -> index 4, 9)
        emulator.append("\u001b[5;10H")
        assertEquals(4, emulator.cursorRow)
        assertEquals(9, emulator.cursorCol)
    }

    @Test
    fun testSgrColorsAndBold() {
        // Set red foreground (31), bold (1), and print "Alert"
        emulator.append("\u001b[1;31mAlert\u001b[0mNormal")
        val row = emulator.activeBuffer.getScreenRow(0)
        val alertStyle = row?.styles?.get(0) ?: 0L
        val normalStyle = row?.styles?.get(5) ?: 0L

        assertTrue(TerminalRow.isBold(alertStyle))
        assertEquals(1, TerminalRow.decodeFg(alertStyle)) // Red is ANSI 1

        assertFalse(TerminalRow.isBold(normalStyle))
        assertEquals(TerminalColors.COLOR_INDEX_DEFAULT_FG, TerminalRow.decodeFg(normalStyle))
    }

    @Test
    fun testExtended256ColorSgr() {
        // Foreground 256-color index 196 (bright red), Background 256-color index 21 (deep blue)
        emulator.append("\u001b[38;5;196;48;5;21mNOC\u001b[0m")
        val row = emulator.activeBuffer.getScreenRow(0)
        val style = row?.styles?.get(0) ?: 0L

        assertEquals(196, TerminalRow.decodeFg(style))
        assertEquals(21, TerminalRow.decodeBg(style))
    }

    @Test
    fun testAlternateScreenBuffer() {
        emulator.append("Primary Buffer Data")
        assertEquals("Primary Buffer Data", emulator.activeBuffer.getScreenRow(0)?.getTrimmedText())

        // Switch to alternate buffer (like vim / top / tmux)
        emulator.append("\u001b[?1049h")
        assertTrue(emulator.isAltBuffer)
        emulator.append("Vim Interface")
        assertEquals("Vim Interface", emulator.activeBuffer.getScreenRow(0)?.getTrimmedText())

        // Exit alternate buffer
        emulator.append("\u001b[?1049l")
        assertFalse(emulator.isAltBuffer)
        assertEquals("Primary Buffer Data", emulator.activeBuffer.getScreenRow(0)?.getTrimmedText())
    }

    @Test
    fun testDeviceStatusReportCpr() {
        var responseReceived = ""
        emulator.client = object : TerminalEmulator.TerminalClient {
            override fun sendResponse(data: String) {
                responseReceived = data
            }
        }

        // Set cursor to row 10, col 20 (1-based) and query status
        emulator.append("\u001b[10;20H\u001b[6n")
        assertEquals("\u001b[10;20R", responseReceived)
    }

    @Test
    fun testEraseDisplay() {
        emulator.append("Line 1\r\nLine 2\r\nLine 3")
        // Clear entire screen (CSI 2J)
        emulator.append("\u001b[2J")
        val row0 = emulator.activeBuffer.getScreenRow(0)
        assertEquals("", row0?.getTrimmedText())
    }
}
