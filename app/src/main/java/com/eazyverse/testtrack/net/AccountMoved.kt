package com.eazyverse.testtrack.net

import android.os.Handler
import android.os.Looper
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The server saying this Google account's TestTrack account now signs in with another one.
 *
 * Heard when a sign-in is exchanged, also the silent one on a phone whose session the change ended.
 * The phone is signed out like [AccountGone], but everything waiting on it is kept: it is the same
 * member, who may sign in with the new Google account here or change back.
 */
object AccountMoved {
    const val CODE = "account_moved"

    /** Kept in memory only, and not a data class: [proof] is a sign-in token. */
    class Notice(
        /** The Google account that was refused. */
        val email: String,
        val name: String,
        val photo: String?,
        /** The refusal's details: `email` (the new one, partly hidden) and `undo_until`. */
        val details: Map<String, String>,
        /** The token that was refused, which is also what an undo is proven with while fresh. */
        val proof: String,
    )

    private val pending = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = pending.asStateFlow()

    /**
     * The rest of signing out, set by the activity. Null in a process with no screen, where only
     * the session goes: the next open is refused the same way and ends it properly.
     */
    @Volatile var onMoved: (() -> Unit)? = null

    private val main by lazy { Handler(Looper.getMainLooper()) }

    fun heard(notice: Notice) {
        pending.value = notice
        ApiSession.clear()
        Live.reset()
        val teardown = onMoved ?: return
        // At once, so a second caller waiting to exchange finds nobody and does not ask again.
        FirebaseAuth.getInstance().signOut()
        main.post(teardown)
    }

    /** Put away, or dealt with. */
    fun seen() {
        pending.value = null
    }
}
