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
import com.eazyverse.testtrack.data.AccountGoogle
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.Connectivity
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.GoogleAccount
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.data.sizedGooglePhoto
import com.eazyverse.testtrack.domain.ChangeRefusal
import com.eazyverse.testtrack.domain.FIXED_STAFF
import com.eazyverse.testtrack.domain.changeRefusal
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.sameEmail
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.AccountChangeIn
import com.eazyverse.testtrack.net.AccountProofsIn
import com.eazyverse.testtrack.net.AccountTokens
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.accountChange
import com.eazyverse.testtrack.net.accountCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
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
class AccountChangeViewModel : ViewModel() {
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
    private val lock = LockAsk()

    fun start(context: Context) {
        if (ui != null) return
        val app = context.applicationContext
        val opened = currentFace() ?: return run { ui = AccountChangeUi.NotPossible() }
        from = opened
        ui = AccountChangeUi.Loading(opened)
        job =
            viewModelScope.launch {
                AccountSwitch.settle(app)
                ui = opening(app)
            }
    }

    private suspend fun opening(context: Context): AccountChangeUi {
        val news = AccountSwitch.takeNews()
        val me = currentFace()?.also { from = it } ?: return AccountChangeUi.NotPossible()
        // Fresh, so a page that would only end in a refusal says so before any sign-in.
        val profile =
            try {
                if (ApiAuth.ensure(context)) Api.profile() else null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        val now = System.currentTimeMillis()
        openUndo = instantOf(profile?.accountUndoUntil)?.toEpochMilli()?.takeIf { it > now }
        val next = instantOf(profile?.accountNextAt)?.toEpochMilli()?.takeIf { it > now }
        return when (news?.first) {
            AccountSwitch.Settled.CHANGED ->
                AccountChangeUi.Done(AccountFace(news.second), openUndo, listOf(TesterGroups.current))
            AccountSwitch.Settled.NOT_CHANGED -> AccountChangeUi.Confirm(me, note = AccountNote.Failed())
            AccountSwitch.Settled.UNKNOWN ->
                AccountChangeUi.Confirm(me, note = if (Connectivity.isOnline(context)) AccountNote.NoAnswer else AccountNote.Offline)
            else ->
                when {
                    // Not reached, or not said: the steps, and the check answers.
                    profile == null -> AccountChangeUi.Confirm(me)
                    !profile.canChangeAccount || profile.accountFixed != null ->
                        AccountChangeUi.NotPossible(team = profile.accountFixed == FIXED_STAFF)
                    next != null -> AccountChangeUi.TooSoon(next, openUndo)
                    else -> AccountChangeUi.Confirm(me)
                }
        }
    }

    /**
     * The main button of the step that is showing, also as "Try again". Confirming the current account
     * takes the phone's own lock first: [askLock] shows it and [lockAnswered] goes on from there.
     */
    fun next(
        activity: Activity,
        askLock: (Intent) -> Unit,
    ) {
        if (job?.isActive == true) return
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
                    check(activity.applicationContext, now.from, account)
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
        ApiAuth.release()
    }

    private fun confirmCurrent(
        activity: Activity,
        step: AccountChangeUi.Confirm,
    ) {
        val context = activity.applicationContext
        job =
            viewModelScope.launch {
                ui = step.copy(note = null, busy = true)
                try {
                    val account = AccountGoogle.choose(activity)
                    if (!sameEmail(account.email, step.from.email)) {
                        ui = step.copy(note = AccountNote.WrongAccount(account.email, step.from.email), busy = false)
                        return@launch
                    }
                    current = Proof(AccountGoogle.proof(context, account.idToken))
                    val picked = chosen
                    when {
                        picked == null -> ui = AccountChangeUi.Choose(step.from)
                        // Chosen too long ago to be taken: asked for again.
                        chosenProof?.fresh != true -> ui = AccountChangeUi.Choose(step.from, picked.face())
                        unsure -> change(context)
                        else -> checkNow(context, step.from, picked)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "The account was not confirmed", e)
                    ui = step.copy(note = stepNote(context, e), busy = false)
                }
            }
    }

    private fun chooseNew(
        activity: Activity,
        step: AccountChangeUi.Choose,
    ) {
        val context = activity.applicationContext
        job =
            viewModelScope.launch {
                ui = step.copy(note = null, busy = true)
                try {
                    val account = AccountGoogle.choose(activity)
                    if (sameEmail(account.email, step.from.email)) {
                        chosen = null
                        chosenProof = null
                        ui = AccountChangeUi.Choose(step.from, note = AccountNote.SameAccount)
                        return@launch
                    }
                    chosenProof = Proof(AccountGoogle.proof(context, account.idToken))
                    chosen = account
                    when {
                        current == null -> ui = AccountChangeUi.Confirm(step.from, account.face(), AccountNote.TookTooLong)
                        unsure -> change(context)
                        else -> checkNow(context, step.from, account)
                    }
                } catch (e: Exception) {
                    if (e is CancellationException && e !is TimeoutCancellationException) throw e
                    Log.w(TAG, "The new account was not chosen", e)
                    ui = step.copy(note = stepNote(context, e), busy = false)
                }
            }
    }

    private fun check(
        context: Context,
        me: AccountFace,
        account: GoogleAccount,
    ) {
        job = viewModelScope.launch { checkNow(context, me, account) }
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
            val answer = Api.accountCheck(AccountProofsIn(old.token, new.token, userId()))
            val now = System.currentTimeMillis()
            val found =
                ChangeFacts(
                    crewsRunning = answer.crewsRunning,
                    closesEmpty = answer.closesEmpty,
                    closedTix = answer.closedTix,
                    undoUntil = now + TimeUnit.DAYS.toMillis(answer.undoDays.toLong()),
                    nextAt = now + TimeUnit.DAYS.toMillis(answer.waitDays.toLong()),
                )
            facts = found
            groups = answer.testerGroups
            ui = AccountChangeUi.Review(me, account.face(), found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A check changes nothing, so no answer is as good as a no.
            if (lost(e)) {
                ui = AccountChangeUi.Choose(me, account.face(), stepNote(context, e))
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
        AccountSwitch.takeNews()
        // Not the view model's scope: once sent it is seen through, page or no page.
        AccountSwitch.running =
            AppScope.main.launch {
                try {
                    val id = userId()
                    AccountChangeStore.begin(context, AccountChangeStore.Pending(id, me.email, account.email))
                    val tokens =
                        ApiAuth.changing {
                            val phone = Device.fingerprint(context).orEmpty()
                            val body = AccountChangeIn(old.token, new.token, id, phone, PushRepo.token())
                            askAgain { Api.accountChange(body) }.also {
                                AccountSwitch.apply(context, it, account)
                            }
                        }
                    done(context, account, found, tokens)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "The change did not finish", e)
                    changeFailed(context, me, account, found, e)
                }
            }
    }

    private fun done(
        context: Context,
        account: GoogleAccount,
        found: ChangeFacts,
        tokens: AccountTokens,
    ) {
        val undoUntil = instantOf(tokens.undoUntil)?.toEpochMilli() ?: found.undoUntil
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
        found: ChangeFacts,
        e: Exception,
    ) {
        val review = { note: AccountNote -> AccountChangeUi.Review(me, account.face(), found, note) }
        val noAnswer = lost(e)
        if (noAnswer || unsure) {
            // "Not changed" only on the server's word: its own answer for who this account is.
            val says =
                try {
                    Api.me().email
                } catch (c: CancellationException) {
                    throw c
                } catch (_: Exception) {
                    null
                }
            if (sameEmail(says, me.email)) {
                unsure = false
            } else {
                unsure = true
                // Refresh stays held: were it changed, a refused request would sign the phone out.
                ui =
                    if (e is ApiError && changeRefusal(e.status, e.code) == ChangeRefusal.TOOK_TOO_LONG) {
                        current = null
                        AccountChangeUi.Confirm(me, account.face(), AccountNote.TookTooLong)
                    } else {
                        review(if (Connectivity.isOnline(context)) AccountNote.NoAnswer else AccountNote.Offline)
                    }
                // Nobody left to try again: the next request finds out instead.
                if (gone) ApiAuth.release()
                return
            }
        }
        AccountChangeStore.end(context)
        ApiAuth.release()
        if (noAnswer) {
            ui = review(AccountNote.Failed())
        } else {
            refused(e as ApiError, review)
        }
    }

    /** A no from the server; [otherwise] is the step it is said over when it has no state of its own. */
    private fun refused(
        e: ApiError,
        otherwise: (AccountNote) -> AccountChangeUi,
    ) {
        val me = from ?: return
        val to = chosen?.face()
        ui =
            when (changeRefusal(e.status, e.code)) {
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
                    AccountChangeUi.Confirm(me, to, AccountNote.TookTooLong)
                }
                else -> otherwise(AccountNote.Failed(e.message))
            }
    }

    private suspend fun userId(): String = ApiSession.userId ?: Api.me().id

    private fun currentFace(): AccountFace? {
        val email = Session.email ?: return null
        val user = FirebaseAuth.getInstance().currentUser?.takeIf { sameEmail(it.email, email) }
        return AccountFace(email, user?.displayName.orEmpty(), sizedGooglePhoto(user?.photoUrl?.toString()))
    }

    private companion object {
        const val TAG = "AccountChange"
        const val FRESH_MS = 9 * 60 * 1000L
    }
}

/** The chosen account as a row shows it. */
internal fun GoogleAccount.face() = AccountFace(email, name, photo)
