// SPDX-License-Identifier: GPL-2.0-or-later

package org.dolphinemu.dolphinemu.overlay

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import org.dolphinemu.dolphinemu.R

enum class EmulationHotkeyAction(
    val preferenceKey: String,
    val labelResource: Int,
    val buttonTextResource: Int
) {
    FAST_FORWARD(
        "fast_forward",
        R.string.emulation_hotkey_fast_forward,
        R.string.hotkey_button_fast_forward
    ),
    OPEN_MENU("open_menu", R.string.emulation_hotkey_open_menu, R.string.hotkey_button_open_menu),
    EXIT("exit", R.string.emulation_hotkey_exit, R.string.hotkey_button_exit),
    PAUSE_RESUME(
        "pause_resume",
        R.string.emulation_hotkey_pause_resume,
        R.string.hotkey_button_pause_resume
    ),
    CUSTOM_TEXTURES(
        "custom_textures",
        R.string.emulation_hotkey_custom_textures,
        R.string.hotkey_button_custom_textures
    )
}

object EmulationHotkeys {
    private const val PREFERENCES = "emulation_hotkeys"
    private const val KEY_VISIBLE = "visible"
    private const val KEY_BINDING_PREFIX = "binding_"

    private val pressedKeys = mutableSetOf<Int>()
    private val activeActions = mutableSetOf<EmulationHotkeyAction>()
    private var capture: Capture? = null

    private data class Capture(
        val action: EmulationHotkeyAction,
        val count: Int,
        val keyCodes: MutableSet<Int>,
        val onComplete: (Set<Int>) -> Unit
    )

    fun visibleActions(context: Context): List<EmulationHotkeyAction> {
        val defaultVisible = setOf(EmulationHotkeyAction.OPEN_MENU.preferenceKey)
        val visible = preferences(context).getStringSet(KEY_VISIBLE, defaultVisible)
            ?: emptySet()
        return EmulationHotkeyAction.values().filter { it.preferenceKey in visible }
    }

    fun setVisibleActions(context: Context, actions: Set<EmulationHotkeyAction>) {
        preferences(context).edit()
            .putStringSet(KEY_VISIBLE, actions.map { it.preferenceKey }.toSet())
            .apply()
    }

    fun binding(context: Context, action: EmulationHotkeyAction): Set<Int> =
        preferences(context).getString(KEY_BINDING_PREFIX + action.preferenceKey, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .toSet()

    fun setBinding(context: Context, action: EmulationHotkeyAction, keyCodes: Set<Int>) {
        preferences(context).edit()
            .putString(KEY_BINDING_PREFIX + action.preferenceKey, keyCodes.joinToString(","))
            .apply()
    }

    fun beginCapture(
        action: EmulationHotkeyAction,
        count: Int,
        onComplete: (Set<Int>) -> Unit
    ) {
        pressedKeys.clear()
        activeActions.clear()
        capture = Capture(action, count.coerceIn(1, 3), mutableSetOf(), onComplete)
    }

    fun handleKeyEvent(
        context: Context,
        event: KeyEvent,
        performAction: (EmulationHotkeyAction, Boolean) -> Unit
    ): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_GAMEPAD) &&
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK)
        ) {
            return false
        }

        if (capture != null) {
            val activeCapture = capture ?: return true
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                activeCapture.keyCodes.add(event.keyCode)
                if (activeCapture.keyCodes.size == activeCapture.count) {
                    setBinding(context, activeCapture.action, activeCapture.keyCodes)
                    capture = null
                    activeCapture.onComplete(activeCapture.keyCodes)
                }
            }
            return true
        }

        val configuredBindings = EmulationHotkeyAction.values()
            .associateWith { binding(context, it) }
            .filterValues { it.isNotEmpty() }
        val isHotkeyKey = configuredBindings.values.any { event.keyCode in it }
        if (!isHotkeyKey) {
            if (event.action == KeyEvent.ACTION_UP) {
                pressedKeys.remove(event.keyCode)
            }
            return false
        }

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    pressedKeys.add(event.keyCode)
                    configuredBindings.forEach { (action, keys) ->
                        if (pressedKeys.containsAll(keys) && activeActions.add(action)) {
                            performAction(action, true)
                        }
                    }
                }
            }

            KeyEvent.ACTION_UP -> {
                pressedKeys.remove(event.keyCode)
                activeActions.toList().forEach { action ->
                    val keys = configuredBindings[action].orEmpty()
                    if (!pressedKeys.containsAll(keys)) {
                        activeActions.remove(action)
                        performAction(action, false)
                    }
                }
            }
        }
        return true
    }

    fun reset(performAction: (EmulationHotkeyAction, Boolean) -> Unit) {
        activeActions.forEach { performAction(it, false) }
        activeActions.clear()
        pressedKeys.clear()
        capture = null
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
}
