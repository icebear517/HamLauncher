package com.saranomy.nolauncher

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.SharedPreferences
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.graphics.Path
import android.view.KeyEvent
import android.accessibilityservice.GestureDescription
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager

/**
 * Handles hardware-key page turns and the long-press actions that used to
 * require Key Mapper.
 *
 * The service handles F1-F4 globally. In HamLauncher it turns pages; in other
 * apps it sends real volume key events through HamLauncher's input method for
 * short presses. Long presses perform the configured global Home/Recents actions.
 */
class KeyRemapAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: KeyRemapAccessibilityService? = null
            private set

        private const val PREFERENCES_NAME = "ham_launcher_preferences"
        private const val LAST_TEXT_INPUT_METHOD_KEY = "last_text_input_method"

        /**
         * Bookspad refreshes its E-Ink panel when Quick Settings is opened and
         * then dismissed. The vendor does not expose a public refresh API, so
         * use the same system action the user performs manually.
         */
        fun refreshBookspadScreen(): Boolean {
            return instance?.refreshBookspadScreenInternal() == true
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val pendingKeys = mutableMapOf<Int, Boolean>()
    private val longPressCallbacks = mutableMapOf<Int, Runnable>()
    private var hamInputMethodId: String? = null
    private var ignoreInputMethodSyncUntil = 0L
    private var textImeSwitchActive = false
    private var inputMethodPickerPending = false
    private var keyboardWindowSeen = false
    private var windowSyncCallback: Runnable? = null
    private val preferences: SharedPreferences by lazy {
        getSharedPreferences(PREFERENCES_NAME, MODE_PRIVATE)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        serviceInfo = serviceInfo.apply {
            flags = flags or
                AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        refreshHamInputMethodId()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Give Android time to finish restoring enabled IMEs after the
            // accessibility service starts, then make HamLauncher current.
            handler.postDelayed({ ensureHamInputMethodWhenKeyboardHidden() }, 400L)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event?.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        windowSyncCallback?.let(handler::removeCallbacks)
        windowSyncCallback = Runnable { syncInputMethodWithKeyboardWindow() }
        handler.postDelayed(windowSyncCallback!!, 200L)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        windowSyncCallback?.let(handler::removeCallbacks)
        pendingKeys.clear()
        longPressCallbacks.clear()
        textImeSwitchActive = false
        inputMethodPickerPending = false
        keyboardWindowSeen = false
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (!KeyRemapSettings.isLongPressKey(keyCode)) {
            return false
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0 && keyCode !in pendingKeys) {
                    pendingKeys[keyCode] = false
                    val callback = Runnable {
                        if (keyCode in pendingKeys) {
                            pendingKeys[keyCode] = true
                            if (KeyRemapSettings.isRefreshKey(keyCode)) {
                                if (NoLauncher.self != null &&
                                    foregroundPackageName() == packageName
                                ) {
                                    NoLauncher.self?.handleHardwareKeyLongPress(keyCode)
                                } else {
                                    // The launcher activity is stopped while another
                                    // app is in front, so invoke the Bookspad refresh
                                    // directly from the accessibility service.
                                    refreshBookspadScreenInternal()
                                }
                            } else if (KeyRemapSettings.isInputMethodPickerKey(keyCode)) {
                                showInputMethodPickerInternal()
                            } else {
                                performGlobalAction(KeyRemapSettings.globalAction(keyCode))
                            }
                            NoLauncher.self?.markLongPressHandled(keyCode)
                        }
                    }
                    longPressCallbacks[keyCode] = callback
                    handler.postDelayed(callback, KeyRemapSettings.LONG_PRESS_TIMEOUT_MS)
                }
                return false
            }

            KeyEvent.ACTION_UP -> {
                val wasLongPress = pendingKeys.remove(keyCode) == true
                longPressCallbacks.remove(keyCode)?.let(handler::removeCallbacks)
                if (!wasLongPress) {
                    if (dispatchTapPageTurn(keyCode)) {
                        // Some readers do not reliably handle the synthetic
                        // volume KeyEvent sent through an input method. Use
                        // their normal edge-tap navigation instead.
                    } else if (NoLauncher.self != null &&
                        foregroundPackageName() == packageName
                    ) {
                        NoLauncher.self?.handleHardwareKeyShortPress(keyCode)
                        NoLauncher.self?.markShortPressHandled(keyCode)
                    } else {
                        KeyRemapSettings.sendVolumeKeyOrAdjustVolume(this, keyCode)
                    }
                }
                return false
            }
        }
        return false
    }

    private fun dispatchTapPageTurn(keyCode: Int): Boolean {
        val foregroundPackage = foregroundPackageName() ?: return false
        if (!isTapPageTurnEnabled(foregroundPackage)) return false

        val metrics = resources.displayMetrics
        // Upper buttons (F1/F3, volume-up mapping) tap the right side;
        // lower buttons (F2/F4, volume-down mapping) tap the left side.
        val tapRight = keyCode == KeyEvent.KEYCODE_F1 ||
            keyCode == KeyEvent.KEYCODE_F3
        val x = if (tapRight) {
            metrics.widthPixels * 0.92f
        } else {
            metrics.widthPixels * 0.08f
        }
        val y = metrics.heightPixels * 0.5f
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 50L))
            .build()

        return dispatchGesture(gesture, null, handler)
    }

    private fun refreshBookspadScreenInternal(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false

        val opened = performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
        if (!opened) return false

        // Let the Quick Settings panel become visible before dismissing it.
        // The open/close cycle is what triggers the Bookspad panel refresh.
        handler.postDelayed({
            val dismissAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
            } else {
                AccessibilityService.GLOBAL_ACTION_BACK
            }
            performGlobalAction(dismissAction)
        }, 450L)
        return true
    }

    private fun showInputMethodPickerInternal(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return HamLauncherInputMethodService.showInputMethodPicker()
        }

        refreshHamInputMethodId()
        val targetId = hamInputMethodId ?: return false
        if (isHamInputMethodSelected()) {
            return HamLauncherInputMethodService.showInputMethodPicker()
        }

        // Android 12 only honors showInputMethodPicker() from the current IME
        // focus. Temporarily select HamLauncher's invisible IME first, then
        // ask that IME to open the picker from its own service context.
        inputMethodPickerPending = true
        if (!softKeyboardController.switchToInputMethod(targetId)) {
            inputMethodPickerPending = false
            return false
        }

        handler.postDelayed({
            if (inputMethodPickerPending) {
                inputMethodPickerPending = false
                HamLauncherInputMethodService.showInputMethodPicker()
            }
        }, 350L)
        return true
    }

    private fun foregroundPackageName(): String? {
        return windows
            ?.firstOrNull { it.isActive }
            ?.root
            ?.packageName
            ?.toString()
            ?: rootInActiveWindow?.packageName?.toString()
    }

    private fun isTapPageTurnEnabled(packageName: String): Boolean {
        val enabledPackages = preferences
            .getStringSet(
                PageTurnPreferences.TAP_PAGE_PACKAGES_KEY,
                PageTurnPreferences.DEFAULT_TAP_PAGE_PACKAGES,
            )
            ?.toSet()
            ?: PageTurnPreferences.DEFAULT_TAP_PAGE_PACKAGES
        return packageName in enabledPackages
    }

    /** Called by the embedded IME when an actual text editor receives focus. */
    fun onTextInputStarted() {
        if (inputMethodPickerPending) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            switchToTextInputMethod()
        }
    }

    private fun refreshHamInputMethodId() {
        val inputMethodManager = getSystemService(InputMethodManager::class.java) ?: return
        hamInputMethodId = inputMethodManager.enabledInputMethodList
            .firstOrNull {
                it.serviceInfo.packageName == packageName &&
                    it.serviceInfo.name == HamLauncherInputMethodService::class.java.name
            }
            ?.id
    }

    private fun currentInputMethodId(): String? {
        return Settings.Secure.getString(
            contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD,
        )
    }

    private fun isHamInputMethodSelected(): Boolean {
        refreshHamInputMethodId()
        val current = currentInputMethodId()
        return current != null && (
            current == hamInputMethodId ||
                current.startsWith("$packageName/")
            )
    }

    private fun rememberCurrentTextInputMethod() {
        val current = currentInputMethodId() ?: return
        if (!isHamInputMethodSelected()) {
            preferences.edit().putString(LAST_TEXT_INPUT_METHOD_KEY, current).apply()
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun switchToTextInputMethod() {
        if (textImeSwitchActive) return
        if (!isHamInputMethodSelected()) {
            rememberCurrentTextInputMethod()
            return
        }

        val inputMethodManager = getSystemService(InputMethodManager::class.java) ?: return
        val enabledIds = inputMethodManager.enabledInputMethodList.map { it.id }.toSet()
        val savedId = preferences.getString(LAST_TEXT_INPUT_METHOD_KEY, null)
        val targetId = listOfNotNull(savedId)
            .firstOrNull { it in enabledIds && !it.startsWith("$packageName/") }
            ?: inputMethodManager.enabledInputMethodList
                .firstOrNull { it.serviceInfo.packageName != packageName }
                ?.id
            ?: return

        if (softKeyboardController.switchToInputMethod(targetId)) {
            textImeSwitchActive = true
            keyboardWindowSeen = false
            // Do not interpret the transition itself as the keyboard closing.
            ignoreInputMethodSyncUntil = SystemClock.uptimeMillis() + 2_000L
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun switchBackToHamInputMethod() {
        if (!textImeSwitchActive) return
        refreshHamInputMethodId()
        val targetId = hamInputMethodId ?: return
        if (isHamInputMethodSelected()) return
        if (softKeyboardController.switchToInputMethod(targetId)) {
            textImeSwitchActive = false
            keyboardWindowSeen = false
            ignoreInputMethodSyncUntil = SystemClock.uptimeMillis() + 1_000L
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun ensureHamInputMethodWhenKeyboardHidden() {
        if (isInputMethodWindowVisible()) return
        refreshHamInputMethodId()
        val targetId = hamInputMethodId ?: return
        if (isHamInputMethodSelected()) return

        if (softKeyboardController.switchToInputMethod(targetId)) {
            textImeSwitchActive = false
            keyboardWindowSeen = false
            ignoreInputMethodSyncUntil = SystemClock.uptimeMillis() + 1_000L
        }
    }

    private fun isInputMethodWindowVisible(): Boolean {
        return windows?.any { window ->
            // getWindows() returns the windows currently exposed to the
            // accessibility service. Do not require isActive here: on some
            // Android 12 builds the IME window is visible but not reported as
            // the active window, which previously caused an IME switch loop.
            window.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
        } == true
    }

    private fun syncInputMethodWithKeyboardWindow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        val current = currentInputMethodId()
        if (current != null && !isHamInputMethodSelected()) {
            rememberCurrentTextInputMethod()
        }

        if (SystemClock.uptimeMillis() < ignoreInputMethodSyncUntil) return

        val inputMethodWindowVisible = isInputMethodWindowVisible()
        if (isHamInputMethodSelected()) {
            if (inputMethodWindowVisible) {
                switchToTextInputMethod()
            }
        } else if (textImeSwitchActive) {
            if (inputMethodWindowVisible) {
                keyboardWindowSeen = true
            } else if (keyboardWindowSeen) {
                // Only switch back after the real keyboard was observed and
                // then disappeared. This prevents the transition into the
                // keyboard from being mistaken for a dismissal.
                switchBackToHamInputMethod()
            }
        } else if (!inputMethodWindowVisible) {
            // If the user or firmware changed the IME while no keyboard is
            // visible, restore HamLauncher as the current IME.
            ensureHamInputMethodWhenKeyboardHidden()
        }
    }

}

object PageTurnPreferences {
    // v2 intentionally ignores the previous preference so every app starts
    // in volume-key mode after installing this build.
    const val TAP_PAGE_PACKAGES_KEY = "tap_page_packages_v2"
    val DEFAULT_TAP_PAGE_PACKAGES = emptySet<String>()
}

object KeyRemapSettings {
    const val LONG_PRESS_TIMEOUT_MS = 600L

    // F1 long press = Bookspad refresh; F2 long press = input method picker;
    // F3 long press = recents; F4 long press = Home.
    fun isRefreshKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_F1
    }

    fun isInputMethodPickerKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_F2
    }

    private fun isRecentsKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_F3
    }

    private fun isHomeKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_F4
    }

    fun isLongPressKey(keyCode: Int): Boolean {
        return isRefreshKey(keyCode) ||
            isInputMethodPickerKey(keyCode) ||
            isRecentsKey(keyCode) ||
            isHomeKey(keyCode)
    }

    fun globalAction(keyCode: Int): Int {
        return if (isHomeKey(keyCode)) {
            AccessibilityService.GLOBAL_ACTION_HOME
        } else {
            AccessibilityService.GLOBAL_ACTION_RECENTS
        }
    }

    fun sendVolumeKeyOrAdjustVolume(
        context: Context,
        keyCode: Int,
    ) {
        val volumeKeyCode = if (isVolumeUpKey(keyCode)) {
            KeyEvent.KEYCODE_VOLUME_UP
        } else {
            KeyEvent.KEYCODE_VOLUME_DOWN
        }

        // Match the stable Android 12 build: send the mapped key from a
        // worker thread through the invisible input method, then fall back to
        // changing the system volume only if no InputConnection is available.
        Thread {
            val injected = HamLauncherInputMethodService.sendKeyPress(volumeKeyCode)
            if (!injected) {
                adjustVolume(context, keyCode)
            }
        }.start()
    }

    private fun adjustVolume(context: Context, keyCode: Int) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val direction = if (isVolumeUpKey(keyCode)) {
            AudioManager.ADJUST_RAISE
        } else {
            AudioManager.ADJUST_LOWER
        }
        audioManager.adjustSuggestedStreamVolume(
            direction,
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            0
        )
    }

    private fun isVolumeUpKey(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_F1 || keyCode == KeyEvent.KEYCODE_F3
    }
}
