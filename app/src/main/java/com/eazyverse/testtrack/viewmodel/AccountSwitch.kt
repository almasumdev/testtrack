package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.data.AccountGoogle
import com.eazyverse.testtrack.data.AccountRekey
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.Connectivity
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.StalledException
import com.eazyverse.testtrack.domain.answerLost
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Putting the phone on the account a change or an undo ended on, and finding out after a process death. */
object AccountSwitch {
    /** How a change that the last process left unfinished turned out. */
    enum class Settled { NOTHING, CHANGED, NOT_CHANGED, SIGNED_OUT, UNKNOWN }

    /** A change on its way, which [settle] waits for rather than asks about. */
    internal var running: Job? = null

    private val settling = Mutex()
    private var news: Pair<Settled, String>? = null

    /**
     * Keeps what the phone holds under an address in step with the signed-in account's. Called
     * whenever the address changes, and at launch, so there is something to compare with later.
     */
    fun seen(context: Context) {
        val email = Session.email ?: return
        val id = ApiSession.userId ?: return
        AccountRekey.seen(context, id, email)?.let { CrewFeedbackUploads.rekey(it, email) }
    }

    /** The server changed the account: the session, Google and what is kept here follow. */
    internal suspend fun apply(
        context: Context,
        tokens: AccountTokens,
        /** The Google account it is on now, as picked on this phone. */
        account: GoogleAccount,
    ) {
        // Never cleared first: it is the same member, and their kept data stays.
        ApiSession.remember(Tokens(tokens.accessToken, tokens.refreshToken, tokens.expiresIn))
        ApiAuth.release()
        AccountGoogle.signInApp(account.idToken)
        onPhone(context, account.email)
        AppScope.main.launch { PushRepo.toServer(context) }
    }

    /** One step with nothing waited on in between, so no screen sees half of it. */
    internal fun onPhone(
        context: Context,
        email: String,
    ) {
        // The old address's yes says nothing about the new one; it is asked again quietly.
        Session.forgetMembership()
        Session.updateEmail(email)
        seen(context)
    }

    /**
     * A change that was on its way when the process ended: asks the server what is true now. Runs
     * at launch and when the page opens. [takeNews] hands the page what it found.
     */
    suspend fun settle(context: Context) =
        settling.withLock {
            running?.join()
            AccountGoogle.sweep(context)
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
        ApiSession.load(context)
        if (ApiSession.userId.let { it != null && it != pending.userId }) return Settled.NOTHING
        if (!ApiSession.signedIn && FirebaseAuth.getInstance().currentUser == null) return Settled.SIGNED_OUT
        val alive = if (ApiSession.signedIn) ApiAuth.alive() ?: return Settled.UNKNOWN else false
        // Ended on the server: signing in again with Google says why, and [AccountMoved] shows it.
        if (!alive && !ApiAuth.ensure(context)) {
            return if (AccountMoved.notice.value != null) Settled.SIGNED_OUT else Settled.UNKNOWN
        }
        val now = Api.me().email
        return when {
            sameEmail(now, pending.to) -> {
                val app = FirebaseAuth.getInstance()
                if (!sameEmail(app.currentUser?.email, now)) app.signOut()
                // The address as picked here, which is how the rest of the phone writes it.
                if (!sameEmail(Session.email, now)) onPhone(context, pending.to)
                Settled.CHANGED
            }
            sameEmail(now, pending.from) -> Settled.NOT_CHANGED
            else -> Settled.NOTHING
        }
    }
}

/** A failed call that may still have been carried out. */
internal fun lost(e: Exception): Boolean = e !is ApiError || answerLost(e.status, e.code)

/** [call] again, with the same proofs, while no answer comes. */
internal suspend fun <T> askAgain(call: suspend () -> T): T {
    for (wait in listOf(1_000L, 2_000L, 4_000L)) {
        try {
            return call()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!lost(e)) throw e
            delay(wait)
        }
    }
    return call()
}

/** The note for a Google step that did not finish, or for a call with no answer that changed nothing. */
internal fun stepNote(
    context: Context,
    e: Exception,
): AccountNote =
    when (sortSignInFailure(e) { !Connectivity.isOnline(context) }) {
        SignInUi.Cancelled -> AccountNote.ChooserClosed
        SignInUi.NoAccount -> AccountNote.NoGoogleAccount
        SignInUi.Offline -> AccountNote.Offline
        // Only our own sentence about Google staying silent; otherwise the screen's usual line.
        is SignInUi.Failed -> AccountNote.Failed((e as? StalledException)?.message)
        else -> AccountNote.Failed()
    }
