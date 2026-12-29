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
 * 256-color palette for terminal emulation with NOC Dark and Daylight White adaptations.
 * Preserves Apache 2.0 compliance and full xterm-256color standards.
 */
class TerminalColors(isDarkTheme: Boolean = true) {

    // Default color indices
    companion object {
        const val COLOR_INDEX_DEFAULT_FG = 256
        const val COLOR_INDEX_DEFAULT_BG = 257
        const val COLOR_INDEX_CURSOR = 258
        const val TOTAL_COLORS = 259

        // Standard 16 ANSI colors
        private val STANDARD_COLORS_DARK = intArrayOf(
            0xFF000000.toInt(), // 0: Black
            0xFFEF4444.toInt(), // 1: Red (NOC Alert)
            0xFF10B981.toInt(), // 2: Green (NOC Healthy)
            0xFFF59E0B.toInt(), // 3: Yellow (NOC Amber)
            0xFF3B82F6.toInt(), // 4: Blue
            0xFF8B5CF6.toInt(), // 5: Magenta
            0xFF00E5FF.toInt(), // 6: Cyan (NOC Telemetry)
            0xFFE2E8F0.toInt(), // 7: Light Gray
            0xFF475569.toInt(), // 8: Dark Gray
            0xFFF87171.toInt(), // 9: Bright Red
            0xFF34D399.toInt(), // 10: Bright Green
            0xFFFBBF24.toInt(), // 11: Bright Yellow
            0xFF60A5FA.toInt(), // 12: Bright Blue
            0xFFA78BFA.toInt(), // 13: Bright Magenta
            0xFF67E8F9.toInt(), // 14: Bright Cyan
            0xFFFFFFFF.toInt(), // 15: White
        )

        private val STANDARD_COLORS_LIGHT = intArrayOf(
            0xFF0F172A.toInt(), // 0: Dark Charcoal
            0xFFDC2626.toInt(), // 1: Red
            0xFF059669.toInt(), // 2: Green
            0xFFD97706.toInt(), // 3: Amber
            0xFF2563EB.toInt(), // 4: Blue
            0xFF7C3AED.toInt(), // 5: Magenta
            0xFF0891B2.toInt(), // 6: Cyan
            0xFF475569.toInt(), // 7: Slate
            0xFF94A3B8.toInt(), // 8: Gray
            0xFFEF4444.toInt(), // 9: Bright Red
            0xFF10B981.toInt(), // 10: Bright Green
            0xFFF59E0B.toInt(), // 11: Bright Yellow
            0xFF3B82F6.toInt(), // 12: Bright Blue
            0xFF8B5CF6.toInt(), // 13: Bright Magenta
            0xFF06B6D4.toInt(), // 14: Bright Cyan
            0xFF020617.toInt(), // 15: Black
        )
    }

    val palette = IntArray(TOTAL_COLORS)

    init {
        updateTheme(isDarkTheme)
    }

    fun updateTheme(isDarkTheme: Boolean) {
        val baseColors = if (isDarkTheme) STANDARD_COLORS_DARK else STANDARD_COLORS_LIGHT
        System.arraycopy(baseColors, 0, palette, 0, 16)

        // 6x6x6 color cube (indices 16 to 231)
        val colorSteps = intArrayOf(0x00, 0x5F, 0x87, 0xAF, 0xD7, 0xFF)
        var index = 16
        for (r in 0 until 6) {
            for (g in 0 until 6) {
                for (b in 0 until 6) {
                    palette[index++] = (0xFF shl 24) or
                        (colorSteps[r] shl 16) or
                        (colorSteps[g] shl 8) or
                        colorSteps[b]
                }
            }
        }

        // 24 grayscale steps (indices 232 to 255)
        for (i in 0 until 24) {
            val gray = 8 + i * 10
            palette[index++] = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
        }

        // Default foreground, background, and cursor
        if (isDarkTheme) {
            palette[COLOR_INDEX_DEFAULT_FG] = 0xFFF8FAFC.toInt() // Primary text
            palette[COLOR_INDEX_DEFAULT_BG] = 0xFF0B0F14.toInt() // NOC Dark base
            palette[COLOR_INDEX_CURSOR] = 0xFF00E5FF.toInt()     // Cyan cursor
        } else {
            palette[COLOR_INDEX_DEFAULT_FG] = 0xFF0F172A.toInt() // Dark text
            palette[COLOR_INDEX_DEFAULT_BG] = 0xFFF8FAFC.toInt() // Daylight white base
            palette[COLOR_INDEX_CURSOR] = 0xFF0284C7.toInt()     // Sky blue cursor
        }
    }

    fun getColor(colorIndex: Int): Int {
        return if (colorIndex in 0 until TOTAL_COLORS) {
            palette[colorIndex]
        } else {
            palette[COLOR_INDEX_DEFAULT_FG]
        }
    }
}
