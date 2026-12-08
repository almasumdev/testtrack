package com.eazyverse.testtrack.ui

import androidx.compose.runtime.mutableStateMapOf

/** Where the closed tiles are kept between starts: one yes or no per place id (HowToPlace). */
internal interface SpotStore {
    fun isGone(id: String): Boolean

    /** Must be on disk when this returns (a commit, not a later apply). */
    fun markGone(id: String)
}

/**
 * Which how-to tiles are closed. One entry per place id: closing one id writes that id and no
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

    /**
     * Saves that [id]'s tile is closed, right now, without touching what the screen reads: the tile
     * can still play its collapse, and a close is never lost if the app dies or the screen leaves
     * before the collapse ends. Follow with [close] once the collapse is over.
     */
    fun persist(id: String) {
        store.markGone(id)
    }

    /** Closes the tile for [id] for good: saved, and gone from what the screen reads. */
    fun close(id: String) {
        persist(id)
        gone[id] = true
    }
}
