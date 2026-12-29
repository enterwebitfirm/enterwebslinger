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

package `in`.enterweb.slinger.feature.operate.terminal.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession
import `in`.enterweb.slinger.feature.operate.terminal.view.TerminalView

/**
 * Jetpack Compose wrapper for TerminalView.
 * Provides theme-aware styling (NOC Dark / Daylight White), pinch-to-zoom font scaling,
 * text selection copy, and an interactive extra-key bar (Ctrl, Alt, Esc, Tab, arrows, |, /, -).
 */
@Composable
fun SlingerTerminalView(
    session: TerminalSession?,
    modifier: Modifier = Modifier,
    onCopyText: ((String) -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    var terminalViewRef by remember { mutableStateOf<TerminalView?>(null) }
    var currentFontSize by remember { mutableFloatStateOf(12f) }
    var isCtrlActive by remember { mutableStateOf(false) }
    var isAltActive by remember { mutableStateOf(false) }

    LaunchedEffect(colors.isDark, session) {
        session?.emulator?.colors?.updateTheme(colors.isDark)
        terminalViewRef?.invalidate()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Extra-Key Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlass)
                .padding(vertical = 4.dp, horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Modifiers: CTRL & ALT
            KeyButton(
                label = "CTRL",
                isActive = isCtrlActive,
                colors = colors,
                onClick = { isCtrlActive = !isCtrlActive }
            )
            KeyButton(
                label = "ALT",
                isActive = isAltActive,
                colors = colors,
                onClick = { isAltActive = !isAltActive }
            )

            // Direct Key Escapes
            KeyButton(label = "ESC", isActive = false, colors = colors, onClick = {
                session?.write("\u001b")
                isCtrlActive = false
                isAltActive = false
            })
            KeyButton(label = "TAB", isActive = false, colors = colors, onClick = {
                session?.write("\t")
            })

            // Navigation Arrows
            KeyButton(label = "↑", isActive = false, colors = colors, onClick = { session?.write("\u001b[A") })
            KeyButton(label = "↓", isActive = false, colors = colors, onClick = { session?.write("\u001b[B") })
            KeyButton(label = "←", isActive = false, colors = colors, onClick = { session?.write("\u001b[D") })
            KeyButton(label = "→", isActive = false, colors = colors, onClick = { session?.write("\u001b[C") })

            // UNIX Pipe, Slashes and Symbols
            KeyButton(label = "|", isActive = false, colors = colors, onClick = { session?.write("|") })
            KeyButton(label = "/", isActive = false, colors = colors, onClick = { session?.write("/") })
            KeyButton(label = "-", isActive = false, colors = colors, onClick = { session?.write("-") })
            KeyButton(label = "~", isActive = false, colors = colors, onClick = { session?.write("~") })

            // Fast Shortcuts: Ctrl+C, Ctrl+Z, Ctrl+D
            KeyButton(label = "^C", isActive = false, colors = colors, onClick = { session?.write(byteArrayOf(0x03)) })
            KeyButton(label = "^Z", isActive = false, colors = colors, onClick = { session?.write(byteArrayOf(0x1A)) })
            KeyButton(label = "^D", isActive = false, colors = colors, onClick = { session?.write(byteArrayOf(0x04)) })

            Spacer(modifier = Modifier.width(4.dp))

            // Font Scaling Buttons
            IconButton(
                onClick = {
                    currentFontSize = (currentFontSize - 1f).coerceAtLeast(8f)
                    terminalViewRef?.fontSizeSp = currentFontSize
                },
                modifier = Modifier.height(28.dp).width(28.dp)
            ) {
                Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = colors.accentCyan)
            }
            IconButton(
                onClick = {
                    currentFontSize = (currentFontSize + 1f).coerceAtMost(28f)
                    terminalViewRef?.fontSizeSp = currentFontSize
                },
                modifier = Modifier.height(28.dp).width(28.dp)
            ) {
                Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = colors.accentCyan)
            }

            // Copy Selection Button
            IconButton(
                onClick = {
                    val copied = terminalViewRef?.copySelectionToClipboard()
                    if (!copied.isNullOrBlank()) {
                        onCopyText?.invoke(copied)
                    }
                },
                modifier = Modifier.height(28.dp).width(28.dp)
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy Selection", tint = colors.accentCyan)
            }
        }

        // Terminal Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    TerminalView(ctx).apply {
                        this.session = session
                        this.fontSizeSp = currentFontSize
                        terminalViewRef = this
                    }
                },
                update = { view ->
                    if (view.session != session) {
                        view.session = session
                    }
                    view.fontSizeSp = currentFontSize
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    isActive: Boolean,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .background(
                if (isActive) colors.accentCyan else colors.surfaceGlassElevated,
                RoundedCornerShape(4.dp)
            )
            .border(
                1.dp,
                if (isActive) colors.accentCyan else colors.borderHairline,
                RoundedCornerShape(4.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (isActive) colors.surfaceGlass else colors.accentCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
