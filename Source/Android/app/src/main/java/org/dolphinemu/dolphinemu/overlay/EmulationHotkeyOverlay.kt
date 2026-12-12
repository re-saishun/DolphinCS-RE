// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import org.dolphinemu.dolphinemu.activities.EmulationActivity
import kotlin.math.max

class EmulationHotkeyOverlay(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val buttonBounds = mutableMapOf<EmulationHotkeyAction, RectF>()
    private var pressedAction: EmulationHotkeyAction? = null
    private var fastForwardFromTouch = false

    init {
        isClickable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun refreshControls() {
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        buttonBounds.clear()
        val actions = EmulationHotkeys.visibleActions(context)
        if (actions.isEmpty())
            return

        val padding = 8 * density
        val gap = 5 * density
        val buttonHeight = 38 * density
        val maxRight = width - padding
        var right = maxRight
        var top = padding

        actions.forEach { action ->
            val label = context.getString(action.buttonTextResource)
            paint.textSize = 12 * density
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            val buttonWidth = max(50 * density, paint.measureText(label) + 22 * density)
            if (right - buttonWidth < padding) {
                right = maxRight
                top += buttonHeight + gap
            }
            val bounds = RectF(right - buttonWidth, top, right, top + buttonHeight)
            buttonBounds[action] = bounds

            paint.color = if (action == pressedAction) 0xDD1565C0.toInt() else 0xAA202124.toInt()
            canvas.drawRoundRect(bounds, 9 * density, 9 * density, paint)
            paint.color = android.graphics.Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 12 * density
            canvas.drawText(
                label,
                bounds.centerX(),
                bounds.centerY() - (paint.ascent() + paint.descent()) / 2,
                paint
            )
            right = bounds.left - gap
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val action = buttonBounds.entries.firstOrNull {
                    it.value.contains(event.x, event.y)
                }?.key
                    ?: return false
                pressedAction = action
                if (action == EmulationHotkeyAction.FAST_FORWARD) {
                    fastForwardFromTouch = true
                    perform(action, true)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP -> {
                val action = pressedAction ?: return false
                if (action == EmulationHotkeyAction.FAST_FORWARD && fastForwardFromTouch) {
                    perform(action, false)
                    fastForwardFromTouch = false
                } else if (buttonBounds[action]?.contains(event.x, event.y) == true) {
                    perform(action, true)
                }
                pressedAction = null
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (fastForwardFromTouch) {
                    perform(EmulationHotkeyAction.FAST_FORWARD, false)
                    fastForwardFromTouch = false
                }
                pressedAction = null
                invalidate()
                return true
            }
        }
        return pressedAction != null
    }

    private fun perform(action: EmulationHotkeyAction, pressed: Boolean) {
        (context as? EmulationActivity)?.performEmulationHotkey(action, pressed)
    }
}
