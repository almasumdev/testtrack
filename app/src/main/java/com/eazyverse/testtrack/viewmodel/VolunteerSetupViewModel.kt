package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CantStart
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiVolunteerSetup
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant

/** Saved with the page: the seats they went to Play for and came back without, and the one they are out for now. */
private const val SAVED_TRIED = "setup_tried"
private const val SAVED_OUT_FOR = "setup_out_for"

/** A setup that could not start: which crew, why, and until when for a wait. */
data class StartRefusal(
    val crewName: String,
    val why: CantStart,
    val until: Instant? = null,
    /** The setup already open, to go to instead. */
    val setupId: String? = null,
)

/**
 * A volunteer spot being set up: starting it, saying what is installed, and how it ends. See
 * `domain/VolunteerSetup.kt` for what the page makes of it.
 *
 * One for the Crew tab and the setup's own page, so the card on the Open tab and the page never
 * say different things. Every rule and every count is the server's; this only tells it what is on
 * the phone, whenever that may have changed, and it confirms the volunteer by itself.
 */
class VolunteerSetupViewModel internal constructor(
    private val saved: SavedStateHandle,
    private val port: SetupPort,
) : ViewModel() {
    constructor(saved: SavedStateHandle) : this(saved, LiveSetupPort)

    /** The newest answer about the setup that is open, or was opened last; null before the first. */
    var setup by mutableStateOf<VolunteerSetup?>(null)
        private set

    /** The setup the server says this account does not have, or no longer; null while there is none. */
    var goneId by mutableStateOf<String?>(null)
        private set

    /** The first read of the page's setup failed, with nothing to show meanwhile. */
    var failed by mutableStateOf(false)
        private set

    /** The server is being told what is on the phone. */
    var checking by mutableStateOf(false)
        private set
    var offline by mutableStateOf(false)
        private set
    var otherPhone by mutableStateOf(false)
        private set
    private var answers by mutableIntStateOf(0)
    private var groupTried by mutableStateOf(false)

    /** The crew a setup is being started for. */
    var starting by mutableStateOf<String?>(null)
        private set
    var refusal by mutableStateOf<StartRefusal?>(null)
        private set
    var reporting by mutableStateOf(false)
        private set
    var givingBack by mutableStateOf(false)
        private set

    private var tried by mutableStateOf(saved.get<ArrayList<String>>(SAVED_TRIED).orEmpty().toSet())

    /** The person asked for a look that is on its way, so a refusal of it is said. The page's own looks stay quiet. */
    private var tapped = false

    private var outFor: String?
        get() = saved[SAVED_OUT_FOR]
        set(value) {
            saved[SAVED_OUT_FOR] = value
        }

    /** They are back from Play for this seat: the next look says whether it worked. */
    private var backFrom: String? = null

    private var reading: Job? = null

    /** Something changed while a look was on its way, so one more follows it. */
    private var again = false

    /** Counts the answers asked for, so an older one never lands over a newer. */
    private var asks = 0

    /** The setup with what [copy] says of this phone, for the page; null before the first answer. */
    fun view(copy: (String) -> PhoneCopy): SetupView? =
        setup?.let { now ->
            SetupView(
                setup = now,
                phone = now.apps.associate { it.packageName to copy(it.packageName) },
                tried = tried,
                checking = checking,
                offline = offline,
                otherPhone = otherPhone,
                answers = answers,
                groupTried = groupTried,
            )
        }

    private fun keep(
        context: Context,
        answer: ApiVolunteerSetup,
        /** It has just been started, here or brought here. */
        started: Boolean = false,
    ) {
        val fresh = answer.toSetup()
        // Also one found open that this phone never heard it had started: its answer was lost.
        val watch = fresh.open && (started || setup?.id != fresh.id)
        // With none here yet, the seats saved before the process ended are this one's: kept.
        if (setup != null && setup?.id != fresh.id) forget()
        setup = fresh
        goneId = null
        failed = false
        if (!fresh.open) {
            port.over(context, fresh.id)
        } else if (watch) {
            port.watch(context, answer)
        }
    }

    /** The server has no setup [id] for this account: nothing of it may go on showing as open. */
    private fun lost(
        context: Context,
        id: String,
    ) {
        if (setup?.id == id) {
            setup = null
            keepTried(emptySet())
            outFor = null
            backFrom = null
        }
        goneId = id
        port.over(context, id)
    }

    private fun forget() {
        reading?.cancel()
        reading = null
        checking = false
        offline = false
        otherPhone = false
        again = false
        tapped = false
        answers = 0
        groupTried = false
        setup = null
        keepTried(emptySet())
        outFor = null
        backFrom = null
    }

    private fun keepTried(seats: Set<String>) {
        tried = seats
        saved[SAVED_TRIED] = ArrayList(seats)
    }

    /** The page of setup [id] is open: show it, reading it first unless it is here already. */
    fun open(
        context: Context,
        id: String,
    ) {
        val app = context.applicationContext
        if (setup?.id == id) {
            // Here already: coming on screen looks at the phone by itself, see [returned]. One of another
            // phone is never looked at, so only reading it again says that it has ended.
            if (otherPhone) read(app, id) { port.read(id) }
            return
        }
        if (setup != null) forget()
        failed = false
        goneId = null
        read(app, id) { port.read(id) }
    }

    /** The Crew tab shows and the list names an open setup [id]: learn its apps and look at the phone. */
    fun peek(
        context: Context,
        id: String,
    ) {
        if (setup?.id == id) look(context) else read(context.applicationContext, id) { port.current() }
    }

    /** The server changed something about it, such as an app added to the crew: read it again. */
    fun reread(context: Context) {
        val now = setup ?: return
        if (!now.open || checking) return
        read(context.applicationContext, now.id, thenLook = false) { port.read(now.id) }
    }

    private fun read(
        context: Context,
        id: String,
        thenLook: Boolean = true,
        call: suspend () -> ApiVolunteerSetup?,
    ) {
        val mine = ++asks
        reading?.cancel()
        reading =
            viewModelScope.launch {
                try {
                    val answer = call() ?: return@launch
                    if (mine != asks) return@launch
                    keep(context, answer)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    if (mine != asks) return@launch
                    if (e.status == 404) lost(context, id) else failed = true
                } catch (_: Exception) {
                    if (mine == asks) failed = true
                }
                if (thenLook && mine == asks && setup?.open == true) look(context)
            }
    }

    /**
     * Say what is on the phone now. The rows count an install at once; the server's answer settles
     * it, and confirms the volunteer when everything is in. [asked] for a look the person tapped for.
     */
    fun look(
        context: Context,
        asked: Boolean = false,
    ) {
        val now = setup ?: return
        if (!now.open || otherPhone) return
        if (asked) tapped = true
        if (checking) {
            again = true
            return
        }
        val app = context.applicationContext
        val phone = port.phoneId(app) ?: return
        val mine = ++asks
        checking = true
        viewModelScope.launch {
            try {
                val here = port.installs(app, now.apps)
                settleReturn(here.map { it.seatId })
                val answer = port.check(now.id, phone, here)
                if (mine == asks && setup?.id == now.id) {
                    keep(app, answer)
                    offline = false
                    answers++
                    tapped = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (mine == asks && setup?.id == now.id) refusedLook(app, now.id, e)
            } catch (_: Exception) {
                if (mine == asks && setup?.id == now.id) offline = true
            } finally {
                checking = false
                if (again && setup?.open == true) {
                    again = false
                    look(app)
                }
            }
        }
    }

    private fun refusedLook(
        context: Context,
        id: String,
        e: ApiError,
    ) {
        offline = false
        val say = tapped
        tapped = false
        when {
            e.details["reason"] == "other_phone" -> otherPhone = true
            e.status == 404 -> lost(context, id)
            // The server trips over itself: the count stands, and another look comes by itself.
            e.status >= 500 -> answers++
            say -> Snacks.error(e.message)
        }
    }

    /** Whether the app they went to Play for is here now. */
    private fun settleReturn(seatsHere: List<String>) {
        val seat = backFrom ?: return
        backFrom = null
        if (seat !in seatsHere) keepTried(tried + seat)
    }

    /** They leave for Play to install [app]. */
    fun goingToPlay(app: SetupApp) {
        outFor = app.seatId
    }

    /** The sheet that joins the testers group is closed again: the next answer says whether it took. */
    fun backFromGroup(context: Context) {
        groupTried = true
        look(context)
    }

    /** TestTrack is in front again. */
    fun returned(context: Context) {
        outFor?.let { backFrom = it }
        outFor = null
        look(context)
    }

    /** Hold a spot in [crewId] and start; [onStarted] gets the setup's id. */
    fun start(
        context: Context,
        crewId: String,
        crewName: String,
        onStarted: (String) -> Unit,
    ) {
        if (starting != null) return
        val app = context.applicationContext
        val phone = port.phoneId(app)
        if (phone == null) {
            Snacks.error(tr(R.string.lobby_vol_no_phone_id))
            return
        }
        starting = crewId
        viewModelScope.launch {
            try {
                val answer = port.start(app, crewId, phone)
                asks++
                keep(app, answer, started = true)
                // Started on another phone, it goes on here now: nothing it counted there counts here.
                otherPhone = false
                offline = false
                answers = 0
                onStarted(answer.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                val why = CantStart.of(e.code, e.key, e.details)
                if (why == null) {
                    Snacks.error(e.message)
                } else {
                    refusal = StartRefusal(crewName, why, phoneTime(e.details["until"]), e.details["setup_id"])
                }
            } catch (_: Exception) {
                Snacks.offline { start(app, crewId, crewName, onStarted) }
            } finally {
                starting = null
            }
        }
    }

    /** Carry the setup on from the phone it was started on: starting its crew again brings it here. */
    fun continueHere(context: Context) {
        val now = setup ?: return
        start(context, now.crewId, now.crewName) { look(context) }
    }

    /** The id of this account's setup in [crewId], for a tapped note that names only the crew; null when none is known. */
    suspend fun idIn(crewId: String): String? =
        setup?.takeIf { it.crewId == crewId }?.id
            ?: runCatching { port.current() }.getOrNull()?.takeIf { it.crewId == crewId }?.id

    fun closeRefusal() {
        refusal = null
    }

    /** Report [app] as not installing; [onDone] once the server has it. A fourth ends the setup. */
    fun report(
        context: Context,
        app: SetupApp,
        reason: String,
        note: String,
        onDone: () -> Unit,
    ) {
        val now = setup ?: return
        if (reporting) return
        val held = context.applicationContext
        val phone = port.phoneId(held) ?: return
        reporting = true
        viewModelScope.launch {
            try {
                val answer = port.cantInstall(now.id, phone, app.seatId, reason, note)
                asks++
                keep(held, answer)
                onDone()
                look(held)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (e.details["reason"] == "other_phone") otherPhone = true else Snacks.error(e.message)
                // The app left, or counts after all: the sheet has nothing left to ask.
                if (e.details["reason"] in setOf("app_gone", "already_counted", "other_phone")) onDone()
                look(held)
            } catch (_: Exception) {
                Snacks.offline { report(held, app, reason, note, onDone) }
            } finally {
                reporting = false
            }
        }
    }

    /** Let the spot go; [onDone] once it is somebody else's to take. */
    fun giveBack(
        context: Context,
        onDone: () -> Unit,
    ) {
        val now = setup ?: return
        if (givingBack) return
        val held = context.applicationContext
        givingBack = true
        viewModelScope.launch {
            try {
                val answer = port.giveBack(now.id)
                asks++
                keep(held, answer)
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                Snacks.error(e.message)
                look(held)
            } catch (_: Exception) {
                Snacks.offline { giveBack(held, onDone) }
            } finally {
                givingBack = false
            }
        }
    }
}
