package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.util.Log
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.data.AccountRekey
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.StalledException
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.ApiSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How a change that was left with no answer turned out. */
enum class Settled { NOTHING, CHANGED, NOT_CHANGED, SIGNED_OUT, UNKNOWN }

/** Putting the phone on the account a change or an undo ended on, and finding out how one ended. */
open class AccountSwitching internal constructor(
    private val port: AccountPort,
) {
    /** A change on its way, which [settle] waits for rather than asks about. */
    internal var running: Job? = null

    private val settling = Mutex()
    private var news: Pair<Settled, String>? = null

    /** The server changed the account: the session, Google and what is kept here follow. */
    internal suspend fun apply(
        context: Context,
        tokens: AccountTokens,
        /** The Google account it is on now, as picked on this phone. */
        account: GoogleAccount,
    ) {
        // Never cleared first: it is the same member, and their kept data stays.
        port.remember(tokens)
        port.release()
        port.signInApp(account.idToken)
        port.moveTo(context, account.email)
        port.tellPush(context)
    }

    /**
     * An ordinary sign-in with [account], for a change whose answer was lost and that must have been
     * made. False, and signed out, when it turned out to be another account than [userId].
     */
    internal suspend fun signIn(
        context: Context,
        account: GoogleAccount,
        userId: String?,
    ): Boolean {
        // The held swap would have this sign-in wait on tokens that are gone.
        port.release()
        try {
            failing {
                port.signInApp(account.idToken)
                port.authenticate(context)
            }
        } catch (e: Exception) {
            port.undoHalfSignIn()
            throw e
        }
        if (userId != null && port.userId != userId) {
            Log.w(TAG, "Signed in to another account than the changed one")
            port.signOut()
            return false
        }
        port.moveTo(context, account.email)
        port.tellPush(context)
        return true
    }

    /**
     * A change with no answer, or on its way when the process ended: asks the server what is true now.
     * Runs at launch, when the page opens and from its "Try again". [takeNews] hands the page what it found.
     */
    suspend fun settle(context: Context) =
        settling.withLock {
            running?.join()
            port.sweep(context)
            val pending = AccountChangeStore.pending(context) ?: return@withLock
            val found =
                try {
                    find(context, pending)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Settled.UNKNOWN
                }
            if (found != Settled.UNKNOWN) AccountChangeStore.end(context)
            news = found to pending.to
        }

    /** What [settle] found and the new address it was about, once. */
    internal fun takeNews(): Pair<Settled, String>? = news.also { news = null }

    private suspend fun find(
        context: Context,
        pending: AccountChangeStore.Pending,
    ): Settled {
        port.load(context)
        if (port.userId.let { it != null && it != pending.userId }) return Settled.NOTHING
        if (!port.signedIn && port.googleEmail == null) return Settled.SIGNED_OUT
        val alive = if (port.signedIn) port.alive() ?: return Settled.UNKNOWN else false
        // Ended on the server: signing in again with Google says why, and [AccountMoved] shows it.
        if (!alive && !port.ensure(context)) {
            return if (AccountMoved.notice.value != null) Settled.SIGNED_OUT else Settled.UNKNOWN
        }
        val now = port.me().email
        return when {
            sameEmail(now, pending.to) -> {
                if (!sameEmail(port.googleEmail, now)) port.signOutGoogle()
                // The address as picked here, which is how the rest of the phone writes it.
                if (!sameEmail(port.email, now)) port.moveTo(context, pending.to)
                Settled.CHANGED
            }
            sameEmail(now, pending.from) -> Settled.NOT_CHANGED
            else -> Settled.NOTHING
        }
    }

    /**
     * At launch, after [settle]: signed in here, but Google's sign-in is gone or on another account,
     * as after a change that ended half way. Our own session would work until its tokens lapse, then
     * have nothing to renew them with, or the wrong account. Quiet, and tried again at the next launch.
     */
    suspend fun followGoogle(context: Context) {
        port.load(context)
        val email = port.email ?: return
        if (sameEmail(port.googleEmail, email)) return
        val token =
            try {
                port.silent(context, email)
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                Log.w(TAG, "No quiet Google sign-in", e)
                null
            }
        // Signed out, changed or put right by somebody else while Google was asked.
        if (!sameEmail(port.email, email) || sameEmail(port.googleEmail, email)) return
        if (token != null) {
            port.signInApp(token)
        } else if (port.googleEmail != null && port.online(context)) {
            // Better none than another account's, which the next exchange would sign this phone in to.
            port.signOutGoogle()
        }
    }

    private companion object {
        const val TAG = "AccountSwitch"
    }
}

object AccountSwitch : AccountSwitching(LiveAccount) {
    /**
     * Keeps what the phone holds under an address in step with the signed-in account's. Called
     * whenever the address changes, and at launch, so there is something to compare with later.
     */
    fun seen(context: Context) {
        val email = Session.email ?: return
        val id = ApiSession.userId ?: return
        AccountRekey.seen(context, id, email)?.let { CrewFeedbackUploads.rekey(it, email) }
    }
}

/** The note for a Google step that did not finish, or for a call with no answer that changed nothing. */
internal fun stepNote(
    e: Exception,
    online: Boolean,
): AccountNote =
    when (sortSignInFailure(e) { !online }) {
        SignInUi.Cancelled -> AccountNote.ChooserClosed
        SignInUi.NoAccount -> AccountNote.NoGoogleAccount
        SignInUi.Offline -> AccountNote.Offline
        // Only our own sentence about Google staying silent; otherwise the screen's usual line.
        is SignInUi.Failed -> AccountNote.Failed((e as? StalledException)?.message)
        else -> AccountNote.Failed()
    }
