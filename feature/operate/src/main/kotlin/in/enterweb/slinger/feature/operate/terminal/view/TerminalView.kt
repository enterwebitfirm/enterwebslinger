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

package `in`.enterweb.slinger.feature.operate.terminal.view

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalEmulator
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalRow
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession

/**
 * Hardware-accelerated terminal canvas view supporting xterm-256color rendering,
 * pinch-to-zoom scaling, touch scrollback, selection copy, and keyboard input.
 */
class TerminalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), TerminalEmulator.TerminalClient {

    private val mainHandler = Handler(Looper.getMainLooper())

    var session: TerminalSession? = null
        set(value) {
            field = value
            value?.emulator?.client = this
            updateDimensions()
            invalidate()
        }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
    }
    private val bgPaint = Paint()
    private val cursorPaint = Paint()
    private val selectionPaint = Paint().apply {
        color = 0x6600E5FF.toInt()
    }

    var fontSizeSp = 12f
        set(value) {
            field = value.coerceIn(8f, 28f)
            computeCharMetrics()
            updateDimensions()
            invalidate()
        }

    var charWidth = 0f
    var charHeight = 0f
    var charAscent = 0f

    // Scrollback Viewport
    var scrollOffset = 0 // 0 = at bottom (live screen)

    // Selection
    var isSelecting = false
    var selStartRow = 0
    var selStartCol = 0
    var selEndRow = 0
    var selEndCol = 0

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            fontSizeSp *= detector.scaleFactor
            return true
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            val emulator = session?.emulator ?: return false
            val buffer = emulator.activeBuffer
            val linesScrolled = (distanceY / charHeight).toInt()
            if (linesScrolled != 0) {
                val maxScroll = buffer.scrollback.size
                scrollOffset = (scrollOffset + linesScrolled).coerceIn(0, maxScroll)
                invalidate()
                return true
            }
            return false
        }

        override fun onLongPress(e: MotionEvent) {
            val emulator = session?.emulator ?: return
            val col = (e.x / charWidth).toInt().coerceIn(0, emulator.cols - 1)
            val globalRow = getGlobalRowAtY(e.y)
            isSelecting = true
            selStartRow = globalRow
            selStartCol = col
            selEndRow = globalRow
            selEndCol = col
            invalidate()
        }

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            performClick()
            if (isSelecting) {
                isSelecting = false
                invalidate()
            } else {
                requestFocus()
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(this@TerminalView, InputMethodManager.SHOW_IMPLICIT)
            }
            return true
        }
    })

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        computeCharMetrics()
    }

    private fun computeCharMetrics() {
        val density = context.resources.displayMetrics.scaledDensity
        textPaint.textSize = fontSizeSp * density
        val metrics = textPaint.fontMetrics
        charHeight = metrics.descent - metrics.ascent
        charAscent = -metrics.ascent
        charWidth = textPaint.measureText("W")
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateDimensions()
    }

    private fun updateDimensions() {
        if (width <= 0 || height <= 0 || charWidth <= 0 || charHeight <= 0) return
        val cols = (width / charWidth).toInt().coerceAtLeast(10)
        val rows = (height / charHeight).toInt().coerceAtLeast(4)
        session?.resize(cols, rows)
    }

    private fun getGlobalRowAtY(y: Float): Int {
        val emulator = session?.emulator ?: return 0
        val buffer = emulator.activeBuffer
        val screenRow = (y / charHeight).toInt().coerceIn(0, emulator.rows - 1)
        val globalIndex = (buffer.scrollback.size - scrollOffset) + screenRow
        return globalIndex.coerceIn(0, buffer.getTotalLines() - 1)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val emulator = session?.emulator ?: return
        val colors = emulator.colors
        val buffer = emulator.activeBuffer

        // Draw background
        canvas.drawColor(colors.getColor(TerminalColors.COLOR_INDEX_DEFAULT_BG))

        val scrollbackSize = buffer.scrollback.size
        val startGlobalRow = (scrollbackSize - scrollOffset).coerceAtLeast(0)

        for (r in 0 until emulator.rows) {
            val globalRowIndex = startGlobalRow + r
            val row = buffer.getRowAtGlobalIndex(globalRowIndex) ?: continue
            val y = r * charHeight

            for (c in 0 until minOf(emulator.cols, row.cols)) {
                val ch = row.text[c]
                val style = row.styles[c]
                val fgIdx = TerminalRow.decodeFg(style)
                val bgIdx = TerminalRow.decodeBg(style)
                val isBold = TerminalRow.isBold(style)
                val isUnderline = TerminalRow.isUnderline(style)
                val isInverse = TerminalRow.isInverse(style)

                val x = c * charWidth

                var fgColor = colors.getColor(fgIdx)
                var bgColor = colors.getColor(bgIdx)

                if (isInverse) {
                    val tmp = fgColor
                    fgColor = bgColor
                    bgColor = tmp
                }

                // Draw cell background if not default
                if (bgColor != colors.getColor(TerminalColors.COLOR_INDEX_DEFAULT_BG)) {
                    bgPaint.color = bgColor
                    canvas.drawRect(x, y, x + charWidth, y + charHeight, bgPaint)
                }

                // Draw selection highlight
                if (isSelecting && isCellSelected(globalRowIndex, c)) {
                    canvas.drawRect(x, y, x + charWidth, y + charHeight, selectionPaint)
                }

                // Draw character
                if (ch != ' ') {
                    textPaint.color = fgColor
                    textPaint.isFakeBoldText = isBold
                    textPaint.isUnderlineText = isUnderline
                    canvas.drawText(row.text, c, 1, x, y + charAscent, textPaint)
                }
            }

            // Draw cursor on the visible screen if at live viewport
            if (scrollOffset == 0 && r == emulator.cursorRow && emulator.isCursorVisible) {
                val cursorX = emulator.cursorCol * charWidth
                cursorPaint.color = colors.getColor(TerminalColors.COLOR_INDEX_CURSOR)
                canvas.drawRect(cursorX, y, cursorX + charWidth, y + charHeight, cursorPaint)

                // Draw char under cursor with inverted color
                val cursorRowObj = buffer.getScreenRow(emulator.cursorRow)
                if (cursorRowObj != null && emulator.cursorCol in 0 until cursorRowObj.cols) {
                    val cursorChar = cursorRowObj.text[emulator.cursorCol]
                    if (cursorChar != ' ') {
                        textPaint.color = colors.getColor(TerminalColors.COLOR_INDEX_DEFAULT_BG)
                        canvas.drawText(cursorRowObj.text, emulator.cursorCol, 1, cursorX, y + charAscent, textPaint)
                    }
                }
            }
        }
    }

    private fun isCellSelected(globalRow: Int, col: Int): Boolean {
        val r1 = minOf(selStartRow, selEndRow)
        val r2 = maxOf(selStartRow, selEndRow)
        if (globalRow !in r1..r2) return false
        val c1 = if (globalRow == r1) (if (selStartRow <= selEndRow) selStartCol else selEndCol) else 0
        val c2 = if (globalRow == r2) (if (selStartRow <= selEndRow) selEndCol else selStartCol) else Int.MAX_VALUE
        return col in c1..c2
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) return true

        if (isSelecting && event.action == MotionEvent.ACTION_MOVE) {
            val emulator = session?.emulator ?: return true
            selEndRow = getGlobalRowAtY(event.y)
            selEndCol = (event.x / charWidth).toInt().coerceIn(0, emulator.cols - 1)
            invalidate()
            return true
        }

        return gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        outAttrs.inputType = EditorInfo.TYPE_CLASS_TEXT or EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_ACTION_NONE or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return null // View dispatches raw key events
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val session = this.session ?: return super.onKeyDown(keyCode, event)

        when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> {
                session.write("\r")
                scrollOffset = 0
                return true
            }
            KeyEvent.KEYCODE_DEL -> {
                session.write("\u007f")
                scrollOffset = 0
                return true
            }
            KeyEvent.KEYCODE_TAB -> {
                session.write("\t")
                return true
            }
            KeyEvent.KEYCODE_ESCAPE -> {
                session.write("\u001b")
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP -> {
                session.write("\u001b[A")
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                session.write("\u001b[B")
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                session.write("\u001b[C")
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                session.write("\u001b[D")
                return true
            }
            else -> {
                val unicode = event.unicodeChar
                if (unicode != 0) {
                    session.write(unicode.toChar().toString())
                    scrollOffset = 0
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    fun copySelectionToClipboard(): String? {
        val emulator = session?.emulator ?: return null
        if (!isSelecting) return null
        val text = emulator.activeBuffer.getSelectedText(selStartRow, selStartCol, selEndRow, selEndCol)
        if (text.isNotEmpty()) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Terminal", text))
        }
        isSelecting = false
        invalidate()
        return text
    }

    // TerminalClient Callbacks
    override fun onScreenUpdated() {
        mainHandler.post { invalidate() }
    }

    override fun sendResponse(data: String) {
        session?.write(data)
    }
}
