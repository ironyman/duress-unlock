package com.duressunlock.decoy

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Bridge between the service (system keys, exit) and the Compose decoy UI.
 * Back handling is a simple ordered registry: the most recently composed enabled
 * handler wins, so deeper screens get first go.
 */
class DecoyController(
    val preview: Boolean,
    val navStyle: String,
    private val onExit: () -> Unit,
) {
    private val handlers = ArrayList<BackEntry>()
    val keyboard = KeyboardState()

    /** Set by the launcher: go to the home screen, closing apps and the drawer. */
    var goHome: (() -> Unit)? = null
    var showRecents: (() -> Unit)? = null

    var exiting by mutableStateOf(false)
        private set

    fun exit() {
        exiting = true
        onExit()
    }

    fun onSystemKey(keyCode: Int) {
        when (keyCode) {
            KeyEvent.KEYCODE_HOME -> {
                keyboard.hide()
                goHome?.invoke()
            }
            KeyEvent.KEYCODE_APP_SWITCH -> showRecents?.invoke()
            else -> back()
        }
    }

    fun back() {
        if (keyboard.target != null) {
            keyboard.hide()
            return
        }
        for (i in handlers.indices.reversed()) {
            val h = handlers[i]
            if (h.enabled()) {
                h.onBack()
                return
            }
        }
    }

    internal fun register(e: BackEntry) { handlers += e }
    internal fun unregister(e: BackEntry) { handlers -= e }
}

internal class BackEntry(val enabled: () -> Boolean, val onBack: () -> Unit)

val LocalDecoy = staticCompositionLocalOf<DecoyController> { error("No DecoyController") }

/** True inside a recents-card preview: render only, no back handlers or keyboard focus. */
val LocalPassive = staticCompositionLocalOf { false }

/** Register a back handler for as long as this composable is in the composition. */
@Composable
fun DecoyBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val controller = LocalDecoy.current
    if (LocalPassive.current) return
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnBack by rememberUpdatedState(onBack)
    val entry = remember { BackEntry({ currentEnabled }, { currentOnBack() }) }
    DisposableEffect(controller) {
        controller.register(entry)
        onDispose { controller.unregister(entry) }
    }
}
