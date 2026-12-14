package com.duressunlock.overlay

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * One accessibility-overlay window whose content is Compose. Overlay windows have no
 * Activity, so this supplies the lifecycle / saved-state owners Compose needs.
 */
class OverlayHost(
    private val context: Context,
    private val wm: WindowManager,
    private val onKey: ((KeyEvent) -> Boolean)? = null,
) : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private var root: View? = null
    var params: WindowManager.LayoutParams? = null
        private set

    val isShowing: Boolean get() = root != null

    fun show(lp: WindowManager.LayoutParams, content: @Composable () -> Unit) {
        if (root != null) return
        savedState.performAttach()
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED

        val compose = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent(content)
        }
        val container = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (onKey?.invoke(event) == true) return true
                return super.dispatchKeyEvent(event)
            }
        }
        container.addView(compose, FrameLayout.LayoutParams(-1, -1))
        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)
        container.setViewTreeViewModelStoreOwner(this)

        wm.addView(container, lp)
        root = container
        params = lp
        registry.currentState = Lifecycle.State.RESUMED
    }

    /**
     * Show/hide without removing the window. A GONE root makes the window manager treat
     * the window as invisible (no surface, no touches) on the very next frame, with no
     * window add/remove animation - how QuickSwitch toggles its handle.
     */
    var visible: Boolean
        get() = root?.visibility == View.VISIBLE
        set(v) { root?.visibility = if (v) View.VISIBLE else View.GONE }

    fun updateLayout(lp: WindowManager.LayoutParams) {
        val r = root ?: return
        params = lp
        runCatching { wm.updateViewLayout(r, lp) }
    }

    fun dismiss() {
        val r = root ?: return
        root = null
        params = null
        registry.currentState = Lifecycle.State.DESTROYED
        runCatching { wm.removeViewImmediate(r) }
        store.clear()
    }
}
