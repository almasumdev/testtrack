package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AccountChangeStore
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.domain.ChangeRefusal
import com.eazyverse.testtrack.domain.FIXED_STAFF
import com.eazyverse.testtrack.domain.NOT_CHANGED_CODES
import com.eazyverse.testtrack.domain.changeRefusal
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.AccountChangeIn
import com.eazyverse.testtrack.net.AccountMoved
import com.eazyverse.testtrack.net.AccountProofsIn
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Changing the Google account of the signed-in TestTrack account: confirm the one in use, choose
 * the new one, look, change.
 *
 * The page calls [start] when it opens, [next] from its main button and [close] when it is left
 * (never for a rotation). Both sign-ins are kept here in memory only.
 */
class AccountChangeViewModel internal constructor(
    private val port: AccountPort,
    private val switch: AccountSwitching,
    /** Where the steps run, and where a sent change does. */
    private val steps: CoroutineScope?,
    private val sending: CoroutineScope,
) : ViewModel() {
    /** What the framework builds. */
    constructor() : this(LiveAccount, AccountSwitch, null, AppScope.main)

    private val scope: CoroutineScope get() = steps ?: viewModelScope

    var ui by mutableStateOf<AccountChangeUi?>(null)
        private set

    private class Proof(
        val token: String,
    ) {
        private val at = SystemClock.elapsedRealtime()

        /** Older than this, the server would ask for a new sign-in. */
        val fresh: Boolean get() = SystemClock.elapsedRealtime() - at < FRESH_MS
    }

    private var from: AccountFace? = null
    private var current: Proof? = null
    private var chosen: GoogleAccount? = null
    private var chosenProof: Proof? = null
    private var facts: ChangeFacts? = null
    private var groups: List<String> = emptyList()

    /** Until when the last change can be undone, as the profile said when the page opened. */
    private var openUndo: Long? = null

    /** A change was sent and no answer says how it went: nothing may claim it did not happen. */
    private var unsure = false
    private var job: Job? = null
    private var gone = false

    /** The app is behind something else. */
    private var hidden = false
    private val lock = LockAsk()

    /** For the mail to support: the account in use. */
    val address: String get() = port.email ?: from?.email.orEmpty()

    fun start(context: Context) {
        if (ui != null) return
        val app = context.applicationContext
        val opened = port.face() ?: return run { ui = AccountChangeUi.NotPossible() }
        from = opened
        ui = AccountChangeUi.Loading(opened)
        job =
            scope.launch {
                switch.settle(app)
                ui = opening(app)
            }
    }

    /** The app went behind something else. With the outcome unknown nothing is held back there: [shown] asks on return. */
    fun hidden() {
        hidden = true
        if (unsure && ui !is AccountChangeUi.Working) port.release()
    }

    fun shown(context: Context) {
        val back = hidden
        hidden = false
        if (back && unsure && job?.isActive != true && ui !is AccountChangeUi.Working) lookAgain(context.applicationContext)
    }

    /** Asks what became of a change that got no answer. */
    private fun lookAgain(context: Context) {
        val me = from ?: return
        ui = AccountChangeUi.Loading(me, chosen?.face())
        job =
            scope.launch {
                port.release()
                switch.settle(context)
                ui = opening(context)
            }
    }

    /** The step to show once [AccountSwitching.settle] has run. */
    private suspend fun opening(context: Context): AccountChangeUi {
        val news = switch.takeNews()
        if (news?.first == Settled.SIGNED_OUT || AccountMoved.notice.value != null) return AccountChangeUi.SignedOut
        if (news?.first == Settled.UNKNOWN) {
            unsure = true
            return step(if (port.online(context)) AccountNote.NoAnswer else AccountNote.Offline)
        }
        unsure = false
        val me = port.face()?.also { from = it } ?: return AccountChangeUi.NotPossible()
        if (news?.first == Settled.NOT_CHANGED) return step(AccountNote.Failed())
        // Fresh, so a page that would only end in a refusal says so before any sign-in.
        val profile =
            try {
                if (port.ensure(context)) port.profile() else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        val now = System.currentTimeMillis()
        openUndo = instantOf(profile?.accountUndoUntil)?.toEpochMilli()?.takeIf { it > now }
        val next = instantOf(profile?.accountNextAt)?.toEpochMilli()?.takeIf { it > now }
        if (news?.first == Settled.CHANGED) {
            val to = chosen?.face()?.takeIf { sameEmail(it.email, news.second) } ?: AccountFace(news.second)
            val toJoin = if (facts == null) listOf(TesterGroups.current) else groups
            return AccountChangeUi.Done(to, openUndo ?: facts?.undoUntil, toJoin).also { forget() }
        }
        return when {
            // Not reached, or not said: the steps, and the check answers.
            profile == null -> AccountChangeUi.Confirm(me)
            !profile.canChangeAccount || profile.accountFixed != null ->
                AccountChangeUi.NotPossible(team = profile.accountFixed == FIXED_STAFF)
            next != null -> AccountChangeUi.TooSoon(next, openUndo)
            else -> AccountChangeUi.Confirm(me)
        }
    }

    /** [note] over the last look where one was reached, else over the first step. */
    private fun step(note: AccountNote): AccountChangeUi {
        val me = from ?: return AccountChangeUi.NotPossible()
        val to = chosen?.face() ?: return AccountChangeUi.Confirm(me, note = note)
        return facts?.let { AccountChangeUi.Review(me, to, it, note) } ?: AccountChangeUi.Confirm(me, to, note)
    }

    /**
     * The main button of the step that is showing, also as "Try again". Confirming the current account
     * takes the phone's own lock first: [askLock] shows it and [lockAnswered] goes on from there.
     */
    fun next(
        activity: Activity,
        askLock: (Intent) -> Unit,
    ) {
        if (job?.isActive == true || ui is AccountChangeUi.Working) return
        // Never sent again blind: first what became of the one with no answer.
        if (unsure) return lookAgain(activity.applicationContext)
        when (val now = ui) {
            is AccountChangeUi.Confirm -> {
                val screen = phoneLock(activity, tr(R.string.account_lock_title))
                if (screen == null) {
                    confirmCurrent(activity, now)
                } else if (lock.begin()) {
                    askLock(screen)
                }
            }
            is AccountChangeUi.Choose -> {
                val retry = now.note is AccountNote.Offline || now.note is AccountNote.Failed
                val account = chosen
                if (retry && account != null && current != null && chosenProof != null) {
                    job = scope.launch { checkNow(activity.applicationContext, now.from, account) }
                } else {
                    chooseNew(activity, now)
                }
            }
            is AccountChangeUi.Review -> change(activity.applicationContext)
            else -> Unit
        }
    }

    /** The phone's lock was passed, or put away, which leaves the page as it was. */
    fun lockAnswered(
        activity: Activity,
        passed: Boolean,
    ) {
        val on = lock.answered(passed)
        val step = ui as? AccountChangeUi.Confirm ?: return
        if (on && job?.isActive != true) confirmCurrent(activity, step)
    }

    /** The page was left. Ignored while the change is on its way. */
    fun close() {
        if (ui is AccountChangeUi.Working) return
        job?.cancel()
        forget()
        ui = null
    }

    override fun onCleared() {
        gone = true
        close()
    }

    private fun forget() {
        current = null
        chosen = null
        chosenProof = null
        facts = null
        groups = emptyList()
        unsure = false
        // Left with the outcome unknown: the next request finds out, and signs out if it did change.
        port.release()
    }

    private fun confirmCurrent(
        activity: Activity,
        step: AccountChangeUi.Confirm,
    ) {
        val context = activity.applicationContext
        job =
            scope.launch {
                ui = step.copy(note = null, busy = true)
                try {
                    val account = port.choose(activity)
                    if (!sameEmail(account.email, step.from.email)) {
                        ui = step.copy(note = AccountNote.WrongAccount(account.email, step.from.email), busy = false)
                        return@launch
                    }
                    current = Proof(port.proof(context, account.idToken))
                    val picked = chosen
                    when {
                        picked == null -> ui = AccountChangeUi.Choose(step.from)
                        // Chosen too long ago to be taken: asked for again.
                        chosenProof?.fresh != true -> ui = AccountChangeUi.Choose(step.from, picked.face())
                        else -> checkNow(context, step.from, picked)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "The account was not confirmed", e)
                    ui = step.copy(note = stepNote(e, port.online(context)), busy = false)
                }
            }
    }

    private fun chooseNew(
        activity: Activity,
        step: AccountChangeUi.Choose,
    ) {
        val context = activity.applicationContext
        job =
            scope.launch {
                ui = step.copy(note = null, busy = true)
                try {
                    val account = port.choose(activity)
                    if (sameEmail(account.email, step.from.email)) {
                        chosen = null
                        chosenProof = null
                        ui = AccountChangeUi.Choose(step.from, note = AccountNote.SameAccount)
                        return@launch
                    }
                    chosenProof = Proof(port.proof(context, account.idToken))
                    chosen = account
                    if (current == null) {
                        ui = AccountChangeUi.Confirm(step.from, account.face(), AccountNote.TookTooLong)
                    } else {
                        checkNow(context, step.from, account)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "The new account was not chosen", e)
                    ui = step.copy(note = stepNote(e, port.online(context)), busy = false)
                }
            }
    }

    private suspend fun checkNow(
        context: Context,
        me: AccountFace,
        account: GoogleAccount,
    ) {
        val old = current ?: return
        val new = chosenProof ?: return
        ui = AccountChangeUi.Loading(me, account.face())
        try {
            val answer = port.check(AccountProofsIn(old.token, new.token, userId()))
            val now = System.currentTimeMillis()
            val found =
                ChangeFacts(
                    crewsRunning = answer.crewsRunning,
                    closesEmpty = answer.closesEmpty,
                    closedTix = answer.closedTix,
                    undoUntil = now + TimeUnit.DAYS.toMillis(answer.undoDays.toLong()),
                    nextAt = now + TimeUnit.DAYS.toMillis(answer.waitDays.toLong()),
                    undoDays = answer.undoDays,
                )
            facts = found
            groups = answer.testerGroups
            ui = AccountChangeUi.Review(me, account.face(), found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A check changes nothing, so no answer is as good as a no.
            if (lost(e)) {
                ui = AccountChangeUi.Choose(me, account.face(), stepNote(e, port.online(context)))
            } else {
                refused(e as ApiError) { AccountChangeUi.Choose(me, account.face(), it) }
            }
        }
    }

    private fun change(context: Context) {
        val me = from ?: return
        val account = chosen ?: return
        val found = facts ?: return
        val old = current ?: return
        val new = chosenProof ?: return
        ui = AccountChangeUi.Working(me, account.face(), found)
        // Anything found about an earlier try is out of date now.
        switch.takeNews()
        // Not the view model's scope: once sent it is seen through, page or no page.
        switch.running =
            sending.launch {
                var id: String? = null
                try {
                    val mine = userId().also { id = it }
                    AccountChangeStore.begin(context, AccountChangeStore.Pending(mine, me.email, account.email))
                    val tokens =
                        port.changing {
                            val body = AccountChangeIn(old.token, new.token, mine, port.phone(context), port.pushToken())
                            port.patience.askAgain(onLost = { unsure = true }) { port.change(body, it) }.also {
                                switch.apply(context, it, account)
                            }
                        }
                    done(context, account, found, tokens)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "The change did not finish", e)
                    changeFailed(context, me, account, id, found, e)
                }
            }
    }

    private fun done(
        context: Context,
        account: GoogleAccount,
        found: ChangeFacts,
        /** Null where it was found out later, by signing in. */
        tokens: AccountTokens?,
    ) {
        val undoUntil = instantOf(tokens?.undoUntil)?.toEpochMilli() ?: found.undoUntil
        AccountChangeStore.end(context)
        val toJoin = groups
        // Not listed as one to join: already on it.
        if (TesterGroups.current !in toJoin) Session.updateMember(TesterGroups.current, true)
        forget()
        ui = AccountChangeUi.Done(account.face(), undoUntil, toJoin)
    }

    private suspend fun changeFailed(
        context: Context,
        me: AccountFace,
        account: GoogleAccount,
        userId: String?,
        found: ChangeFacts,
        e: Exception,
    ) {
        val review = { note: AccountNote -> AccountChangeUi.Review(me, account.face(), found, note) }
        var why = e
        if (unsure) {
            when (made(me, account, e)) {
                true ->
                    try {
                        if (switch.signIn(context, account, userId)) return done(context, account, found, tokens = null)
                        // Another TestTrack account: signed out, and nothing claimed.
                        why = IllegalStateException()
                    } catch (c: CancellationException) {
                        throw c
                    } catch (x: Exception) {
                        if (lost(x)) return stayUnsure(context, review)
                        why = x
                    }
                false -> Unit
                null -> return stayUnsure(context, review)
            }
            unsure = false
        }
        AccountChangeStore.end(context)
        port.release()
        when {
            !lost(why) -> refused(why as ApiError, review)
            port.online(context) -> ui = review(AccountNote.Failed())
            else -> ui = review(AccountNote.Offline)
        }
    }

    /** Whether a change that had no answer was made, by how [e] ended the asking. Null while nobody says. */
    private suspend fun made(
        me: AccountFace,
        account: GoogleAccount,
        e: Exception,
    ): Boolean? {
        if (e is ApiError && !lost(e)) {
            // The account no longer signs in with the old Google account, which is what the change does.
            if (refusal(e) == ChangeRefusal.WRONG_ACCOUNT) return true
            if (e.code in NOT_CHANGED_CODES) return false
        }
        // The server's own word for who this session is. A change ends every session, so any answer is a no.
        val says =
            try {
                port.me().email
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                return null
            }
        return if (sameEmail(says, account.email)) true else false.takeIf { sameEmail(says, me.email) }
    }

    /** Nothing may say it was not changed. Refresh stays held: were it changed, a refused request would sign the phone out. */
    private fun stayUnsure(
        context: Context,
        review: (AccountNote) -> AccountChangeUi,
    ) {
        ui = review(if (port.online(context)) AccountNote.NoAnswer else AccountNote.Offline)
        // Nobody left to try again: the next request finds out instead.
        if (gone || hidden) port.release()
    }

    private fun refusal(e: ApiError): ChangeRefusal = changeRefusal(e.status, e.code, e.key)

    /** A no from the server; [otherwise] is the step it is said over when it has no state of its own. */
    private fun refused(
        e: ApiError,
        otherwise: (AccountNote) -> AccountChangeUi,
    ) {
        val me = from ?: return
        val to = chosen?.face()
        ui =
            when (refusal(e)) {
                ChangeRefusal.TOO_SOON -> AccountChangeUi.TooSoon(instantOf(e.details["next_at"])?.toEpochMilli(), openUndo)
                ChangeRefusal.NOT_POSSIBLE -> AccountChangeUi.NotPossible(team = e.details["reason"] == FIXED_STAFF)
                ChangeRefusal.SAME_ACCOUNT -> {
                    chosen = null
                    chosenProof = null
                    AccountChangeUi.Choose(me, note = AccountNote.SameAccount)
                }
                ChangeRefusal.IN_USE -> {
                    chosenProof = null
                    AccountChangeUi.Choose(me, to, AccountNote.AlreadyUsed)
                }
                ChangeRefusal.TOOK_TOO_LONG -> {
                    current = null
                    // Not said which of the two it was.
                    if (e.status == 401) chosenProof = null
                    AccountChangeUi.Confirm(me, to, AccountNote.TookTooLong)
                }
                ChangeRefusal.LIMITED -> otherwise(AccountNote.Limited(e.message))
                else -> otherwise(AccountNote.Failed(e.message))
            }
    }

    private suspend fun userId(): String = port.userId ?: port.me().id

    private companion object {
        const val TAG = "AccountChange"
        const val FRESH_MS = 9 * 60 * 1000L
    }
}

/** The chosen account as a row shows it. */
internal fun GoogleAccount.face() = AccountFace(email, name, photo)
