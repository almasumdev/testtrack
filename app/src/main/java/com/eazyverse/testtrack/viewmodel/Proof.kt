package com.eazyverse.testtrack.viewmodel

import android.os.SystemClock

/** A Google sign-in made just now, kept in memory only. */
internal class Proof(
    val token: String,
) {
    private val at = SystemClock.elapsedRealtime()

    /** Older than this, the server would ask for a new sign-in. */
    val fresh: Boolean get() = SystemClock.elapsedRealtime() - at < FRESH_MS

    private companion object {
        const val FRESH_MS = 9 * 60 * 1000L
    }
}
