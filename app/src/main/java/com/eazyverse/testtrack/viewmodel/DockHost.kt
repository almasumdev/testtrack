package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.content.res.Configuration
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
 */
internal class DockFrame(
    context: Context,
    private val onScreenChanged: () -> Unit,
) : FrameLayout(context) {
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        post { onScreenChanged() }
    }
}
