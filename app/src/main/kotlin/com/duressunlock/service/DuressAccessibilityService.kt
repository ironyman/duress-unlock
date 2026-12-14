package com.duressunlock.service

import android.view.MotionEvent
import android.view.View
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import com.duressunlock.Prefs
import com.duressunlock.data.FakeRepo
import com.duressunlock.decoy.DecoyController
import com.duressunlock.decoy.DecoyPreload
import com.duressunlock.decoy.DecoyRoot
import com.duressunlock.overlay.LockButton
import com.duressunlock.overlay.OverlayHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the three overlay windows:
 *  1. the lock button (bottom-right, only while the keyguard is showing),
 *  2. the invisible tap catcher (pretend-PIN taps, "taps" trigger mode),
 *  3. the full-screen decoy launcher.
 * All of them are TYPE_ACCESSIBILITY_OVERLAY windows, which draw above the keyguard
 * without unlocking the device. Turning the screen off (power button) tears everything
 * down.
 */
class DuressAccessibilityService : AccessibilityService(),
    SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        private const val TAG = "DuressService"
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running.asStateFlow()

        @Volatile
        var instance: DuressAccessibilityService? = null
            private set
    }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private lateinit var keyguard: KeyguardManager
    private lateinit var power: PowerManager
    private val main = Handler(Looper.getMainLooper())

    private var buttonHost: OverlayHost? = null
    private var tapWatcher: View? = null
    private var tapTimeout: Runnable? = null
    private var decoyHost: OverlayHost? = null
    private var decoyController: DecoyController? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    // Power button (or timeout): drop every overlay. The decoy is never
                    // left behind on a sleeping screen.
                    dismissDecoy()
                    disarm()
                    hideButton()
                }
                Intent.ACTION_SCREEN_ON -> {
                    DecoyPreload.warm(this@DuressAccessibilityService)
                    refreshSoon()
                }
                Intent.ACTION_USER_PRESENT -> {
                    // Real unlock happened: the lock button has no business staying up.
                    disarm()
                    hideButton()
                    if (decoyController?.preview != true) dismissDecoy()
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        power = getSystemService(POWER_SERVICE) as PowerManager
        prefs = Prefs(this)
        prefs.sp.registerOnSharedPreferenceChangeListener(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            priority = IntentFilter.SYSTEM_HIGH_PRIORITY
        }
        registerReceiver(screenReceiver, filter)
        instance = this
        _running.value = true
        DecoyPreload.warm(this)
        refresh()
    }

    override fun onDestroy() {
        instance = null
        _running.value = false
        runCatching { unregisterReceiver(screenReceiver) }
        if (::prefs.isInitialized) prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
        dismissDecoy()
        disarm()
        destroyButton()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Window changes are a cheap signal that the keyguard / nav bar may have come or
        // gone. Handled right away (no debounce), like QuickSwitch.
        refresh()
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val controller = decoyController ?: return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_APP_SWITCH -> {
                if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) {
                    main.post { controller.onSystemKey(event.keyCode) }
                }
                true
            }
            else -> false
        }
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        // Rebuild the button so size / margins / opacity changes apply live.
        destroyButton()
        refresh()
    }

    // ---------------------------------------------------------------- lock button

    private val refreshRunnable = Runnable { refresh() }
    private fun refreshSoon() {
        main.removeCallbacks(refreshRunnable)
        main.postDelayed(refreshRunnable, 120)
    }

    private fun refresh() {
        if (!::prefs.isInitialized) return
        val onLockScreen = power.isInteractive && keyguard.isKeyguardLocked
        // Like QuickSwitch's handle: only while the system nav bar window is present. On
        // the lock screen that bar (with its back button) appears with the PIN pad.
        val wantButton = prefs.buttonEnabled && onLockScreen && isNavigationBarWindowPresent() &&
            decoyHost == null && tapWatcher == null
        // Keep the (hidden) window around whenever the button is enabled, so showing it
        // is just a visibility flip.
        if (prefs.buttonEnabled) ensureButton(visible = wantButton) else destroyButton()
        if (!onLockScreen) disarm()
    }

    /**
     * Same test as QuickSwitch: the navigation bar is its own TYPE_SYSTEM accessibility
     * window touching the bottom edge, spanning the width, at most ~120dp tall.
     */
    private fun isNavigationBarWindowPresent(): Boolean {
        val metrics = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) wm.currentWindowMetrics.bounds
        else android.graphics.Rect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels)
        val maxHeight = (120 * resources.displayMetrics.density).toInt()
        val bounds = android.graphics.Rect()
        return runCatching {
            windows.any { w ->
                if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM) return@any false
                w.getBoundsInScreen(bounds)
                bounds.bottom >= metrics.bottom - 2 &&
                    bounds.width() >= metrics.width() * 0.9 &&
                    bounds.height() in 1..maxHeight
            }
        }.getOrDefault(false)
    }

    private fun ensureButton(visible: Boolean) {
        buttonHost?.let { it.visible = visible; return }
        val d = resources.displayMetrics.density
        // Mirror of QuickSwitch's bottom-left handle: flush in the bottom-right corner,
        // sitting in the navigation bar, as tall as the bar (+1px, like the handle).
        val widthPx = (prefs.buttonSizeDp * d).toInt()
        val heightPx = buttonHeightPx()
        val lp = baseParams().apply {
            width = widthPx
            height = heightPx
            gravity = Gravity.BOTTOM or Gravity.END
            x = (prefs.marginEndDp * d).toInt()
            y = (prefs.marginBottomDp * d).toInt()
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        }
        val host = OverlayHost(this, wm)
        val wDp = widthPx / d
        val hDp = heightPx / d
        val opacity = prefs.buttonOpacity / 100f
        val longPress = prefs.requireLongPress
        try {
            host.show(lp) {
                LockButton(wDp, hDp, opacity, longPress, onActivate = ::onButtonActivated)
            }
            host.visible = visible
            buttonHost = host
        } catch (t: Throwable) {
            Log.e(TAG, "Could not add lock button", t)
        }
    }

    /** Nav bar height + 1px (QuickSwitch's handle height); 48dp if there's no nav bar. */
    private fun buttonHeightPx(): Int {
        val d = resources.displayMetrics.density
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val nav = if (id > 0) resources.getDimensionPixelSize(id) else 0
        return if (nav > 0) nav + 1 else (48 * d).toInt()
    }

    private fun hideButton() {
        buttonHost?.visible = false
    }

    private fun destroyButton() {
        buttonHost?.dismiss()
        buttonHost = null
    }

    private fun onButtonActivated() {
        // Posted: never tear a window down from inside its own touch dispatch.
        main.post {
            if (prefs.triggerMode == Prefs.TRIGGER_IMMEDIATE) launchDecoy(preview = false) else arm()
        }
    }

    // ---------------------------------------------------------------- pretend PIN

    /**
     * Pass-through tap counter. A 1x1 px invisible window with FLAG_WATCH_OUTSIDE_TOUCH gets
     * an ACTION_OUTSIDE for every touch-down anywhere else on screen (coordinates are
     * withheld across apps, which we don't need), while the touch itself still goes to the
     * real keyguard, so its PIN pad animates and fills in as usual. The Nth tap opens the decoy.
     */
    private fun arm() {
        hideButton()
        if (tapWatcher != null) return
        val needed = prefs.tapCount
        val idleMs = prefs.armTimeoutSec * 1000L
        var count = 0
        val timeout = Runnable { disarm(); refresh() }
        val view = object : View(this) {
            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE || e.actionMasked == MotionEvent.ACTION_DOWN) {
                    count++
                    main.removeCallbacks(timeout)
                    if (count >= needed) {
                        // Let the keyguard finish handling this tap before covering it.
                        main.postDelayed({ if (tapWatcher != null) launchDecoy(preview = false) }, 60)
                    } else {
                        main.postDelayed(timeout, idleMs)
                    }
                }
                return false
            }
        }
        val lp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0; y = 0
        }
        wm.addView(view, lp)
        tapWatcher = view
        tapTimeout = timeout
        main.postDelayed(timeout, idleMs)
    }

    private fun disarm() {
        tapTimeout?.let { main.removeCallbacks(it) }
        tapTimeout = null
        tapWatcher?.let { runCatching { wm.removeView(it) } }
        tapWatcher = null
    }

    // ---------------------------------------------------------------- decoy

    /** Show the fake launcher. [preview] is used from the settings screen. */
    fun launchDecoy(preview: Boolean) {
        // Icons and wallpaper are loaded before the window is added, so the decoy's
        // first frame is complete (no blank flash).
        DecoyPreload.ensure(this) { showDecoy(preview) }
    }

    private fun showDecoy(preview: Boolean) {
        run {
            if (decoyHost != null) return@run
            disarm()
            hideButton()
            FakeRepo.ensureData()

            val controller = DecoyController(
                preview = preview,
                navStyle = prefs.navStyle,
                onExit = { dismissDecoy(); refresh() },
            )
            val lp = fullScreenParams().apply {
                format = PixelFormat.OPAQUE
                if (prefs.keepScreenOn) flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (prefs.realKeyboard) {
                    // The real keyboard draws over the decoy; the decoy pads itself for it.
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                } else {
                    // Keep the real keyboard out entirely (its clipboard / learned words);
                    // every field then types via the built-in one.
                    flags = flags or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                }
            }
            val host = OverlayHost(this, wm, onKey = { ev ->
                when (ev.keyCode) {
                    KeyEvent.KEYCODE_BACK -> {
                        if (ev.action == KeyEvent.ACTION_UP && !ev.isCanceled) controller.onSystemKey(ev.keyCode)
                        true
                    }
                    else -> false
                }
            })
            try {
                host.show(lp) { DecoyRoot(controller) }
            } catch (t: Throwable) {
                Log.e(TAG, "Could not add decoy overlay", t)
                return@run
            }
            decoyHost = host
            decoyController = controller
            CallBlocker.start(this)
            if (prefs.keepScreenOn) acquireWakeLock()
        }
    }

    fun dismissDecoy() {
        decoyHost?.dismiss()
        decoyHost = null
        decoyController = null
        CallBlocker.stop(this)
        releaseWakeLock()
    }

    @SuppressLint("WakelockTimeout")
    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        // FLAG_KEEP_SCREEN_ON on the overlay already does this, but the keyguard applies
        // its own short timeout; a bright wake lock keeps the screen from dimming either
        // way. The power button still turns the screen off regardless.
        wakeLock = power.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE,
            "DuressUnlock:decoy",
        ).apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    // ---------------------------------------------------------------- window params

    @Suppress("DEPRECATION")
    private fun baseParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            setFitInsetsTypes(0)
        } else {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun fullScreenParams() = baseParams().apply {
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.MATCH_PARENT
        gravity = Gravity.TOP or Gravity.START
        flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            width = b.width()
            height = b.height()
        } else {
            @Suppress("DEPRECATION")
            val m = android.util.DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
            width = m.widthPixels
            height = m.heightPixels
        }
    }
}
