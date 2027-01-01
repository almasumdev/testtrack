package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.AuthRepo
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.VisitPictures
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Live
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * The TestTrack account behind this phone's Google account can become another one with nothing done
 * here: the team moves an account onto it, which ends the session this phone had. That one is made
 * again from Google's sign-in at once, and what depends on whose it is follows.
 */
object AccountFollow {
    /** For as long as the app is open. */
    suspend fun watch(context: Context) =
        coroutineScope {
            launch {
                ApiSession.signedInState.collect { signedIn ->
                    val busy = AccountSwitch.busy || MovedAccount.busy
                    if (endedHere(signedIn, ApiSession.userId, Session.email, busy)) {
                        carryOn { ApiAuth.ensureIfPossible(context) }
                    }
                }
            }
            launch {
                var before: String? = null
                ApiSession.account.collect { now ->
                    if (becameAnother(before, now, Session.email, AuthRepo.email)) {
                        // First, so pictures waiting under an earlier address are this one's.
                        AccountSwitch.seen(context)
                        Live.switched()
                        PushRepo.toServer(context)
                        VisitPictures.resume(context)
                    }
                    before = now
                }
            }
        }
}

/**
 * Runs [make] for a watcher that has to outlive it. The app also says "the session changed meanwhile"
 * with a [CancellationException] when nothing was cancelled, so only a real cancel goes on up.
 */
internal suspend fun carryOn(make: suspend () -> Unit) {
    try {
        make()
    } catch (_: CancellationException) {
        currentCoroutineContext().ensureActive()
    }
}

/**
 * Whether the server ended the session of somebody who is still signed in here. A sign-out of any kind
 * forgets [userId] too, and a change under way ([busy]) sees to its own session.
 */
internal fun endedHere(
    signedIn: Boolean,
    userId: String?,
    email: String?,
    busy: Boolean,
): Boolean = !signedIn && userId != null && email != null && !busy

/**
 * Whether the same Google account went from TestTrack account [before] to [now]. Not where the app's
 * address is still another than Google's: a sign-in is then on its way, and says so itself.
 */
internal fun becameAnother(
    before: String?,
    now: String?,
    email: String?,
    googleEmail: String?,
): Boolean = before != null && now != null && before != now && sameEmail(email, googleEmail)
