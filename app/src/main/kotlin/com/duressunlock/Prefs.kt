package com.duressunlock

import android.content.Context
import android.content.SharedPreferences

/** All user-facing settings, backed by one SharedPreferences file. */
class Prefs(context: Context) {
    val sp: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Show the lock button on the lock screen at all. */
    var buttonEnabled: Boolean
        get() = sp.getBoolean(K_ENABLED, true)
        set(v) = sp.edit().putBoolean(K_ENABLED, v).apply()

    /** true = long-press the button, false = single tap. */
    var requireLongPress: Boolean
        get() = sp.getBoolean(K_LONG_PRESS, false)
        set(v) = sp.edit().putBoolean(K_LONG_PRESS, v).apply()

    /** TRIGGER_IMMEDIATE or TRIGGER_TAPS. */
    var triggerMode: String
        get() = sp.getString(K_TRIGGER, TRIGGER_TAPS) ?: TRIGGER_TAPS
        set(v) = sp.edit().putString(K_TRIGGER, v).apply()

    /** Number of taps anywhere on screen (pretend PIN entry) after arming. */
    var tapCount: Int
        get() = sp.getInt(K_TAP_COUNT, 4)
        set(v) = sp.edit().putInt(K_TAP_COUNT, v.coerceIn(1, 12)).apply()

    /** Seconds the armed state lasts before silently disarming. */
    var armTimeoutSec: Int
        get() = sp.getInt(K_ARM_TIMEOUT, 20)
        set(v) = sp.edit().putInt(K_ARM_TIMEOUT, v.coerceIn(5, 120)).apply()

    /** Draw a faint key-press ripple where the pretend PIN taps land. */
    var tapFeedback: Boolean
        get() = sp.getBoolean(K_TAP_FEEDBACK, true)
        set(v) = sp.edit().putBoolean(K_TAP_FEEDBACK, v).apply()

    /** Width of the touch target (QuickSwitch's handle is 48dp wide). */
    var buttonSizeDp: Int
        get() = sp.getInt(K_SIZE, 48)
        set(v) = sp.edit().putInt(K_SIZE, v.coerceIn(28, 96)).apply()

    /** 10..100 */
    var buttonOpacity: Int
        get() = sp.getInt(K_OPACITY, 85)
        set(v) = sp.edit().putInt(K_OPACITY, v.coerceIn(10, 100)).apply()

    var marginEndDp: Int
        get() = sp.getInt(K_MARGIN_END, 0)
        set(v) = sp.edit().putInt(K_MARGIN_END, v.coerceIn(0, 300)).apply()

    var marginBottomDp: Int
        get() = sp.getInt(K_MARGIN_BOTTOM, 0)
        set(v) = sp.edit().putInt(K_MARGIN_BOTTOM, v.coerceIn(0, 900)).apply()

    /** Faint circle behind the glyph, like the One UI lock screen shortcuts when pressed. */
    var buttonBackground: Boolean
        get() = sp.getBoolean(K_BG, false)
        set(v) = sp.edit().putBoolean(K_BG, v).apply()

    /** Decoy text fields use the phone's real keyboard (default) instead of the built-in one. */
    var realKeyboard: Boolean
        get() = sp.getBoolean("real_keyboard", true)
        set(v) = sp.edit().putBoolean("real_keyboard", v).apply()

    /** The user's own name for the fake data (owner profile, "Hey <name>" texts). Blank = random. */
    var ownerName: String
        get() = sp.getString("owner_name", "") ?: ""
        set(v) = sp.edit().putString("owner_name", v.trim()).apply()

    /** The first-run setup has been finished (or skipped). */
    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()

    /** Reject incoming calls while the decoy is showing. */
    var blockCalls: Boolean
        get() = sp.getBoolean("block_calls", true)
        set(v) = sp.edit().putBoolean("block_calls", v).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean(K_KEEP_ON, true)
        set(v) = sp.edit().putBoolean(K_KEEP_ON, v).apply()

    /** NAV_AUTO, NAV_GESTURE or NAV_BUTTONS for the fake navigation bar. */
    var navStyle: String
        get() = sp.getString(K_NAV, NAV_AUTO) ?: NAV_AUTO
        set(v) = sp.edit().putString(K_NAV, v).apply()

    companion object {
        const val FILE = "settings"
        const val K_ENABLED = "button_enabled"
        const val K_LONG_PRESS = "long_press"
        const val K_TRIGGER = "trigger_mode"
        const val K_TAP_COUNT = "tap_count"
        const val K_ARM_TIMEOUT = "arm_timeout"
        const val K_TAP_FEEDBACK = "tap_feedback"
        const val K_SIZE = "button_size"
        const val K_OPACITY = "button_opacity"
        const val K_MARGIN_END = "margin_end"
        const val K_MARGIN_BOTTOM = "margin_bottom"
        const val K_BG = "button_bg"
        const val K_KEEP_ON = "keep_screen_on"
        const val K_NAV = "nav_style"

        const val TRIGGER_IMMEDIATE = "immediate"
        const val TRIGGER_TAPS = "taps"

        const val NAV_AUTO = "auto"
        const val NAV_GESTURE = "gesture"
        const val NAV_BUTTONS = "buttons"
    }
}
