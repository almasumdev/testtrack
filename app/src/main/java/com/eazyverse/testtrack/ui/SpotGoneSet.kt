package com.eazyverse.testtrack.ui

import androidx.compose.runtime.mutableStateMapOf

/** Where the closed tiles are kept between starts: one yes or no per chapter id. */
internal interface SpotStore {
    fun isGone(id: String): Boolean

    fun markGone(id: String)
}

/**
 * Which how-to tiles are closed. One entry per chapter id: closing one id writes that id and no
 * other, so the other tiles stay open. [gone] is observable in the app (a composable that reads
 * [isGone] re-reads when [close] changes it); a plain map does for a test.
 */
internal class SpotGoneSet(
    private val store: SpotStore,
    ids: Collection<String>,
    private val gone: MutableMap<String, Boolean> = mutableStateMapOf(),
) {
    init {
        ids.forEach { if (store.isGone(it)) gone[it] = true }
    }

    fun isGone(id: String): Boolean = gone[id] == true

    /** Closes the tile for [id] for good. */
    fun close(id: String) {
        store.markGone(id)
        gone[id] = true
    }
}
