package com.saranomy.nolauncher

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager

/**
 * Invisible input method used to send mapped key events through the current
 * app's InputConnection. This intentionally matches the stable Android 12
 * build that works on Bookspad firmware.
 */
class HamLauncherInputMethodService : InputMethodService() {
    companion object {
        @Volatile
        var instance: HamLauncherInputMethodService? = null
            private set

        fun sendKeyPress(keyCode: Int): Boolean {
            return instance?.sendKeyPressInternal(keyCode) == true
        }

        fun showInputMethodPicker(): Boolean {
            return instance?.showInputMethodPickerInternal() == true
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    override fun onCreateInputView(): View? = null

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        if (attribute != null && isTextEditor(attribute)) {
            KeyRemapAccessibilityService.instance?.onTextInputStarted()
        }
    }

    private fun sendKeyPressInternal(keyCode: Int): Boolean {
        val connection = currentInputConnection ?: return false
        val now = SystemClock.uptimeMillis()
        // These fixed values are deliberate: this is the exact event shape
        // accepted by the Bookspad Android 12 firmware in the stable build.
        val down = KeyEvent(
            now,
            now,
            KeyEvent.ACTION_DOWN,
            keyCode,
            0,
            0,
            -1,
            0,
            0,
            InputDevice.SOURCE_KEYBOARD,
        )
        val up = KeyEvent.changeAction(down, KeyEvent.ACTION_UP)
        return try {
            val downSent = connection.sendKeyEvent(down)
            val upSent = connection.sendKeyEvent(up)
            downSent && upSent
        } catch (_: Exception) {
            false
        }
    }

    private fun showInputMethodPickerInternal(): Boolean {
        val inputMethodManager = getSystemService(InputMethodManager::class.java) ?: return false
        return try {
            inputMethodManager.showInputMethodPicker()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun isTextEditor(attribute: EditorInfo): Boolean {
        val inputClass = attribute.inputType and EditorInfo.TYPE_MASK_CLASS
        return inputClass != EditorInfo.TYPE_NULL ||
            attribute.label != null ||
            attribute.hintText != null
    }
}
