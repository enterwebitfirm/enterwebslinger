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

import java.util.LinkedList

/**
 * Circular terminal screen buffer supporting screen matrix + scrollback history.
 */
class TerminalBuffer(
    var cols: Int,
    var rows: Int,
    val maxScrollback: Int = 5000
) {

    var defaultStyle: Long = TerminalRow.encodeStyle(
        TerminalColors.COLOR_INDEX_DEFAULT_FG,
        TerminalColors.COLOR_INDEX_DEFAULT_BG,
        bold = false,
        italic = false,
        underline = false,
        inverse = false
    )

    val scrollback = LinkedList<TerminalRow>()
    var screen = Array(rows) { TerminalRow(cols) }

    fun clear() {
        scrollback.clear()
        for (r in screen) {
            r.clear(defaultStyle)
        }
    }

    fun scrollUp(topMargin: Int = 0, bottomMargin: Int = rows - 1) {
        if (topMargin == 0 && bottomMargin == rows - 1) {
            // Full screen scroll: store top line into scrollback
            val recycled = screen[0]
            val savedRow = TerminalRow(cols).apply { copyFrom(recycled) }
            scrollback.addLast(savedRow)
            while (scrollback.size > maxScrollback) {
                scrollback.removeFirst()
            }
            // Shift screen up
            for (i in 0 until rows - 1) {
                screen[i].copyFrom(screen[i + 1])
            }
            screen[rows - 1].clear(defaultStyle)
        } else {
            // Margin bounded scroll
            for (i in topMargin until bottomMargin) {
                screen[i].copyFrom(screen[i + 1])
            }
            screen[bottomMargin].clear(defaultStyle)
        }
    }

    fun scrollDown(topMargin: Int = 0, bottomMargin: Int = rows - 1) {
        for (i in bottomMargin downTo topMargin + 1) {
            screen[i].copyFrom(screen[i - 1])
        }
        screen[topMargin].clear(defaultStyle)
    }

    fun getScreenRow(row: Int): TerminalRow? {
        return if (row in 0 until screen.size) screen[row] else null
    }

    fun getTotalLines(): Int = scrollback.size + rows

    fun getRowAtGlobalIndex(index: Int): TerminalRow? {
        if (index < 0) return null
        if (index < scrollback.size) {
            return scrollback[index]
        }
        val screenIndex = index - scrollback.size
        return if (screenIndex in 0 until screen.size) screen[screenIndex] else null
    }

    fun resize(newCols: Int, newRows: Int) {
        if (newCols <= 0 || newRows <= 0) return
        if (newCols == cols && newRows == rows) return
        for (row in scrollback) {
            row.resize(newCols, defaultStyle)
        }
        for (row in screen) {
            row.resize(newCols, defaultStyle)
        }
        if (newRows != rows) {
            val newScreen = Array(newRows) { TerminalRow(newCols) }
            val copyRows = minOf(screen.size, newRows)
            for (i in 0 until copyRows) {
                newScreen[i].copyFrom(screen[i])
            }
            screen = newScreen
        }
        cols = newCols
        rows = newRows
    }

    fun getSelectedText(startRow: Int, startCol: Int, endRow: Int, endCol: Int): String {
        val sb = StringBuilder()
        val r1 = minOf(startRow, endRow)
        val r2 = maxOf(startRow, endRow)

        for (r in r1..r2) {
            val row = getRowAtGlobalIndex(r) ?: continue
            val c1 = if (r == r1) (if (startRow <= endRow) startCol else endCol).coerceIn(0, cols - 1) else 0
            val c2 = if (r == r2) (if (startRow <= endRow) endCol else startCol).coerceIn(0, cols - 1) else cols - 1
            if (c1 <= c2) {
                val lineChars = row.text.sliceArray(c1..c2)
                sb.append(String(lineChars).trimEnd())
            }
            if (r < r2) sb.append("\n")
        }
        return sb.toString()
    }
}
