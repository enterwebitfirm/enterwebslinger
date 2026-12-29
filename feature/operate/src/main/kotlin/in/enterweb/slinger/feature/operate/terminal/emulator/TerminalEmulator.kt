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

/**
 * High-performance, license-safe VT100 / ANSI / xterm-256color terminal emulator engine.
 * Supports alternate screen buffer (for vim, top, htop, tmux), SGR 256-color styling,
 * margins, cursor positioning, and full interactive terminal semantics.
 */
class TerminalEmulator(
    var cols: Int = 80,
    var rows: Int = 24,
    val colors: TerminalColors = TerminalColors(isDarkTheme = true)
) {

    interface TerminalClient {
        fun onTitleChanged(newTitle: String) {}
        fun onBell() {}
        fun onScreenUpdated() {}
        fun sendResponse(data: String) {}
    }

    var client: TerminalClient? = null

    val primaryBuffer = TerminalBuffer(cols, rows)
    val altBuffer = TerminalBuffer(cols, rows, maxScrollback = 0)
    var isAltBuffer = false
    val activeBuffer: TerminalBuffer
        get() = if (isAltBuffer) altBuffer else primaryBuffer

    var cursorCol = 0
    var cursorRow = 0
    var isCursorVisible = true
    var title: String = "Terminal"

    // Margins
    var topMargin = 0
    var bottomMargin = rows - 1

    // Current Style Attributes
    private var currentFg = TerminalColors.COLOR_INDEX_DEFAULT_FG
    private var currentBg = TerminalColors.COLOR_INDEX_DEFAULT_BG
    private var isBold = false
    private var isItalic = false
    private var isUnderline = false
    private var isInverse = false

    private val currentStyle: Long
        get() = TerminalRow.encodeStyle(currentFg, currentBg, isBold, isItalic, isUnderline, isInverse)

    // Parser State Machine
    private enum class State {
        GROUND,
        ESCAPE,
        CSI_ENTRY,
        CSI_PARAM,
        OSC_STRING
    }

    private var state = State.GROUND
    private val csiParams = StringBuilder()
    private val oscBuffer = StringBuilder()
    private var isPrivateMode = false

    fun reset() {
        primaryBuffer.clear()
        altBuffer.clear()
        isAltBuffer = false
        cursorCol = 0
        cursorRow = 0
        topMargin = 0
        bottomMargin = rows - 1
        resetStyle()
        state = State.GROUND
        client?.onScreenUpdated()
    }

    private fun resetStyle() {
        currentFg = TerminalColors.COLOR_INDEX_DEFAULT_FG
        currentBg = TerminalColors.COLOR_INDEX_DEFAULT_BG
        isBold = false
        isItalic = false
        isUnderline = false
        isInverse = false
    }

    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0) return
        cols = newCols
        rows = newRows
        primaryBuffer.resize(newCols, newRows)
        altBuffer.resize(newCols, newRows)
        topMargin = 0
        bottomMargin = rows - 1
        cursorCol = cursorCol.coerceIn(0, cols - 1)
        cursorRow = cursorRow.coerceIn(0, rows - 1)
        client?.onScreenUpdated()
    }

    fun append(data: CharArray, offset: Int, length: Int) {
        for (i in offset until offset + length) {
            processChar(data[i])
        }
        client?.onScreenUpdated()
    }

    fun append(text: String) {
        val chars = text.toCharArray()
        append(chars, 0, chars.size)
    }

    private fun processChar(ch: Char) {
        when (state) {
            State.GROUND -> handleGround(ch)
            State.ESCAPE -> handleEscape(ch)
            State.CSI_ENTRY, State.CSI_PARAM -> handleCsi(ch)
            State.OSC_STRING -> handleOsc(ch)
        }
    }

    private fun handleGround(ch: Char) {
        when (ch) {
            '\u001b' -> {
                state = State.ESCAPE
            }
            '\n' -> {
                lineFeed()
            }
            '\r' -> {
                cursorCol = 0
            }
            '\b' -> {
                if (cursorCol > 0) cursorCol--
            }
            '\t' -> {
                cursorCol = ((cursorCol / 8) + 1) * 8
                if (cursorCol >= cols) {
                    cursorCol = 0
                    lineFeed()
                }
            }
            '\u0007' -> { // BEL
                client?.onBell()
            }
            else -> {
                if (ch >= ' ') {
                    if (cursorCol >= cols) {
                        cursorCol = 0
                        lineFeed()
                    }
                    val row = activeBuffer.getScreenRow(cursorRow)
                    row?.setChar(cursorCol, ch, currentStyle)
                    cursorCol++
                }
            }
        }
    }

    private fun handleEscape(ch: Char) {
        when (ch) {
            '[' -> {
                state = State.CSI_ENTRY
                csiParams.clear()
                isPrivateMode = false
            }
            ']' -> {
                state = State.OSC_STRING
                oscBuffer.clear()
            }
            'M' -> { // Reverse index (scroll down if at top)
                if (cursorRow <= topMargin) {
                    activeBuffer.scrollDown(topMargin, bottomMargin)
                } else {
                    cursorRow--
                }
                state = State.GROUND
            }
            'c' -> { // Reset terminal
                reset()
                state = State.GROUND
            }
            else -> {
                state = State.GROUND
            }
        }
    }

    private fun handleCsi(ch: Char) {
        if (state == State.CSI_ENTRY) {
            if (ch == '?') {
                isPrivateMode = true
                state = State.CSI_PARAM
                return
            }
            state = State.CSI_PARAM
        }

        if (ch in '0'..'9' || ch == ';' || ch == '?') {
            csiParams.append(ch)
            return
        }

        // Final CSI Command Character
        executeCsi(ch)
        state = State.GROUND
    }

    private fun executeCsi(cmd: Char) {
        val params = parseParams(csiParams.toString())

        if (isPrivateMode) {
            when (cmd) {
                'h' -> setPrivateMode(params, true)
                'l' -> setPrivateMode(params, false)
            }
            return
        }

        when (cmd) {
            'A' -> { // Cursor Up
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                cursorRow = (cursorRow - n).coerceAtLeast(topMargin)
            }
            'B' -> { // Cursor Down
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                cursorRow = (cursorRow + n).coerceAtMost(bottomMargin)
            }
            'C' -> { // Cursor Forward
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                cursorCol = (cursorCol + n).coerceAtMost(cols - 1)
            }
            'D' -> { // Cursor Backward
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                cursorCol = (cursorCol - n).coerceAtLeast(0)
            }
            'H', 'f' -> { // Cursor Position (1-based)
                val r = params.getOrElse(0) { 1 } - 1
                val c = params.getOrElse(1) { 1 } - 1
                cursorRow = r.coerceIn(0, rows - 1)
                cursorCol = c.coerceIn(0, cols - 1)
            }
            'J' -> { // Erase in Display
                val mode = params.getOrElse(0) { 0 }
                eraseInDisplay(mode)
            }
            'K' -> { // Erase in Line
                val mode = params.getOrElse(0) { 0 }
                eraseInLine(mode)
            }
            'L' -> { // Insert lines
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                for (i in 0 until n) {
                    activeBuffer.scrollDown(cursorRow, bottomMargin)
                }
            }
            'M' -> { // Delete lines
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                for (i in 0 until n) {
                    activeBuffer.scrollUp(cursorRow, bottomMargin)
                }
            }
            'P' -> { // Delete characters
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                val row = activeBuffer.getScreenRow(cursorRow) ?: return
                for (col in cursorCol until cols) {
                    val src = col + n
                    if (src < cols) {
                        row.text[col] = row.text[src]
                        row.styles[col] = row.styles[src]
                    } else {
                        row.text[col] = ' '
                        row.styles[col] = currentStyle
                    }
                }
            }
            '@' -> { // Insert blank characters
                val n = params.getOrElse(0) { 1 }.coerceAtLeast(1)
                val row = activeBuffer.getScreenRow(cursorRow) ?: return
                for (col in cols - 1 downTo cursorCol + n) {
                    row.text[col] = row.text[col - n]
                    row.styles[col] = row.styles[col - n]
                }
                for (col in cursorCol until minOf(cols, cursorCol + n)) {
                    row.text[col] = ' '
                    row.styles[col] = currentStyle
                }
            }
            'm' -> { // SGR (Select Graphic Rendition)
                applySgr(params)
            }
            'r' -> { // Set Scrolling Region (margins)
                val top = params.getOrElse(0) { 1 } - 1
                val bot = params.getOrElse(1) { rows } - 1
                if (top in 0 until bot && bot < rows) {
                    topMargin = top
                    bottomMargin = bot
                    cursorRow = topMargin
                    cursorCol = 0
                }
            }
            'n' -> { // Device status report
                if (params.getOrElse(0) { 0 } == 6) {
                    // Send cursor position report CPR: ESC [ row ; col R (1-based)
                    client?.sendResponse("\u001b[${cursorRow + 1};${cursorCol + 1}R")
                }
            }
        }
    }

    private fun setPrivateMode(params: List<Int>, enable: Boolean) {
        for (p in params) {
            when (p) {
                25 -> isCursorVisible = enable
                47, 1049 -> { // Alternate screen buffer
                    if (enable && !isAltBuffer) {
                        isAltBuffer = true
                        altBuffer.clear()
                        cursorRow = 0
                        cursorCol = 0
                    } else if (!enable && isAltBuffer) {
                        isAltBuffer = false
                        cursorRow = 0
                        cursorCol = 0
                    }
                }
            }
        }
    }

    private fun eraseInDisplay(mode: Int) {
        when (mode) {
            0 -> { // Cursor to end of screen
                eraseInLine(0)
                for (r in cursorRow + 1 until rows) {
                    activeBuffer.getScreenRow(r)?.clear(currentStyle)
                }
            }
            1 -> { // Start of screen to cursor
                for (r in 0 until cursorRow) {
                    activeBuffer.getScreenRow(r)?.clear(currentStyle)
                }
                eraseInLine(1)
            }
            2, 3 -> { // Complete screen
                for (r in 0 until rows) {
                    activeBuffer.getScreenRow(r)?.clear(currentStyle)
                }
                if (mode == 3) {
                    activeBuffer.scrollback.clear()
                }
            }
        }
    }

    private fun eraseInLine(mode: Int) {
        val row = activeBuffer.getScreenRow(cursorRow) ?: return
        when (mode) {
            0 -> { // Cursor to end of line
                for (c in cursorCol until cols) {
                    row.text[c] = ' '
                    row.styles[c] = currentStyle
                }
            }
            1 -> { // Start of line to cursor
                for (c in 0..cursorCol.coerceAtMost(cols - 1)) {
                    row.text[c] = ' '
                    row.styles[c] = currentStyle
                }
            }
            2 -> { // Entire line
                row.clear(currentStyle)
            }
        }
    }

    private fun applySgr(params: List<Int>) {
        if (params.isEmpty()) {
            resetStyle()
            return
        }

        var i = 0
        while (i < params.size) {
            when (val code = params[i]) {
                0 -> resetStyle()
                1 -> isBold = true
                3 -> isItalic = true
                4 -> isUnderline = true
                7 -> isInverse = true
                22 -> isBold = false
                23 -> isItalic = false
                24 -> isUnderline = false
                27 -> isInverse = false
                in 30..37 -> currentFg = code - 30
                38 -> { // Extended foreground color (256 color)
                    if (i + 2 < params.size && params[i + 1] == 5) {
                        currentFg = params[i + 2].coerceIn(0, 255)
                        i += 2
                    }
                }
                39 -> currentFg = TerminalColors.COLOR_INDEX_DEFAULT_FG
                in 40..47 -> currentBg = code - 40
                48 -> { // Extended background color (256 color)
                    if (i + 2 < params.size && params[i + 1] == 5) {
                        currentBg = params[i + 2].coerceIn(0, 255)
                        i += 2
                    }
                }
                49 -> currentBg = TerminalColors.COLOR_INDEX_DEFAULT_BG
                in 90..97 -> currentFg = code - 90 + 8
                in 100..107 -> currentBg = code - 100 + 8
            }
            i++
        }
    }

    private fun handleOsc(ch: Char) {
        if (ch == '\u0007' || ch == '\u001b') {
            parseOsc(oscBuffer.toString())
            state = State.GROUND
        } else {
            oscBuffer.append(ch)
        }
    }

    private fun parseOsc(osc: String) {
        if (osc.startsWith("0;") || osc.startsWith("2;")) {
            val newTitle = osc.substring(2)
            title = newTitle
            client?.onTitleChanged(newTitle)
        }
    }

    private fun lineFeed() {
        if (cursorRow == bottomMargin) {
            activeBuffer.scrollUp(topMargin, bottomMargin)
        } else if (cursorRow < rows - 1) {
            cursorRow++
        }
    }

    private fun parseParams(raw: String): List<Int> {
        if (raw.isBlank()) return emptyList()
        return raw.split(";").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
    }
}
