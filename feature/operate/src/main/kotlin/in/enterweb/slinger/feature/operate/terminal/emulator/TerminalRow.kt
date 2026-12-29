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
 * Represents a single line in the terminal grid or scrollback buffer with character data and style attributes.
 */
class TerminalRow(var cols: Int) {

    companion object {
        const val STYLE_BOLD = 1L shl 20
        const val STYLE_ITALIC = 1L shl 21
        const val STYLE_UNDERLINE = 1L shl 22
        const val STYLE_INVERSE = 1L shl 23

        fun encodeStyle(fg: Int, bg: Int, bold: Boolean, italic: Boolean, underline: Boolean, inverse: Boolean): Long {
            var s = ((fg and 0x3FF).toLong()) or (((bg and 0x3FF).toLong()) shl 10)
            if (bold) s = s or STYLE_BOLD
            if (italic) s = s or STYLE_ITALIC
            if (underline) s = s or STYLE_UNDERLINE
            if (inverse) s = s or STYLE_INVERSE
            return s
        }

        fun decodeFg(style: Long): Int = (style and 0x3FF).toInt()
        fun decodeBg(style: Long): Int = ((style shr 10) and 0x3FF).toInt()
        fun isBold(style: Long): Boolean = (style and STYLE_BOLD) != 0L
        fun isItalic(style: Long): Boolean = (style and STYLE_ITALIC) != 0L
        fun isUnderline(style: Long): Boolean = (style and STYLE_UNDERLINE) != 0L
        fun isInverse(style: Long): Boolean = (style and STYLE_INVERSE) != 0L
    }

    var text = CharArray(cols) { ' ' }
    var styles = LongArray(cols) { encodeStyle(TerminalColors.COLOR_INDEX_DEFAULT_FG, TerminalColors.COLOR_INDEX_DEFAULT_BG, false, false, false, false) }

    fun clear(defaultStyle: Long) {
        text.fill(' ')
        styles.fill(defaultStyle)
    }

    fun setChar(col: Int, char: Char, style: Long) {
        if (col in 0 until cols) {
            text[col] = char
            styles[col] = style
        }
    }

    fun resize(newCols: Int, defaultStyle: Long) {
        if (newCols == cols) return
        val newText = CharArray(newCols) { ' ' }
        val newStyles = LongArray(newCols) { defaultStyle }
        val copyLen = minOf(cols, newCols)
        System.arraycopy(text, 0, newText, 0, copyLen)
        System.arraycopy(styles, 0, newStyles, 0, copyLen)
        text = newText
        styles = newStyles
        cols = newCols
    }

    fun copyFrom(other: TerminalRow) {
        val copyLen = minOf(cols, other.cols)
        System.arraycopy(other.text, 0, text, 0, copyLen)
        System.arraycopy(other.styles, 0, styles, 0, copyLen)
    }

    fun getTrimmedText(): String {
        var lastChar = cols - 1
        while (lastChar >= 0 && text[lastChar] == ' ') {
            lastChar--
        }
        return if (lastChar >= 0) String(text, 0, lastChar + 1) else ""
    }
}
