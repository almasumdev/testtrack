package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.domain.FirstNight
import com.eazyverse.testtrack.domain.serverCrewName
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSpotSetup
import com.eazyverse.testtrack.net.ApiVolunteerSpot
import com.eazyverse.testtrack.net.ApiVolunteerSpots
import com.eazyverse.testtrack.net.VolunteerIn
import com.eazyverse.testtrack.net.leaveVolunteer
import com.eazyverse.testtrack.net.volunteer
import com.eazyverse.testtrack.net.volunteerSpots
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewRules
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

/** Where the reader stands with one running crew on the volunteer list. */
enum class SpotState {
    /** Spots free and nothing in the way: Volunteer. */
    OPEN,

    /** No spot free now. */
    FULL,

    /** The reader volunteers here already. */
    VOLUNTEERING,

    /** The reader's own app is in it. */
    MEMBER,

    /** Taken out of it before, after a missed night. Never again in this crew. */
    OUT,

    /** Left it before. Never again in this crew. */
    LEFT,

    /** Their spot closed when an app came back. Never again in this crew. */
    CLOSED,

    /** The crew is on or past its last night: no night left to volunteer in. */
    TOO_LATE,

    /** The reader is setting this one up. */
    SETTING_UP,

    /** Open again to the reader later: they gave a spot back here, or ran out of time. */
    WAIT,

    /** A state this build does not know yet. Never joinable: the server may have a reason we can't read. */
    UNAVAILABLE,
    ;

    companion object {
        fun of(wire: String) =
            when (wire) {
                "full" -> FULL
                "volunteering" -> VOLUNTEERING
                "member" -> MEMBER
                "out", "removed" -> OUT
                "left" -> LEFT
                "released", "done" -> CLOSED
                "too_late" -> TOO_LATE
                "open" -> OPEN
                "setting_up" -> SETTING_UP
                "wait" -> WAIT
                else -> UNAVAILABLE
            }
    }
}

/** The refusal of a second volunteer crew, from a server that allows only one at a time. */
internal val ApiError.isAlreadyVolunteering: Boolean
    get() = status == 409 && (code == "already_volunteering" || details["reason"] == "already_volunteering")

/** The join's refusals that another tap on the same sheet cannot change. */
private val NO_JOIN =
    setOf("not_running", "not_started", "too_late", "has_seat", "already_here", "already_volunteering", "no_room")

internal val ApiError.endsJoin: Boolean
    get() = details["reason"] in NO_JOIN || code == "same_phone" || code == "not_found" || isAlreadyVolunteering

/**
 * The join sheet's crew once a new list is in: kept while it can still be joined, or while a join
 * for it ([joiningFor]) is on its way, and closed otherwise.
 */
internal fun keptPick(
    picked: VolunteerSpot?,
    spots: List<VolunteerSpot>,
    joiningFor: String?,
): VolunteerSpot? =
    picked?.takeIf { pick ->
        pick.crewId == joiningFor || spots.any { it.crewId == pick.crewId && it.state == SpotState.OPEN }
    }

/**
 * The only states the list shows, in its order: spots to take, the ones that open to the reader
 * later, then the ones they are in. A state not named here, a new one from the server too, stays
 * off the list.
 */
private val LISTED = listOf(SpotState.OPEN, SpotState.WAIT, SpotState.SETTING_UP, SpotState.VOLUNTEERING)

/** The crews the reader can act on, open spots first. */
internal fun List<VolunteerSpot>.inListOrder(): List<VolunteerSpot> = filter { it.state in LISTED }.sortedBy { LISTED.indexOf(it.state) }

/** A running crew with volunteer spots, as the Open tab lists it: icons only, never names of apps. */
data class VolunteerSpot(
    val crewId: String,
    val name: String,
    val day: Int,
    val runDays: Int,
    val free: Int,
    val icons: List<String>,
    /** The reader's first night here if they joined now. */
    val firstNight: Int,
    /** The most tix the reader could earn here, one whole night at a time. */
    val tix: Int,
    val state: SpotState,
    /** The testers groups it takes to install the crew's apps. */
    val testerGroups: List<String> = listOf(FIRST_GROUP),
    /** Whether [firstNight] would be optional; null from a server without the first-day rule. */
    val firstOptional: Boolean? = null,
    /** Joining up to this moment makes the first night count. */
    val firstOwedBefore: Instant? = null,
    /** The apps to install, and when a setup started now would end; null when joining is direct. */
    val apps: Int? = null,
    val setupUntil: Instant? = null,
    /** With [SpotState.WAIT]: when it opens to the reader. */
    val openAt: Instant? = null,
) {
    /** The server holds a spot here while the apps are installed, rather than handing it over at once. */
    val bySetup: Boolean get() = apps != null && setupUntil != null

    /** The first night for somebody starting at [now]; null from a server that does not say. */
    fun first(now: Instant): FirstNight? =
        firstOptional?.let { FirstNight.of(firstNight, day, it, firstOwedBefore, setupUntil ?: now, now) }

    /** "Night 6 of 14": never past the run's last night, and the first one before it has begun here. */
    val nightLine: String get() = tr(R.string.lobby_night_of, (if (runDays > 0) minOf(day, runDays) else day).coerceAtLeast(1), runDays)
}

internal fun ApiVolunteerSpot.toSpot(): VolunteerSpot {
    val first = if (firstNight > 0) firstNight else day + 1
    val nights = (runDays - first + 1).coerceAtLeast(0)
    return VolunteerSpot(
        crewId = crewId,
        name = name.ifBlank { serverCrewName(number) },
        day = day,
        runDays = runDays,
        free = free,
        icons = icons,
        firstNight = first,
        tix = if (tix > 0) tix else nights * CrewRules.VOLUNTEER_NIGHT_TIX,
        state = SpotState.of(state),
        testerGroups = testerGroups.ifEmpty { listOf(FIRST_GROUP) },
        firstOptional = firstOptional,
        firstOwedBefore = phoneTime(firstOwedBefore),
        apps = apps,
        setupUntil = phoneTime(setupUntil),
        openAt = phoneTime(openAt),
    )
}

/** The reader's open setup as the list knows it: enough for its card before its own answer is in. */
data class OpenSetup(
    val id: String,
    val crewId: String,
    val crewName: String,
    val installed: Int,
    val total: Int,
    val endsAt: Instant?,
    val left: Duration,
    val paused: Boolean,
)

internal fun ApiSpotSetup.toOpenSetup() =
    OpenSetup(id, crewId, crewName, installed, total, phoneTime(expiresAt), Duration.ofMillis(remainingMs), paused)

/**
 * The Open tab's volunteer list and the sheet that takes a spot. Leaving is on the crew's own page
 * ([leaveVolunteer]), where the spot is. Every rule is the server's: which crews have spots, and
 * whether this account may take one; refusals come back in its own words.
 */
class VolunteerViewModel(
    /** The list as the server has it: the one call a test stands in for. */
    private val read: suspend () -> ApiVolunteerSpots = { Api.volunteerSpots() },
) : ViewModel() {
    /** The list, or null before the first answer. */
    var spots by mutableStateOf<List<VolunteerSpot>?>(null)
        private set
    var loading by mutableStateOf(true)
        private set

    /** The last read of the list failed. With no list from before, the section offers Retry. */
    var failed by mutableStateOf(false)
        private set

    /** The server's reason this account may not take a spot, blank when it gave none; null when it may. */
    private var refused by mutableStateOf<String?>(null)

    /** Whether this account may take a spot at all, and the reason when not. */
    val blocked: String? get() = refused?.ifBlank { tr(R.string.lobby_vol_cant_now) }

    /** The spot the reader is setting up, which no other can be started next to. */
    var setup by mutableStateOf<OpenSetup?>(null)
        private set

    /** Every crew is closed to the reader until then, after two setups that ran out. */
    var waitUntil by mutableStateOf<Instant?>(null)
        private set

    /** The crew whose join sheet is open, or null. */
    var picked by mutableStateOf<VolunteerSpot?>(null)
        private set

    /** The open sheet's crew can't be had any more: the sheet slides away, and [pick] with null follows. */
    var pickGone by mutableStateOf(false)
        private set

    var joining by mutableStateOf(false)
        private set

    private var reading: Job? = null

    /** Counts the reads, so only the newest one says how it went. */
    private var reads = 0

    /** The crew a join is on its way for. */
    private var joiningFor: String? = null

    /** Read the list again. The one on screen stays until the new one is in. */
    fun load() {
        // Only the newest read counts: an older answer must not land over it.
        val mine = ++reads
        reading?.cancel()
        // A failure stays on screen while it is read again, with Retry busy.
        // The loading rows are only for having no list, so a list on screen stays as it is.
        loading = true
        reading =
            viewModelScope.launch {
                try {
                    val got = read()
                    if (mine != reads) return@launch
                    val fresh = got.spots.map { it.toSpot() }.inListOrder()
                    spots = fresh
                    CrewStrips.keep(StripList.VOLUNTEER, fresh.map { it.icons.size })
                    refused = if (got.canJoin) null else serverText(got.blocked.orEmpty(), got.blockedKey, got.blockedArgs)
                    setup = got.setup?.toOpenSetup()
                    waitUntil = if (got.blockedCode == "wait") phoneTime(got.waitUntil) else null
                    failed = false
                    if (picked != null && keptPick(picked, fresh, joiningFor) == null) pickGone = true
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    if (mine == reads) failed = true
                } finally {
                    if (mine == reads) loading = false
                }
            }
    }

    fun pick(spot: VolunteerSpot?) {
        picked = spot
        pickGone = false
    }

    /** Take a spot in [spot]'s crew from this phone; [onDone] gets the crew's id once it is the reader's. */
    fun join(
        context: Context,
        spot: VolunteerSpot,
        onDone: (String) -> Unit,
    ) {
        if (joining) return
        // The retry outlives this call, so it must not hold an Activity.
        val app = context.applicationContext
        val fingerprint = Device.fingerprint(app)
        if (fingerprint == null) {
            Snacks.error(tr(R.string.lobby_vol_no_phone_id))
            return
        }
        joining = true
        joiningFor = spot.crewId
        viewModelScope.launch {
            try {
                val crew = Api.volunteer(VolunteerIn(spot.crewId, fingerprint, TimeZone.getDefault().id))
                onDone(crew.id)
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                // A server from before several crews at once refuses a second one. Not a fault.
                if (e.isAlreadyVolunteering) {
                    Snacks.info(tr(R.string.lobby_vol_one_at_a_time))
                } else {
                    Snacks.error(e.message)
                }
                // The crew can't be joined: close its sheet, so the reason is read over the new list.
                // A late answer leaves another crew's sheet alone.
                if (e.endsJoin && picked?.crewId == spot.crewId) pickGone = true
                load()
            } catch (_: Exception) {
                Snacks.offline { join(app, spot, onDone) }
            } finally {
                joining = false
                joiningFor = null
            }
        }
    }
}

/**
 * Leave a volunteer spot for good, and go straight on: the crew leaves the list at once, so its
 * page closes with no "left" screen in between, nothing is said, and the spot is in the
 * Record tab's volunteering list. The crews are read again quietly behind it.
 */
fun CrewViewModel.leaveVolunteer(crew: Crew) {
    val spot = crew.volunteer ?: return
    call(
        seat = spot.id,
        onDone = { _: Unit ->
            forget(crew.id)
            records.load(signedOut = false)
        },
    ) { Api.leaveVolunteer(spot.id) }
}
