package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.content.res.Configuration
import android.view.Display
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner

/**
 * What a Compose view needs to run outside an activity: a lifecycle and a saved-state home.
 */
internal class DockOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

/**
 * The root of the floating window: holds the control and hears when the screen changed under it.
 *
 * A turn, a fold opening or split screen keeps the size of a wrapping window, so the size listener
 * never fires and the window would stay where the old screen put it. The window's own configuration
 * change does fire, and [onScreenChanged] is run after it, once the new screen's size and bars can
 * be read.
 *
 * [onLit] hears whether the control can be seen at all (the screen is on and the window is showing),
 * so its tick can rest while it cannot.
 */
internal class DockFrame(
    context: Context,
    private val onScreenChanged: () -> Unit,
    private val onLit: (Boolean) -> Unit = {},
) : FrameLayout(context) {
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        post { onScreenChanged() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        onLit(windowVisibility == VISIBLE && display?.state != Display.STATE_OFF)
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        onLit(windowVisibility == VISIBLE && screenState == SCREEN_STATE_ON)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        onLit(visibility == VISIBLE && display?.state != Display.STATE_OFF)
    }

    /**
     * Asks every view in the window to draw again. One view's own request is not enough when the
     * window stopped drawing: a view that already asked and was never drawn does not ask twice.
     */
    fun redraw() {
        fun all(v: View) {
            v.invalidate()
            if (v is ViewGroup) for (i in 0 until v.childCount) all(v.getChildAt(i))
        }
        all(this)
    }
}
