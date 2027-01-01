package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.GateResult
import com.eazyverse.testtrack.data.GroupMoveStore
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.domain.GroupAnswer
import com.eazyverse.testtrack.domain.JoinFact
import com.eazyverse.testtrack.domain.MoveAppFacts
import com.eazyverse.testtrack.domain.MoveMoment
import com.eazyverse.testtrack.domain.MoveOpening
import com.eazyverse.testtrack.domain.MoveStep
import com.eazyverse.testtrack.domain.isNewOpen
import com.eazyverse.testtrack.domain.moveList
import com.eazyverse.testtrack.domain.moveMoment
import com.eazyverse.testtrack.domain.moveOpening
import com.eazyverse.testtrack.domain.moveTarget
import com.eazyverse.testtrack.domain.olderGroups
import com.eazyverse.testtrack.domain.undoneSteps
import com.eazyverse.testtrack.ui.AppEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class MovePhase { NONE, ASK, CONFIRM, AT_SHEET, CHECKING, NOT_FOUND, COULD_NOT, DONE }

private const val SAVED_PHASE = "group_move_phase"
private const val SAVED_ACCOUNT = "group_move_account"
private const val SAVED_APPS = "group_move_apps"
private const val SAVED_OLDER = "group_move_older"
private const val SAVED_LEFT = "group_move_left"
private const val SAVED_OPENS = "group_move_opens"

/**
 * The dialog that asks people to join the new testers group and, after the switch, owners to add it
 * to their apps, and the reminders that follow the same facts. See `domain/GroupMove.kt`.
 *
 * One per activity. The activity tells it when it comes and goes ([appStarted], [appStopped]) and the
 * screen that hosts the dialog gives it the two models it reads ([attach]). It never polls: the
 * group and the apps are read once an app open and after the person's own trip to Google.
 */
class GroupMoveViewModel(
    private val saved: SavedStateHandle,
) : ViewModel() {
    private var membership by mutableStateOf<MembershipViewModel?>(null)
    private var apps by mutableStateOf<AppsViewModel?>(null)
    private var context: Context? = null
    private var store: GroupMoveStore? = null

    private var phaseState by mutableStateOf(MovePhase.entries.firstOrNull { it.name == saved.get<String>(SAVED_PHASE) } ?: MovePhase.NONE)
    private var phase: MovePhase
        get() = phaseState
        set(value) {
            phaseState = value
            saved[SAVED_PHASE] = value.name
        }

    private var accountState by mutableStateOf(saved.get<String>(SAVED_ACCOUNT))

    /** The account [phase] belongs to. */
    private var account: String?
        get() = accountState
        set(value) {
            accountState = value
            saved[SAVED_ACCOUNT] = value
        }

    /** The apps the open dialog has listed, so one that moves stays on it as done. */
    private var listed by mutableStateOf(saved.get<ArrayList<String>>(SAVED_APPS)?.toSet().orEmpty())

    /**
     * The server has said this account is on a group older than [target]. Read once as the dialog
     * opens, so nothing comes or goes in it while it is up.
     */
    private var onOlder by mutableStateOf(saved.get<Boolean>(SAVED_OLDER) == true)

    /**
     * Counts app opens, so each one is looked at once; the Crew tab chooses its tab once for each too.
     * Saved, so a process restored within the same open keeps its number.
     */
    var opens by mutableIntStateOf(saved.get<Int>(SAVED_OPENS) ?: 0)
        private set
    private var openedAt = Long.MIN_VALUE
    private var begun = false

    /** The account this open may show the dialog to; null once decided, or signed out or new at the start. */
    private var mayOpenFor: String? = null

    private var watching = false
    private var checking: Job? = null

    /** Whether this open knows yet if the dialog has something to ask. What else may come waits for it. */
    var answer by mutableStateOf(GroupAnswer.SETTLED)
        private set

    // ------------------------------------------------------------ what the screens read

    /** The group people are moved to, or null when there is nothing to ask. Its address is in [TesterGroups]. */
    val target: String? get() = moveTarget(TesterGroups.current, TesterGroups.inUse)

    val moment: MoveMoment? get() = target?.let { moveMoment(it, TesterGroups.current) }

    /** The server said this account is not on [target]. For reminders: a stopped dialog does not clear it. */
    val joinNeeded: Boolean
        get() {
            val group = target ?: return false
            return Session.signedIn && membership?.knownOut(group) == true
        }

    /** The apps still to be given the new group, after the switch. For reminders too. */
    val appsToMove: List<AppEntry>
        get() {
            if (!Session.signedIn || moment != MoveMoment.AFTER) return emptyList()
            return apps?.apps.orEmpty().filter { facts(it).toMove }
        }

    /** By what the phone remembers, the dialog may come in this open. Readable before [attach]. */
    fun mayCome(
        context: Context,
        members: MembershipViewModel,
    ): Boolean {
        val group = target ?: return false
        val email = Session.email ?: return false
        if (answer != GroupAnswer.WAITING) return false
        val memory = (store ?: GroupMoveStore(context).also { store = it }).read(email, group)
        // On the group already: only its finished face, or an app still to be moved, is left.
        return if (members.isOn(
                group,
            )
        ) {
            (memory.seen && !memory.finishedShown) || appsToMove.isNotEmpty()
        } else {
            !memory.silences(MoveStep.JOIN)
        }
    }

    val ui: GroupMoveUi
        get() {
            val group = target ?: return GroupMoveUi.Hidden
            val email = Session.email
            val members = membership ?: return GroupMoveUi.Hidden
            // Never on top of the Join sheet.
            if (email == null || email != account || members.asking) return GroupMoveUi.Hidden
            val moment = moment ?: return GroupMoveUi.Hidden
            return when (phase) {
                MovePhase.NONE, MovePhase.AT_SHEET -> GroupMoveUi.Hidden
                MovePhase.ASK -> askUi(members, group, moment)
                MovePhase.CONFIRM -> GroupMoveUi.ConfirmStop(askUi(members, group, moment))
                MovePhase.CHECKING -> GroupMoveUi.Checking(lines(listed), moment, onOlder)
                MovePhase.NOT_FOUND -> GroupMoveUi.NotFound(email)
                MovePhase.COULD_NOT -> GroupMoveUi.CouldNotCheck
                MovePhase.DONE -> GroupMoveUi.Done(lines(listed + memory(email, group)?.apps.orEmpty()), moment, onOlder)
            }
        }

    // ------------------------------------------------------------ the activity

    /** The activity came forward. A rotation and a quick return are not a new open: whether this is one. */
    fun appStarted(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val fresh = isNewOpen(saved.get<Long>(SAVED_LEFT) ?: processLeftAt, now, begun)
        begun = true
        saved[SAVED_LEFT] = null
        processLeftAt = null
        if (!fresh) return false
        openedAt = monotonicMs()
        // Not in the same open as onboarding or signing in.
        mayOpenFor = Session.email.takeIf { Session.onboardingDone }
        answer = if (mayOpenFor == null) GroupAnswer.SETTLED else GroupAnswer.WAITING
        opens++
        saved[SAVED_OPENS] = opens
        return true
    }

    /** The activity is going away, or its state is about to be saved. */
    fun appStopped() {
        val now = SystemClock.elapsedRealtime()
        saved[SAVED_LEFT] = now
        processLeftAt = now
    }

    /** Hand over the two models the facts come from. Safe to call on every composition of the host. */
    fun attach(
        context: Context,
        membership: MembershipViewModel,
        apps: AppsViewModel,
    ) {
        this.context = context.applicationContext
        if (store == null) store = GroupMoveStore(context)
        if (this.membership !== membership) this.membership = membership
        if (this.apps !== apps) this.apps = apps
        if (watching) return
        watching = true
        viewModelScope.launch { snapshotFlow { opens to Session.email }.collectLatest { learn(it.second) } }
        viewModelScope.launch {
            snapshotFlow {
                val members = this@GroupMoveViewModel.membership
                listOf(
                    phase,
                    members?.handedBack,
                    members?.asking,
                    target?.let { members?.isOn(it) },
                    appsToMove.size,
                    appsKnown,
                )
            }.collect { follow() }
        }
    }

    // ------------------------------------------------------------ what the dialog does

    /** It is on the screen. Remembered only now: one that never had its turn is asked at the next open. */
    fun shown() {
        val group = target ?: return
        val email = account ?: return
        val before = memory(email, group) ?: return
        val now =
            when (phase) {
                MovePhase.ASK -> before.shown(listed)
                MovePhase.DONE -> before.finish()
                else -> return
            }
        if (now != before) store?.write(email, group, now)
    }

    /** "Join group" and "Join again": the Join sheet for [target], which hands back after Google. */
    fun join() {
        if (phase != MovePhase.ASK && phase != MovePhase.CONFIRM && phase != MovePhase.NOT_FOUND) return
        val group = target ?: return
        val members = membership ?: return
        if (members.isOn(group)) {
            settle()
            return
        }
        phase = MovePhase.AT_SHEET
        members.takeHandBack()
        members.startJoin(listOf(group), handBack = true)
    }

    /** "Open app page": the app to navigate to. The dialog stays away until the next open. */
    fun openApp(): String? {
        val id = appsToMove.firstOrNull()?.id ?: return null
        later()
        return id
    }

    /** "Later", and "OK" on the finished face. */
    fun later() {
        // A check on its way runs out: a yes is still worth keeping.
        phase = MovePhase.NONE
    }

    /** "Don't show again": asks first, saves nothing. */
    fun ask() {
        if (phase == MovePhase.ASK) phase = MovePhase.CONFIRM
    }

    /** "Stop showing". */
    fun confirmStop() {
        if (phase != MovePhase.CONFIRM) return
        val group = target ?: return
        val email = account ?: return
        val moment = moment ?: return
        // What the dialog shows as to do.
        val join = if (membership?.isOn(group) == true) JoinFact.IN else JoinFact.OUT
        val steps = undoneSteps(moment, join, appsToMove.isNotEmpty())
        store?.let { it.write(email, group, it.read(email, group).stop(steps, moment)) }
        phase = MovePhase.NONE
    }

    /** Back from "Stop showing this?". */
    fun back() {
        if (phase == MovePhase.CONFIRM) phase = MovePhase.ASK
    }

    /** Back gesture or a tap outside. */
    fun dismiss() {
        if (phase == MovePhase.CONFIRM) back() else later()
    }

    /** "Check again" and "Try again". */
    fun checkAgain() {
        if (phase == MovePhase.NOT_FOUND || phase == MovePhase.COULD_NOT) check()
    }

    // ------------------------------------------------------------ the rules at work

    /** After the switch the apps have to have been read, for this account, before anything is said. */
    private val appsKnown: Boolean get() = moment != MoveMoment.AFTER || (Session.email != null && apps?.answeredFor == Session.email)

    private fun facts(app: AppEntry) = MoveAppFacts(app.id, app.verified, app.live, TesterGroups.isBehind(app.testerGroup), app.crew?.state)

    private fun lines(ids: Set<String>): List<MoveApp> {
        val model = apps
        if (moment != MoveMoment.AFTER || model == null) return emptyList()
        return moveList(model.apps.map(::facts), ids).mapNotNull { (id, done) -> model.byId(id)?.let { MoveApp(it, done) } }
    }

    /** As this open has it: a no from before it does not count, so a failed check opens nothing. */
    private fun joinFact(
        members: MembershipViewModel,
        group: String,
    ): JoinFact =
        when {
            members.isOn(group) -> JoinFact.IN
            members.knownOut(group, since = openedAt) -> JoinFact.OUT
            else -> JoinFact.UNKNOWN
        }

    private fun memory(
        email: String,
        group: String,
    ) = store?.read(email, group)

    private fun askUi(
        members: MembershipViewModel,
        group: String,
        moment: MoveMoment,
    ) = GroupMoveUi.Ask(members.isOn(group), lines(listed), moment, onOlder)

    private fun list(ids: Set<String>) {
        listed = ids
        saved[SAVED_APPS] = ArrayList(ids)
    }

    /** One look at the group and the apps, for each app open and each account. */
    private suspend fun learn(email: String?) {
        if (account != null && account != email) drop()
        if (email == null) {
            answer = GroupAnswer.SETTLED
            return
        }
        answer = look(email)
    }

    /** [learn] for somebody signed in. Says whether it found out. */
    private suspend fun look(email: String): GroupAnswer {
        TesterGroups.refresh()
        val group = target ?: return GroupAnswer.SETTLED
        val members = membership ?: return GroupAnswer.FAILED
        // The launch's own quiet check may have answered already.
        if (!members.isOn(group) && !members.knownOut(group, since = openedAt)) members.lookUp(group)
        if (moment == MoveMoment.AFTER) readApps(email)

        val fact = joinFact(members, group)
        val found = if (fact == JoinFact.UNKNOWN) GroupAnswer.FAILED else GroupAnswer.SETTLED
        if (mayOpenFor != email) return found
        mayOpenFor = null
        if (phase != MovePhase.NONE || members.asking) return found
        val moment = moment ?: return found
        val memory = memory(email, group) ?: return found
        val pending = appsToMove.map { it.id }
        val readNow = moment == MoveMoment.BEFORE || (appsKnown && (apps?.answeredAt ?: 0L) >= openedAt)
        when (moveOpening(moment, fact, readNow, pending.isNotEmpty(), memory)) {
            MoveOpening.ASK -> {
                begin(email, group, members)
                show()
            }
            MoveOpening.FINISHED -> {
                begin(email, group, members)
                phase = MovePhase.DONE
            }
            MoveOpening.NOTHING -> Unit
        }
        return found
    }

    /** The dialog is about to open for [email], with nothing of an earlier one. */
    private fun begin(
        email: String,
        group: String,
        members: MembershipViewModel,
    ) {
        account = email
        list(emptySet())
        onOlder = olderGroups(group, TesterGroups.inUse).any(members::isOn)
        saved[SAVED_OLDER] = onOlder
    }

    private suspend fun readApps(email: String) {
        val model = apps ?: return
        val context = context ?: return
        if (model.answeredFor == email && model.answeredAt >= openedAt) return
        if (!model.reading) model.load(context)
        snapshotFlow { model.reading }.first { !it }
    }

    private fun show() {
        list(listed + appsToMove.map { it.id })
        phase = MovePhase.ASK
    }

    /** Joined: on to what is left, or to the finished face once, for somebody who has seen the dialog. */
    private fun settle() {
        val group = target
        val email = account
        if (group == null || email == null) {
            phase = MovePhase.NONE
            return
        }
        val memory = memory(email, group)
        when {
            appsToMove.isNotEmpty() -> show()
            appsKnown && memory?.seen == true && !memory.finishedShown -> phase = MovePhase.DONE
            else -> phase = MovePhase.NONE
        }
    }

    /** The facts or the phase moved: take the hand back from the sheet, or finish an open dialog. */
    private fun follow() {
        val members = membership ?: return
        val group = target ?: return
        if (account != Session.email) return
        when (phase) {
            MovePhase.AT_SHEET ->
                if (members.handedBack == group) {
                    members.takeHandBack()
                    check()
                } else if (!members.asking) {
                    // The sheet was closed: joined there, or put away without going to Google.
                    if (members.isOn(group)) settle() else phase = MovePhase.NONE
                }
            // The process was ended during a check.
            MovePhase.CHECKING -> if (checking?.isActive != true) check()
            MovePhase.ASK, MovePhase.CONFIRM ->
                if (members.isOn(group) && appsKnown && appsToMove.isEmpty()) settle()
            else -> Unit
        }
    }

    private fun check() {
        val group = target
        val email = Session.email
        val members = membership
        if (group == null || email == null || members == null) {
            phase = MovePhase.NONE
            return
        }
        phase = MovePhase.CHECKING
        checking?.cancel()
        checking =
            viewModelScope.launch {
                val from = monotonicMs()
                val answer = members.lookUp(group, afterJoin = true)
                if (moment == MoveMoment.AFTER) readApps(email)
                delay(CHECKING_HOLD_MS - (monotonicMs() - from))
                if (phase != MovePhase.CHECKING) return@launch
                when {
                    members.isOn(group) -> settle()
                    answer is GateResult.NotMember -> phase = MovePhase.NOT_FOUND
                    else -> phase = MovePhase.COULD_NOT
                }
            }
    }

    /** Another account, or none: nothing of the last one stays. */
    private fun drop() {
        checking?.cancel()
        phase = MovePhase.NONE
        account = null
        list(emptySet())
    }

    private companion object {
        /** When the activity last went away, for one closed by Back while the process lived on. */
        var processLeftAt: Long? = null
    }
}

/** The clock [AppsViewModel.answeredAt] is read on. */
internal fun monotonicMs(): Long = System.nanoTime() / 1_000_000
