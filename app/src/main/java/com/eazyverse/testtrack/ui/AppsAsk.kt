package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/**
 * A sheet that lists your apps, asked for with a tap. A sheet opens once, with everything in it, so
 * while nothing is known about the apps yet it waits and the button that was tapped shows [waiting].
 * My apps is read before anybody taps, so that is for the first seconds of a new phone.
 */
@Stable
internal class AppsAsk {
    var open by mutableStateOf(false)
        private set

    /** Asked for, and the apps are not known yet. */
    var waiting by mutableStateOf(false)
        private set

    fun ask(known: Boolean) {
        open = open || known
        waiting = !open
    }

    /** Closed, or not wanted any more. */
    fun close() {
        open = false
        waiting = false
    }
}

/** The [AppsAsk] of one sheet. [known] is read as state, and opens it once it is true. */
@Composable
internal fun rememberAppsAsk(known: () -> Boolean): AppsAsk {
    val ask = remember { AppsAsk() }
    val now by rememberUpdatedState(known)
    LaunchedEffect(ask.waiting) {
        if (!ask.waiting) return@LaunchedEffect
        snapshotFlow { now() }.first { it }
        ask.ask(known = true)
    }
    return ask
}
