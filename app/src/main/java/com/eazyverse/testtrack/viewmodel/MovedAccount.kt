package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.data.AccountGoogle
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.sizedGooglePhoto
import com.eazyverse.testtrack.domain.ChangeRefusal
import com.eazyverse.testtrack.domain.changeRefusal
import com.eazyverse.testtrack.domain.movedFacts
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountUndoIn
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.accountUndo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/**
 * The sign-in side of a changed Google account, one for the whole app: the refusal can come from a
 * silent sign-in with no sheet open, so [ui] turning non-null is what opens it.
 */
object MovedAccount {
    var ui by mutableStateOf<MovedUi?>(null)
        private set

    /** The Google sign-in of the refused account, when the person made it just now. Memory only. */
    private var google: GoogleAccount? = null

    /** This try reached the point of sending the undo. */
    private var sent = false

    /** An undo was sent and no answer says how it went. */
    private var unsure = false
    private var job: Job? = null

    init {
        AppScope.main.launch { AccountMoved.notice.collect { show(it) } }
    }

    /** Called by a sign-in that was refused, so changing back takes one tap. */
    internal fun hold(account: GoogleAccount?) {
        google = account
        show(AccountMoved.notice.value)
    }

    private fun show(notice: AccountMoved.Notice?) {
        // A change back under way, or done and not yet read, is not overwritten.
        if (job?.isActive == true || ui is MovedUi.ChangedBack) return
        ui =
            notice?.let {
                val facts = movedFacts(it.details, System.currentTimeMillis())
                val account = AccountFace(it.email, it.name, sizedGooglePhoto(it.photo))
                val until = facts.undoUntil
                if (facts.canChangeBack && until != null) {
                    MovedUi.CanChangeBack(account, facts.movedTo, until)
                } else {
                    MovedUi.Over(account, facts.movedTo, until)
                }
            }
    }

    /** The sheet was put away, or another account signed in. */
    fun dismiss() {
        if (job?.isActive == true) return
        google = null
        unsure = false
        ui = null
        AccountMoved.seen()
    }

    /** "Change it back". */
    fun changeBack(activity: Activity) {
        val step = ui as? MovedUi.CanChangeBack ?: return
        if (job?.isActive == true) return
        val context = activity.applicationContext
        ui = step.copy(busy = true, note = null)
        sent = false
        // Not a view model's scope: once sent it is seen through, sheet or no sheet.
        job =
            AppScope.main.launch {
                try {
                    undo(activity, context, step)
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "Changing back did not finish", e)
                    failed(context, step, e)
                }
            }
    }

    private suspend fun undo(
        activity: Activity,
        context: Context,
        step: MovedUi.CanChangeBack,
    ) {
        ApiSession.load(context)
        var account = google
        var proof = account?.let { AccountMoved.notice.value?.proof }
        var askedAgain = false
        while (true) {
            if (account == null || proof == null) {
                val picked = AccountGoogle.choose(activity)
                if (!sameEmail(picked.email, step.account.email)) {
                    ui = step.copy(busy = false, note = AccountNote.WrongAccount(picked.email, step.account.email))
                    return
                }
                account = picked
                google = picked
                proof = AccountGoogle.proof(context, picked.idToken)
                askedAgain = true
            }
            try {
                val body = AccountUndoIn(proof, Device.fingerprint(context).orEmpty(), PushRepo.token())
                sent = true
                val tokens = askAgain { Api.accountUndo(body) }
                AccountSwitch.apply(context, tokens, account)
                done(step)
                return
            } catch (e: ApiError) {
                if (lost(e)) throw e
                when {
                    changeRefusal(e.status, e.code) == ChangeRefusal.TOOK_TOO_LONG && !askedAgain -> proof = null
                    // The answer that was lost may have been a yes: the old account signs in if so.
                    unsure && signsIn(context, account) -> return done(step)
                    else -> throw e
                }
            }
        }
    }

    private suspend fun signsIn(
        context: Context,
        account: GoogleAccount,
    ): Boolean =
        try {
            AccountGoogle.signInApp(account.idToken)
            ApiAuth.authenticate(context)
            AccountSwitch.onPhone(context, account.email)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    private fun done(step: MovedUi.CanChangeBack) {
        google = null
        unsure = false
        ui = MovedUi.ChangedBack(step.account)
        AccountMoved.seen()
    }

    private fun failed(
        context: Context,
        step: MovedUi.CanChangeBack,
        e: Exception,
    ) {
        val note =
            when {
                e is ApiError && !lost(e) ->
                    when (changeRefusal(e.status, e.code)) {
                        ChangeRefusal.UNDO_OVER -> null
                        ChangeRefusal.TOOK_TOO_LONG -> AccountNote.TookTooLong.also { google = null }
                        else -> AccountNote.Failed(e.message)
                    }
                // Sent, and no answer: it may have gone through.
                sent && lost(e) ->
                    stepNote(context, e).let {
                        unsure = true
                        if (it == AccountNote.Offline) it else AccountNote.NoAnswer
                    }
                else -> stepNote(context, e)
            }
        ui =
            if (note == null) {
                MovedUi.Over(step.account, step.movedTo, step.undoUntil)
            } else {
                step.copy(busy = false, note = note)
            }
    }

    private const val TAG = "MovedAccount"
}
