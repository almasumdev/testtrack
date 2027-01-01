package com.eazyverse.testtrack.domain

import java.time.Duration
import java.time.Instant

/*
 * Setting up a volunteer spot: joining the testers group and installing the crew's apps while the
 * spot is held. The rules are the server's; this is what the app makes of its answer together with
 * what is on this phone, kept free of Android so it can be tested.
 */

/** The size of the ask, for reports: a fourth ends the setup. */
const val SETUP_REPORTS_ALLOWED = 3

enum class SetupState {
    OPEN,
    JOINED,
    EXPIRED,
    GIVEN_BACK,
    RELEASED,
    UNFIT,

    /** Over in a way this build does not know. */
    OVER,
    ;

    companion object {
        fun of(wire: String) =
            when (wire) {
                "open" -> OPEN
                "joined" -> JOINED
                "expired" -> EXPIRED
                "given_back" -> GIVEN_BACK
                "released" -> RELEASED
                "unfit" -> UNFIT
                else -> OVER
            }
    }
}

/** What Google says about the testers group. */
enum class GroupCheck {
    /** No app here needs one. */
    NOT_NEEDED,
    OK,
    MISSING,
    UNREACHABLE,
    ;

    companion object {
        fun of(wire: String) =
            when (wire) {
                "none" -> NOT_NEEDED
                "ok" -> OK
                "unreachable" -> UNREACHABLE
                else -> MISSING
            }
    }
}

/** One app of the setup, as the server has it. */
data class SetupApp(
    val seatId: String,
    val name: String,
    val packageName: String,
    val icon: String = "",
    val group: String = "",
    val installed: Boolean = false,
    /** Reported as not installing. */
    val reported: Boolean = false,
    /** It came into the crew after the setup began. */
    val added: Boolean = false,
)

/** What a night of theirs asks, for somebody joining now. */
sealed interface FirstNight {
    /** Tonight counts: missing it puts them out. */
    data object Counts : FirstNight

    /** Tonight counts when they are done by [by], and is optional after it. */
    data class CountsUntil(
        val by: Instant,
    ) : FirstNight

    /** Tonight still pays, and missing it is no miss. */
    data object Optional : FirstNight

    /** The run has not begun in their calendar: the first night is tomorrow. */
    data object Tomorrow : FirstNight

    companion object {
        /**
         * The first night of somebody who may be done any time from [now] to [doneBy]. [owedBefore]
         * is the last moment that makes tonight count.
         */
        fun of(
            night: Int,
            day: Int,
            optional: Boolean,
            owedBefore: Instant?,
            doneBy: Instant?,
            now: Instant,
        ): FirstNight =
            when {
                night > day -> Tomorrow
                // Read again on a later day: that first night is behind them.
                night < day -> Counts
                optional || (owedBefore != null && now.isAfter(owedBefore)) -> Optional
                owedBefore != null && doneBy != null && doneBy.isAfter(owedBefore) -> CountsUntil(owedBefore)
                else -> Counts
            }
    }
}

data class VolunteerSetup(
    val id: String,
    val crewId: String,
    /** In the app's words, such as "Crew 65". */
    val crewName: String,
    val state: SetupState,
    /** The server's code for why it was released; blank otherwise. */
    val end: String = "",
    /** When the clock reaches zero, on this phone's clock. */
    val endsAt: Instant? = null,
    /** What a [paused] clock shows. */
    val left: Duration = Duration.ZERO,
    val paused: Boolean = false,
    val groupCheck: GroupCheck = GroupCheck.NOT_NEEDED,
    /** The groups it takes, and the ones not known to be joined yet. */
    val groups: List<String> = emptyList(),
    val missingGroups: List<String> = emptyList(),
    val runDays: Int = 14,
    val day: Int = 0,
    val firstNight: Int = 0,
    val firstOptional: Boolean = false,
    val firstOwedBefore: Instant? = null,
    val tixNight: Int = 0,
    val tixTotal: Int = 0,
    /** Reports that still would not end it. */
    val reportsLeft: Int = SETUP_REPORTS_ALLOWED,
    val apps: List<SetupApp> = emptyList(),
    /** Giving the spot back now closes this crew to them until then; null for no wait. */
    val giveBackWait: Instant? = null,
    /** Once over: when they can try again; null for at once. */
    val retryAt: Instant? = null,
    /** The wait in [retryAt] is for every crew, not only this one. */
    val retryAll: Boolean = false,
) {
    val open: Boolean get() = state == SetupState.OPEN

    /** Google was asked and could not say, so the server holds the time. */
    val googleAway: Boolean get() = paused || groupCheck == GroupCheck.UNREACHABLE

    fun first(now: Instant): FirstNight = FirstNight.of(firstNight, day, firstOptional, firstOwedBefore, endsAt, now)
}

/** Where an app's copy on this phone came from. */
enum class PhoneCopy { NONE, FROM_PLAY, SIDELOADED }

enum class SetupRowState {
    TO_INSTALL,

    /** On the phone, but not from Google Play, so it does not count. */
    NOT_FROM_PLAY,

    /** On the phone from Play, and the server has not counted it though it was asked. */
    NOT_COUNTED,
    REPORTED,
    IN,
}

data class SetupRow(
    val app: SetupApp,
    val state: SetupRowState,
    /** They went to Play for it and came back without it. */
    val tried: Boolean = false,
)

/** The one thing the page asks for next. */
sealed interface SetupStep {
    data object JoinGroup : SetupStep

    data class Install(
        val app: SetupApp,
    ) : SetupStep

    data class Remove(
        val app: SetupApp,
    ) : SetupStep

    /** The last look failed, here or at Google: look again. */
    data object TryAgain : SetupStep

    /** Everything is in, or not counted yet: ask the server again. */
    data object CheckAgain : SetupStep

    data object Checking : SetupStep

    /** It is on another phone: starting it here brings it over, with the time it has left. */
    data object ContinueHere : SetupStep
}

/** The one line under the meter. */
enum class SetupNote { OTHER_PHONE, OFFLINE, GOOGLE_AWAY, NOT_COUNTED, FINISHING, ADDED, TO_GO }

/** The setup and this phone together: what every row says and what to do next. */
data class SetupView(
    val setup: VolunteerSetup,
    /** By package; an app not named here is not on the phone. */
    val phone: Map<String, PhoneCopy> = emptyMap(),
    /** Seats whose install they left for Play and came back without. */
    val tried: Set<String> = emptySet(),
    val checking: Boolean = false,
    val offline: Boolean = false,
    val otherPhone: Boolean = false,
    /** Looks the server has answered since the page opened. A copy counts as slow only after one. */
    val answers: Int = 0,
    /** They have been through the way to join the group, and Google still did not have them. */
    val groupTried: Boolean = false,
    /** The seats in the order the page shows them, once it has one; see `ui/KeptOrder.kt`. */
    val order: List<String> = emptyList(),
) {
    /**
     * Still to do first, then reported, then in, each part in the server's order; or as [order] has
     * them, so no row moves while the page is open.
     */
    val rows: List<SetupRow> =
        setup.apps
            .map { app -> SetupRow(app, stateOf(app), app.seatId in tried) }
            .sortedBy { row ->
                when {
                    order.isNotEmpty() -> order.indexOf(row.app.seatId).let { if (it < 0) order.size else it }
                    row.state == SetupRowState.IN -> 2
                    row.state == SetupRowState.REPORTED -> 1
                    else -> 0
                }
            }

    private fun stateOf(app: SetupApp): SetupRowState =
        when (phone[app.packageName] ?: PhoneCopy.NONE) {
            PhoneCopy.FROM_PLAY ->
                // Counted before the server has said so, until it has been asked and did not.
                if (app.installed || checking || offline || answers == 0) SetupRowState.IN else SetupRowState.NOT_COUNTED
            PhoneCopy.SIDELOADED -> if (app.reported) SetupRowState.REPORTED else SetupRowState.NOT_FROM_PLAY
            PhoneCopy.NONE -> if (app.reported) SetupRowState.REPORTED else SetupRowState.TO_INSTALL
        }

    val total: Int get() = rows.size
    val installed: Int get() = rows.count { it.state == SetupRowState.IN }
    val reported: Int get() = rows.count { it.state == SetupRowState.REPORTED }
    val notCounted: Int get() = rows.count { it.state == SetupRowState.NOT_COUNTED }
    val toGo: Int get() = total - installed - reported

    /** The group they still have to join before Play lets them install. */
    val groupMissing: Boolean get() = setup.groupCheck == GroupCheck.MISSING

    /** The apps wait for the group. Not while Google is away: they may well be on it. */
    val appsLocked: Boolean get() = groupMissing || otherPhone

    val step: SetupStep
        get() {
            val next = rows.firstOrNull { it.state == SetupRowState.NOT_FROM_PLAY || it.state == SetupRowState.TO_INSTALL }
            return when {
                otherPhone -> SetupStep.ContinueHere
                offline -> SetupStep.TryAgain
                // The time waits for Google, not the installs of somebody already on the group.
                setup.googleAway && (next == null || setup.missingGroups.isNotEmpty()) -> SetupStep.TryAgain
                groupMissing -> SetupStep.JoinGroup
                next?.state == SetupRowState.NOT_FROM_PLAY -> SetupStep.Remove(next.app)
                next != null -> SetupStep.Install(next.app)
                checking -> SetupStep.Checking
                else -> SetupStep.CheckAgain
            }
        }

    val note: SetupNote
        get() =
            when {
                otherPhone -> SetupNote.OTHER_PHONE
                offline -> SetupNote.OFFLINE
                setup.googleAway -> SetupNote.GOOGLE_AWAY
                // The apps not on the phone yet come first: a slow count sorts itself out behind them.
                toGo > 0 && toGo == notCounted -> SetupNote.NOT_COUNTED
                toGo == 0 && !groupMissing -> SetupNote.FINISHING
                rows.any { it.app.added && it.state != SetupRowState.IN } -> SetupNote.ADDED
                else -> SetupNote.TO_GO
            }

    /** Apps that came in late and are not on the phone yet. */
    val added: Int get() = rows.count { it.app.added && it.state != SetupRowState.IN }

    /** A look to repeat by itself in a moment: something is due that only the server can say. */
    val waitsOnServer: Boolean
        get() = setup.open && !otherPhone && (offline || setup.googleAway || (toGo == notCounted && !groupMissing))
}

/** Why a setup is over, or a spot can't be had, in the shape the closing page has words for. */
enum class SetupOver {
    TIME_OUT,
    UNFIT,
    SPOT_CLOSED,
    CREW_ENDED,
    HAS_SEAT,
    SAME_PHONE,
    TOO_LATE,

    /** Google could not be asked about the testers group for too long. */
    GOOGLE_AWAY,

    /** Our server did not look in time. */
    SERVER_LATE,

    /** Given back by them. */
    GAVE_BACK,

    /** Anything else, a code this build has not met too. */
    RELEASED,
    ;

    companion object {
        fun of(setup: VolunteerSetup): SetupOver =
            when (setup.state) {
                SetupState.EXPIRED -> TIME_OUT
                SetupState.UNFIT -> UNFIT
                SetupState.GIVEN_BACK -> GAVE_BACK
                else ->
                    when (setup.end) {
                        "place_closed" -> SPOT_CLOSED
                        "crew_ended" -> CREW_ENDED
                        "has_seat" -> HAS_SEAT
                        "same_phone" -> SAME_PHONE
                        "too_late" -> TOO_LATE
                        "google_down" -> GOOGLE_AWAY
                        "server_gap" -> SERVER_LATE
                        else -> RELEASED
                    }
            }
    }
}

/** Why a setup can't start. */
enum class CantStart {
    NO_ROOM,
    CREW_ENDED,
    NOT_STARTED,
    TOO_LATE,
    HAS_SEAT,
    ALREADY_HERE,

    /** Another setup of theirs is open; it may be on another phone. */
    SETTING_UP,

    /** Another account on this phone is setting one up. */
    PHONE_BUSY,
    SAME_PHONE,
    WAIT_CREW,
    WAIT_ALL,
    LIMIT,
    ;

    companion object {
        /** Null for a refusal that is not about this crew or person, which is said as it came. */
        fun of(
            code: String,
            key: String,
            details: Map<String, String>,
        ): CantStart? =
            when {
                code == "same_phone" -> if (key == "volunteer.setup_phone") PHONE_BUSY else SAME_PHONE
                code == "not_found" -> CREW_ENDED
                else ->
                    when (details["reason"]) {
                        "no_room" -> NO_ROOM
                        "not_running" -> CREW_ENDED
                        "not_started" -> NOT_STARTED
                        "too_late" -> TOO_LATE
                        "has_seat" -> HAS_SEAT
                        "already_here" -> ALREADY_HERE
                        "already_setting_up" -> SETTING_UP
                        "wait" -> if (details["scope"] == "all") WAIT_ALL else WAIT_CREW
                        "volunteer_cap" -> LIMIT
                        else -> null
                    }
            }
    }
}
