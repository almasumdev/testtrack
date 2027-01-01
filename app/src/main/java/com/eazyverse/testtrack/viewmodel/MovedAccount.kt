package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.sizedGooglePhoto
import com.eazyverse.testtrack.domain.ChangeRefusal
import com.eazyverse.testtrack.domain.changeRefusal
import com.eazyverse.testtrack.domain.movedFacts
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountUndoIn
import com.eazyverse.testtrack.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

/**
 * The sign-in side of a changed Google account: what a refused sign-in says, and changing back. See
 * [MovedAccount], the one the app uses.
 */
open class AccountUndoing internal constructor(
    private val port: AccountPort,
    private val switch: AccountSwitching,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var ui by mutableStateOf<MovedUi?>(null)
        private set

    /** The old account as picked just now, and the sign-in that proves it. Memory only, and set together. */
    private var picked: Pair<GoogleAccount, String>? = null

    /** The refusal [ui] is about. */
    private var shown: AccountMoved.Notice? = null

    /** The TestTrack account being changed back, where this phone knows it. */
    private var userId: String? = null

    /** This try reached the point of sending the undo. */
    private var sent = false

    /** The address an undo was sent with that no answer came to: it may have been done. */
    private var lostWith: String? = null
    private var job: Job? = null

    /** A change back is on its way, and decides itself what becomes of the session. */
    internal val busy: Boolean get() = job?.isActive == true

    /** Changing back from a phone that is signed in asks for the phone's own lock first, as changing does. */
    internal val asksLock: Boolean
        get() = (ui as? MovedUi.CanChangeBack)?.let { port.signedIn || it.account.email.isEmpty() } == true

    init {
        scope.launch { AccountMoved.notice.collect { show(it) } }
    }

    /** Called by a sign-in that was refused, so changing back takes one tap. */
    internal fun hold(account: GoogleAccount?) {
        val notice = AccountMoved.notice.value
        show(notice)
        picked = if (account != null && notice != null && sameEmail(account.email, notice.email)) account to notice.proof else null
    }

    /** "Sign in with" the new address was pressed, and [chosen] is not that one. Nobody was signed in. */
    internal fun notThatOne(chosen: String) {
        val step = ui
        ui =
            when (step) {
                is MovedUi.CanChangeBack -> step.copy(note = AccountNote.WrongAccount(chosen, step.signInWith))
                is MovedUi.Over -> step.copy(note = AccountNote.WrongAccount(chosen, step.signInWith))
                else -> step
            }
    }

    private fun show(notice: AccountMoved.Notice?) {
        // A change back under way, or done and not yet read, is not overwritten.
        if (job?.isActive == true || ui is MovedUi.ChangedBack) return
        if (notice == null) {
            // Put away: whatever is asked for on the You page stays.
            if (shown != null) ui = null
            shown = null
            return
        }
        if (notice !== shown) {
            forget()
            shown = notice
            userId = notice.userId
        }
        val facts = movedFacts(notice.details, clock())
        val account = AccountFace(notice.email, notice.name, sizedGooglePhoto(notice.photo))
        val until = facts.undoUntil
        val to = notice.changedTo.orEmpty()
        ui =
            when {
                facts.canChangeBack && until != null -> MovedUi.CanChangeBack(account, facts.movedTo, until, signInWith = to)
                facts.undone -> MovedUi.Undone(account, facts.movedTo)
                else -> MovedUi.Over(account, facts.movedTo, until, signInWith = to)
            }
    }

    /**
     * "Change it back" on a phone that is still signed in, until [undoUntil]. The old account is not
     * known here, so its address is left empty and Google is asked for it.
     */
    fun ask(undoUntil: Long) {
        if (ui != null || job?.isActive == true) return
        forget()
        userId = port.userId
        ui = MovedUi.CanChangeBack(AccountFace(""), movedTo = "", undoUntil)
    }

    /** The sheet was put away, or another account signed in. */
    fun dismiss() {
        if (job?.isActive == true) return
        forget()
        shown = null
        ui = null
        AccountMoved.seen()
    }

    private fun forget() {
        picked = null
        userId = null
        lostWith = null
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
            scope.launch {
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
        port.load(context)
        var askedAgain = false
        while (true) {
            val (account, proof) =
                picked ?: run {
                    askedAgain = true
                    pick(activity, context, step) ?: return
                }
            try {
                send(context, account, proof)
                return done(step, account)
            } catch (e: ApiError) {
                if (lost(e)) throw e
                if (refusal(e) == ChangeRefusal.TOOK_TOO_LONG && !askedAgain) {
                    picked = null
                } else if (undone(context, account, e)) {
                    return done(step, account)
                } else {
                    throw e
                }
            }
        }
    }

    /** Google's chooser. Null when the account picked is not the one that was changed, which the sheet then says. */
    private suspend fun pick(
        activity: Activity,
        context: Context,
        step: MovedUi.CanChangeBack,
    ): Pair<GoogleAccount, String>? {
        val account = port.choose(activity)
        val not =
            when {
                step.account.email.isEmpty() -> AccountNote.SameAccount.takeIf { sameEmail(account.email, port.email) }
                sameEmail(account.email, step.account.email) -> null
                else -> AccountNote.WrongAccount(account.email, step.account.email)
            }
        if (not != null) {
            ui = step.copy(busy = false, note = not)
            return null
        }
        return (account to port.proof(context, account.idToken)).also { picked = it }
    }

    private suspend fun send(
        context: Context,
        account: GoogleAccount,
        proof: String,
    ) {
        val body = AccountUndoIn(proof, port.phone(context), port.pushToken(), userId)
        sent = true
        val ask =
            suspend {
                val tokens = port.patience.askAgain(onLost = { lostWith = account.email }) { port.undo(body, it) }
                // Whatever was still asked about an earlier change is answered by this.
                AccountChangeStore.end(context)
                switch.apply(context, tokens, account)
            }
        // This phone's own session ends with the undo: nothing may notice before the new one is in.
        if (port.signedIn) port.changing(ask) else ask()
    }

    /**
     * [e] refused an undo that was sent before with no answer. True when that one did go through, and
     * this phone is now signed in with [account]; what cannot be found out is thrown as no answer.
     */
    private suspend fun undone(
        context: Context,
        account: GoogleAccount,
        e: ApiError,
    ): Boolean {
        val with = lostWith ?: return false
        port.release()
        if (port.signedIn && sessionStands()) {
            // An undo ends every session, this one too. Google's sign-in is left as it is.
            lostWith = null
            return false
        }
        // Only the account it was sent with can have been changed back.
        if (refusal(e) != ChangeRefusal.UNDO_OVER || !sameEmail(with, account.email)) return false
        AccountChangeStore.end(context)
        try {
            if (switch.signIn(context, account, userId)) return true
        } catch (x: ApiError) {
            // Still refused as changed, so it was not.
            if (x.code == AccountMoved.CODE) return false
            throw x
        }
        // Which account it is about stays known, for the next try.
        picked = null
        lostWith = null
        throw OtherAccount()
    }

    /** Whether the server still takes this phone's session. No answer to that is thrown. */
    private suspend fun sessionStands(): Boolean =
        try {
            port.me()
            true
        } catch (e: ApiError) {
            if (e.status != 401) throw e
            false
        }

    private fun done(
        step: MovedUi.CanChangeBack,
        account: GoogleAccount,
    ) {
        port.release()
        forget()
        ui = MovedUi.ChangedBack(if (step.account.email.isEmpty()) account.face() else step.account)
        AccountMoved.seen()
    }

    private fun failed(
        context: Context,
        step: MovedUi.CanChangeBack,
        e: Exception,
    ) {
        // Held while the undo was on its way from a signed-in phone. If it did go through, the next
        // request finds out, and signs this phone out.
        port.release()
        val unnamed = step.account.email.isEmpty()
        val online = port.online(context)
        if (e is OtherAccount) {
            ui = step.copy(busy = false, note = AccountNote.Failed())
            return
        }
        if (e !is ApiError || lost(e)) {
            val note =
                when {
                    !sent -> stepNote(e, online)
                    // Sent, and no answer: it may have gone through.
                    online -> AccountNote.NoAnswer
                    else -> AccountNote.Offline
                }
            ui = step.copy(busy = false, note = note)
            return
        }
        val refusal = refusal(e)
        if (refusal == ChangeRefusal.UNDO_OVER && (!unnamed || clock() >= step.undoUntil)) {
            // Ruled out for another reason while the time still runs: then there is no date to name.
            ui = MovedUi.Over(step.account, step.movedTo, step.undoUntil.takeIf { clock() >= it }, step.signInWith)
            return
        }
        val note =
            when (refusal) {
                ChangeRefusal.UNDO_OVER -> AccountNote.NotTheOldAccount
                ChangeRefusal.WRONG_ACCOUNT -> if (unnamed) AccountNote.NotTheOldAccount else AccountNote.Failed(e.message)
                ChangeRefusal.TOOK_TOO_LONG -> AccountNote.TookTooLong
                ChangeRefusal.LIMITED -> AccountNote.Limited(e.message)
                else -> AccountNote.Failed(e.message)
            }
        // Another account, or the same one signed in to again.
        if (note == AccountNote.NotTheOldAccount || note == AccountNote.TookTooLong) picked = null
        ui = step.copy(busy = false, note = note)
    }

    private fun refusal(e: ApiError): ChangeRefusal = changeRefusal(e.status, e.code, e.key)

    /** Signing in after a lost answer led to another TestTrack account, so this phone is signed out. */
    private class OtherAccount : Exception()

    private companion object {
        const val TAG = "MovedAccount"
    }
}

/**
 * One for the whole app: the refusal can come from a silent sign-in with no sheet open, so [ui]
 * turning non-null is what opens it.
 */
object MovedAccount : AccountUndoing(LiveAccount, AccountSwitch, AppScope.main)
