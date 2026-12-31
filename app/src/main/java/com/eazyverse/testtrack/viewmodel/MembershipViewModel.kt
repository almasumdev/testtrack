package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.DebugOverrides
import com.eazyverse.testtrack.data.GateResult
import com.eazyverse.testtrack.data.GroupGate
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.net.FIRST_GROUP
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * What the testers group sheet shows. One value, so the sheet is one window whose inside changes.
 *
 * A failed check is its own face and never a [Join] or a [StillOut]: telling somebody who joined
 * an hour ago that they are not in the group is the answer most likely to make them give up.
 */
sealed interface GroupUi {
    /** Asking the server, in front of an action that needs the group. */
    data object Checking : GroupUi

    /** Not in the group (or not known yet): the way to join. [opened] once the group page was opened. */
    data class Join(
        val opened: Boolean,
    ) : GroupUi

    /** The way to join is still up and a check is running behind it. */
    data object Rechecking : GroupUi

    /** The server said yes. The sheet shows it for a moment, then closes. */
    data object Joined : GroupUi

    /** Checked again after a no, and the answer was still no. */
    data object StillOut : GroupUi

    /** The server could not be asked. [retrying] while another try is running. */
    data class Failed(
        val reason: String,
        val retrying: Boolean = false,
        /** A dropped connection, not a message the server sent. */
        val offline: Boolean = false,
    ) : GroupUi
}

/** What the view model needs from the outside: the account, the groups, the answer and where a yes is kept. */
internal interface GroupPort {
    val email: String?

    /** The key of the group new people are asked to join. */
    val current: String

    /** The keys of every group that is not retired. */
    val inUse: List<String>

    fun member(group: String): Boolean

    /** Ask the server which groups there are, so [current] and the addresses are up to date. */
    suspend fun refresh()

    /** The address of [group] is known, so the way to join can be shown at once. */
    fun hasAddress(group: String): Boolean

    /** [afterJoin]: this look follows the person acting on the join steps (not a gate, launch or quiet look). */
    suspend fun check(
        afterJoin: Boolean,
        group: String,
    ): GateResult

    fun saveMember(
        group: String,
        value: Boolean,
    )
}

/** The real thing. A yes reads as a no while the debug switch "Force not in testers group" is on. */
internal object LivePort : GroupPort {
    override val email: String? get() = Session.email
    override val current: String get() = TesterGroups.current
    override val inUse: List<String> get() = TesterGroups.inUse

    override fun member(group: String): Boolean = Session.isGroupMember(group)

    override suspend fun refresh() = TesterGroups.refresh()

    override fun hasAddress(group: String): Boolean = TesterGroups.emailOf(group).isNotEmpty()

    override suspend fun check(
        afterJoin: Boolean,
        group: String,
    ): GateResult = DebugOverrides.group(GroupGate.check(afterJoin, group))

    override fun saveMember(
        group: String,
        value: Boolean,
    ) = Session.updateMember(group, value)
}

/** The Checking face stays at least this long, so a fast answer does not flash by unread. */
internal const val CHECKING_HOLD_MS = 600L

/**
 * A dismiss that arrives this soon after the app came back from being away is the window settling,
 * not somebody putting the sheet away. See [MembershipViewModel.dismiss].
 */
internal const val DISMISS_GRACE_MS = 800L

/** Saved with the activity: the account the sheet was left open for while the group page is in front. */
private const val SAVED_WAITING = "group_sheet_waiting_for"

/** And the group that sheet was about. */
private const val SAVED_GROUP = "group_sheet_group"

/** And whether whoever opened it takes over after the group page. */
private const val SAVED_HAND_BACK = "group_sheet_hand_back"

/**
 * Which testers groups this account is on, and the one sheet that gets it there.
 *
 * Being on the group is what lets an owner add somebody to a closed test, so a review or a crew
 * test from outside it cannot be done properly. Signing in never opens the sheet. It is asked in
 * front of every action that needs it (see [require]), and from the places that are about joining
 * (see [startJoin]). Once the server says yes it is remembered on the phone and nobody is asked
 * again; a no is never remembered, so joining takes effect the next time anything is tapped.
 *
 * Each app is shared with one group, so the yes is kept per group key. Where something needs two
 * groups the sheet asks about one and then the other.
 *
 * Every check has an id. Only the newest check of the sheet that is open may change what it shows;
 * an older answer, or one that arrives after the sheet was closed, never lands in a sheet. A late
 * yes is still true, so it is kept on the phone quietly; a late no or failure is dropped.
 *
 * One per activity, so the sheet one button opens is the same one every other button opens.
 */
class MembershipViewModel internal constructor(
    private val port: GroupPort,
    private val injected: CoroutineScope?,
    private val holdMs: Long,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) : ViewModel() {
    /** What the framework builds, handing the activity's saved state so a killed process can come back to the sheet. */
    constructor(saved: SavedStateHandle) : this(LivePort, null, CHECKING_HOLD_MS, saved)

    private val scope: CoroutineScope get() = injected ?: viewModelScope

    /** On the group new people are asked to join. */
    val member: Boolean get() = port.member(port.current)
    val email: String get() = port.email.orEmpty()

    /** On any group in use. Not [member] with this means only on an older group, which the You tab says. */
    val memberOfAny: Boolean get() = port.inUse.any(port::member)

    /** What the sheet shows; null while it is closed. */
    var ui by mutableStateOf<GroupUi?>(null)
        private set

    /** The sheet is up. */
    val asking: Boolean get() = ui != null

    /** The key of the group the open sheet is about. */
    var group by mutableStateOf(FIRST_GROUP)
        private set

    /** The groups the sheet asks about after [group]. */
    private var later: List<String> = emptyList()

    private var pending: (() -> Unit)? = null

    /** The open sheet ends at the group page: whoever opened it does the looking after that. */
    private var handBack = false

    /** The group of a sheet that ended that way, until [takeHandBack]. */
    var handedBack by mutableStateOf<String?>(null)
        private set

    /** The groups the server said this account is not on, this run. A no is never kept on the phone. */
    private var out by mutableStateOf(emptySet<String>())
    private var outFor by mutableStateOf<String?>(null)
    private val outAt = HashMap<String, Long>()

    /** Sheetless looks on their way, so two askers of the same thing share one. */
    private val looks = HashMap<String, Deferred<GateResult>>()

    /**
     * The group page was opened and nothing has looked since. Kept in the saved state too: the phone
     * may end this process while the browser is in front, and the sheet must still be there, on the
     * same step, when the person comes back.
     */
    private var visited = false
        set(value) {
            field = value
            saved[SAVED_WAITING] = if (value) sheetFor else null
            saved[SAVED_GROUP] = if (value) group else null
            saved[SAVED_HAND_BACK] = if (value) handBack else null
        }

    /** The app is in the background (paused), so a dismiss now was not somebody's hand. */
    private var away = false

    /** When the app last came back from being away. */
    private var backAt: Long? = null

    /** A no has been shown (or the sheet opened on the way to join), so the next no is "still". */
    private var sawOut = false

    /** The account the open sheet was opened for. */
    private var sheetFor: String? = null

    /** The newest check of the open sheet. Anything with another id is old. */
    private var checkId = 0
    private val jobs: MutableSet<Job> = ConcurrentHashMap.newKeySet()
    private var quietJob: Job? = null
    private var quietFor: String? = null

    /** Whether the newest sheet check was an after-join one, so "Try again" on a failure repeats it as it was. */
    private var lastAfterJoin = false

    init {
        // Back after the process was ended while the group page was in front: the same sheet, on
        // the same step. The resume that follows looks again, as it does after any return.
        val waiting = saved.get<String>(SAVED_WAITING)
        if (waiting != null && sameAccount(waiting, port.email)) {
            sheetFor = waiting
            group = saved.get<String>(SAVED_GROUP) ?: FIRST_GROUP
            sawOut = true
            handBack = saved.get<Boolean>(SAVED_HAND_BACK) == true
            visited = true
            ui = GroupUi.Join(opened = true)
        } else if (waiting != null) {
            saved[SAVED_WAITING] = null
        }
    }

    /** Run [action] if this account is on every one of [groups]; otherwise check, and run it once it is. */
    fun require(
        groups: List<String> = listOf(port.current),
        action: () -> Unit,
    ) {
        val missing = missing(groups)
        // Signed out, the action leads to signing in first, and this runs again after that.
        if (missing.isEmpty() || port.email == null) {
            action()
            return
        }
        open(GroupUi.Checking, missing, sawOutAlready = false)
        pending = action
        runCheck(hold = true)
    }

    /**
     * From the places about joining: straight to the way to join, with a check running behind it.
     * A yes moves the sheet on; a no or a failure leaves it as it is. With the group's address not
     * known yet there is no way to join to show, so it looks first.
     *
     * With [handBack] the sheet closes when the person acts on the join steps, and [handedBack]
     * names the group for the caller to check.
     */
    fun startJoin(
        groups: List<String> = listOf(port.current),
        handBack: Boolean = false,
    ) {
        if (port.email == null) return
        val ask = missing(groups).ifEmpty { groups.take(1) }
        if (port.hasAddress(ask.first())) {
            open(GroupUi.Join(opened = false), ask, sawOutAlready = true)
            this.handBack = handBack
            runCheck(quiet = true)
        } else {
            open(GroupUi.Checking, ask, sawOutAlready = false)
            this.handBack = handBack
            runCheck(hold = true)
        }
    }

    /** The group handed back, once. */
    fun takeHandBack(): String? = handedBack.also { handedBack = null }

    /** This account is remembered to be on [group]. */
    fun isOn(group: String): Boolean = port.member(group)

    /**
     * The server said this account is not on [group], at [since] or later on the model's clock, and
     * no yes has come since.
     */
    fun knownOut(
        group: String,
        since: Long = Long.MIN_VALUE,
    ): Boolean = group in out && sameAccount(outFor, port.email) && !port.member(group) && (outAt[group] ?: since) >= since

    /**
     * Ask the server about [group] with no sheet. A yes is remembered, and a no is known for this
     * run. Null with nobody signed in, or when the account changed meanwhile.
     */
    suspend fun lookUp(
        group: String,
        afterJoin: Boolean = false,
    ): GateResult? {
        val who = port.email ?: return null
        val answer = fetch(who, group, afterJoin).await()
        if (!sameAccount(who, port.email)) return null
        keepOthers(answer)
        if (answer is GateResult.Member) port.saveMember(group, true)
        note(group, answer)
        return answer
    }

    private fun fetch(
        who: String,
        group: String,
        afterJoin: Boolean,
    ): Deferred<GateResult> {
        val key = "$who|$group|$afterJoin"
        looks[key]?.takeIf { it.isActive }?.let { return it }
        val look = scope.async { port.check(afterJoin, group) }
        looks[key] = look
        jobs += look
        look.invokeOnCompletion { jobs -= look }
        return look
    }

    /** Keep what an answer for the signed in account says about who is outside. */
    private fun note(
        asked: String,
        answer: GateResult,
    ) {
        if (!sameAccount(outFor, port.email)) {
            outFor = port.email
            out = emptySet()
        }
        if (answer is GateResult.NotMember) outAt[asked] = clock()
        when (answer) {
            is GateResult.NotMember -> out = out - answer.others + asked
            is GateResult.Member -> out = out - answer.others - asked
            is GateResult.Failed -> Unit
        }
    }

    /**
     * The server refused something because the account is not on [group]: the remembered yes is
     * forgotten and the way to join is shown, unless a sheet is up already.
     */
    fun refused(group: String) {
        port.saveMember(group, false)
        note(group, GateResult.NotMember(email))
        if (ui == null) startJoin(listOf(group))
    }

    /** On launch and after signing in, with no sheet: a yes is remembered, a no waits for the next action to say so. */
    fun quietly() {
        if (ui != null || port.email == null) return
        val who = port.email
        // One at a time, but a run for another account is dropped, not waited for.
        if (quietJob?.isActive == true) {
            if (quietFor == who) return
            cancelQuiet()
        }
        quietFor = who
        quietJob =
            scope.launch {
                port.refresh()
                val asked = port.current
                if (port.member(asked)) return@launch
                // The answer belongs to whoever asked. If the account changed meanwhile, saying
                // yes would hand the next account a membership it never proved, and [lookUp]
                // keeps nothing.
                if (sameAccount(who, port.email)) lookUp(asked)
            }
    }

    /** The silent check is dropped, so nothing it would have said is remembered. */
    fun cancelQuiet() {
        quietJob?.cancel()
        quietJob = null
        quietFor = null
    }

    /** Signed out: no check of any kind may outlive the account it was asked for. */
    fun signedOut() {
        cancelQuiet()
        jobs.forEach { it.cancel() }
        jobs.clear()
        handedBack = null
        out = emptySet()
        outFor = null
        close()
    }

    /** The signed in account is not the one the sheet was opened for: close it. */
    fun accountChanged() {
        if (ui != null && !sameAccount(sheetFor, port.email)) close()
    }

    /**
     * From "I already joined", "Check again" and "Try again", and after the group page. The first
     * two (and the return) are the person acting on the join steps, so they tell the server so. A
     * retry after a failure repeats the check that failed, with the same flag.
     */
    fun check() {
        if (handBack && (ui is GroupUi.Join || ui == GroupUi.StillOut)) {
            val about = group
            close()
            handedBack = about
            return
        }
        var afterJoin = true
        ui =
            when (val now = ui) {
                is GroupUi.Join, GroupUi.StillOut -> GroupUi.Rechecking
                is GroupUi.Failed -> {
                    if (now.retrying) return
                    afterJoin = lastAfterJoin
                    now.copy(retrying = true)
                }
                // Nothing to look again at, or a look already under way.
                else -> return
            }
        runCheck(afterJoin = afterJoin)
    }

    /**
     * "Open the group" was tapped. It only notes that the page is open (step one ticked); no check
     * starts until the app is back in front, see [returned].
     */
    fun openGroup() {
        if (ui == null) return
        visited = true
        if (ui is GroupUi.Join) ui = GroupUi.Join(opened = true)
    }

    /** The app left the foreground, for the group page or for anything else. */
    fun paused() {
        away = true
    }

    /**
     * The app is in front again. If the group page was opened from the sheet, look now: this is the
     * only place that check starts. Without that visit a resume does nothing.
     */
    fun returned() {
        if (away) {
            away = false
            backAt = clock()
        }
        if (!visited) return
        if (ui is GroupUi.Join || ui is GroupUi.StillOut) {
            visited = false
            check()
        }
    }

    /**
     * The sheet reports it was dismissed (swipe, Back, tap outside). True when that was somebody's
     * hand and the sheet is now closed. False when the app was in the background or had only just
     * come back: a window being torn down and rebuilt around the browser also reports a dismiss,
     * and acting on it would lose the sheet. The caller then shows the sheet again from [ui].
     */
    fun dismiss(): Boolean {
        if (ui == null) return true
        if (away || backAt?.let { clock() - it < DISMISS_GRACE_MS } == true) return false
        close()
        return true
    }

    /**
     * The Joined face has had its moment. True when another group is still to be asked about: the
     * same sheet goes on to it, and what was waiting goes on waiting.
     */
    fun advance(): Boolean {
        if (ui != GroupUi.Joined) return false
        val left = missing(later)
        if (left.isEmpty()) return false
        val then = pending
        open(GroupUi.Checking, left, sawOutAlready = false)
        pending = then
        runCheck(hold = true)
        return true
    }

    /**
     * The sheet is through: whatever was waiting on the check goes ahead. The sheet is already
     * gone when this is called. Only a yes that was shown and not closed runs anything.
     */
    fun proceed() {
        val then = pending.takeIf { ui == GroupUi.Joined && missing(later).isEmpty() }
        close()
        then?.invoke()
    }

    /**
     * Closed, by Not now, a swipe, a tap outside or Back, at any point. What was waiting is
     * forgotten. A check still running is not stopped: if it ends in a yes that is kept quietly,
     * and nothing is shown for it.
     */
    fun close() {
        // Whatever is in flight is old from here on.
        checkId++
        ui = null
        visited = false
        sawOut = false
        pending = null
        handBack = false
        later = emptyList()
        sheetFor = null
    }

    /** Those of [groups] this account is not remembered to be on, each once. */
    private fun missing(groups: List<String>): List<String> = groups.map { it.ifBlank { FIRST_GROUP } }.distinct().filterNot(port::member)

    private fun keepOthers(answer: GateResult) {
        val others =
            when (answer) {
                is GateResult.Member -> answer.others
                is GateResult.NotMember -> answer.others
                is GateResult.Failed -> emptySet()
            }
        others.forEach { port.saveMember(it, true) }
    }

    private fun open(
        first: GroupUi,
        groups: List<String>,
        sawOutAlready: Boolean,
    ) {
        checkId++
        visited = false
        group = groups.first()
        later = groups.drop(1)
        sawOut = sawOutAlready
        pending = null
        handBack = false
        sheetFor = port.email
        ui = first
    }

    /** One check for the open sheet. [hold] keeps the Checking face up, [quiet] shows nothing unless it is a yes, [afterJoin] is sent to the server. */
    private fun runCheck(
        hold: Boolean = false,
        quiet: Boolean = false,
        afterJoin: Boolean = false,
    ) {
        lastAfterJoin = afterJoin
        val id = ++checkId
        val who = port.email
        val asked = group
        val started = System.nanoTime()
        val job =
            scope.launch {
                val answer = port.check(afterJoin, asked)
                if (hold && id == checkId) {
                    val left = holdMs - (System.nanoTime() - started) / 1_000_000
                    if (left > 0) delay(left)
                }
                land(id, who, asked, answer, quiet)
            }
        jobs += job
        job.invokeOnCompletion { jobs -= job }
    }

    /** An answer arrived. */
    private fun land(
        id: Int,
        who: String?,
        asked: String,
        answer: GateResult,
        quiet: Boolean,
    ) {
        val live = id == checkId && ui != null
        if (!sameAccount(who, port.email)) {
            // Another account is signed in now; this answer was not about it, and keeps nothing.
            if (live) close()
            return
        }
        keepOthers(answer)
        note(asked, answer)
        if (!live) {
            // Closed or replaced meanwhile. A yes is still true; nothing is shown for it.
            if (answer is GateResult.Member) port.saveMember(asked, true)
            return
        }
        when (answer) {
            is GateResult.Member -> {
                port.saveMember(asked, true)
                ui = GroupUi.Joined
            }
            is GateResult.NotMember ->
                if (!quiet) {
                    port.saveMember(asked, false)
                    ui = if (sawOut) GroupUi.StillOut else GroupUi.Join(opened = visited)
                    sawOut = true
                }
            is GateResult.Failed -> if (!quiet) ui = GroupUi.Failed(answer.reason, offline = answer.offline)
        }
    }
}

/** The same account is still signed in as when a check began. Signed out is never the same. */
internal fun sameAccount(
    started: String?,
    now: String?,
): Boolean = started != null && started == now
