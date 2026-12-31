package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.ChatState
import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/*
 * Crews, in the shape the screen needs them.
 *
 * Plain values mapped from what the API sends (see CrewWire.kt). Every rule is the server's:
 * whether an app is in, what a report does, whose day it is. The screen only says so.
 *
 * The thing that shapes every type below is that a person is in several crews at once. Nothing
 * here is "the crew"; there is a list of them, each at its own point in its own fortnight, and the
 * work they produce lands on one person in one evening. See docs/crew.md.
 */

/** What a crew is doing, which is also which of the four screens its own page shows. */
enum class CrewPhase(
    /** Its tab's name, as a string resource. */
    private val labelRes: Int,
) {
    /** Taking seats, and not yours. The one a new seat would go into. */
    OPEN(R.string.cpage_tab_open),

    /** Yours, and not started: still filling, or full and waiting for your midnight. */
    LOBBY(R.string.cpage_tab_lobby),

    /** The fourteen days. The part of the app that was already worth using. */
    RUN(R.string.cpage_tab_run),

    /** Over. What it did, kept. */
    RECORD(R.string.cpage_tab_record),
    ;

    val label: String get() = tr(labelRes)
}

/** Where one seat has got to. */
enum class SeatState {
    /** Taken while the Play check could not run. The server tries again; it does not count yet. */
    CHECKING,

    /** Seen on Play through the testers group. Counts. */
    CONFIRMED,

    /** Sent back before the run: two reports, or Play would not show it. The owner can fix it. */
    REJECTED,

    /** Out of a running crew: two missed days in a row, or the team took it out. */
    REMOVED,
    ;

    companion object {
        fun of(wire: String) =
            when (wire) {
                "confirmed" -> CONFIRMED
                "rejected", "withdrawn" -> REJECTED
                "removed" -> REMOVED
                else -> CHECKING
            }
    }
}

/**
 * The numbers, in one place. Mirrored from the server's app/core/rules.py, which decides.
 *
 * Fifteen rather than fourteen, which costs every member one more app a night: nobody tests their
 * own, so a crew of fifteen is fourteen apps to open. What it buys is slack. Google wants twelve
 * testers for the fortnight, so three members can drop and the run still counts.
 *
 * There is no limit on how many crews one person may be in, which is a decision with a number
 * attached: two crews is twenty-eight apps a night and three is forty-two. The app's whole
 * defence against taking on too much is saying the figure out loud first. See [nightly].
 */
object CrewRules {
    /** The whole crew. It starts at this number and at no other. */
    const val SEATS = 15

    /** What Google actually asks for, and so how far a crew can bleed before the run is wasted. */
    const val FLOOR = 12

    /** Apps one crew costs you a night. Everybody in it but yourself. */
    const val NIGHTLY = SEATS - 1

    const val RUN_DAYS = 14

    /**
     * Days after the whole crew has finished before Uninstall all opens. This phone only: the
     * server does not enforce it, and one crew's last nights can still be checked until then.
     */
    const val UNINSTALL_AFTER_DAYS = 2

    /**
     * What a seat costs, as the server charges it (rules.SEAT_COST). Back in full if the app
     * leaves before its run; kept once the run has it. The server's answer is the one that counts.
     */
    const val SEAT_COST = 100

    /** Reports from different members that send an app back before the run starts. */
    const val REPORTS_TO_RETURN = 2

    /** Apps left unopened that make a day a miss. Fewer still cost the seat's refund. */
    const val MISS_UNOPENED = 3

    /** Missed days in a row that take an app out of the run (rules.MISSES_IN_A_ROW). One missed day is only a warning. */
    const val MISSES_IN_A_ROW = 2

    /** Answers that decide an app Play could not check: this many Yes and it is in, this many No and it goes back. */
    const val VOTES_TO_DECIDE = 2

    /** The shortest reason a report may give. The server refuses anything shorter. */
    const val REPORT_MIN_CHARS = 10

    /**
     * Real foreground seconds before a night's open counts.
     *
     * Ten, not the thirty a Feedback review needs: a crew visit is "you opened it today", which is
     * what Google asks of a tester, while a review is somebody forming an opinion. Mirrored from
     * rules.VISIT_SECONDS on the server, which refuses anything short regardless of what is sent.
     */
    const val VISIT_SECONDS = 10

    /** Nights a run an owner can mark their app down, so nobody owes it (rules.DOWN_NIGHTS). */
    const val DOWN_NIGHTS = 2

    /** The member's night with an app by which its Play feedback is due (rules.FEEDBACK_BY_NIGHT). */
    const val FEEDBACK_BY_NIGHT = 7

    /** How long each app stays open in a round; its picture is taken after the first ten. */
    const val OPEN_SECONDS = 20

    /** rules.UPDATE_GRACE_HOURS: how long an older copy still counts once its owner tells the crew. */
    const val UPDATE_GRACE_HOURS = 24

    /** The longest appeal to get a taken-out app back, as the server keeps it. */
    const val APPEAL_MAX = 500

    /** What a volunteer earns for each whole night (rules.VOLUNTEER_NIGHT_TIX). */
    const val VOLUNTEER_NIGHT_TIX = 20

    /** A volunteer who reports more apps than this in one night is paid no tix for it (the server's rule). */
    const val VOLUNTEER_FREE_REPORTS = 3

    /** What being in this many crews costs every evening, which is the only honest warning. */
    fun nightly(crews: Int) = crews * NIGHTLY
}

/** One report: what it said. When it was filed is never kept, so it cannot point at a tester. */
data class SeatReport(
    val reason: String,
)

/**
 * One app's place in a crew.
 *
 * [reasons], [reportNotes] and [outReason] are only ever filled in on your own seat: what reports
 * said, and why it left, are for its owner and nobody else.
 */
data class CrewSeat(
    val id: String,
    val appName: String,
    val owner: String,
    val packageName: String = "",
    /** Play's icon, for a row whose app is not on this phone yet. */
    val icon: String = "",
    /** How a tester gets past the front door: a test login or a code. Read by the whole crew. */
    val notes: String = "",
    /** Which crew it is in. Carried on the seat because some lists span crews. */
    val crew: String = "",
    val state: SeatState = SeatState.CONFIRMED,
    /** This account's app. */
    val mine: Boolean = false,
    val reports: Int = 0,
    /** This account reported it: tonight's report, or before the run any report (which excuses nothing). */
    val reported: Boolean = false,
    val reasons: List<String> = emptyList(),
    /** What each report said with its night and day, newest first; empty from an older server. */
    val reportNotes: List<SeatReport> = emptyList(),
    val outReason: String = "",
    /** An app the Play check could not look at is decided by members: answers so far. */
    val yes: Int = 0,
    val no: Int = 0,
    /** This account's answer on it, or null if it has not answered. */
    val myVote: Boolean? = null,
    /** Tix taken for it and given back for it; -1 from an older server that does not say. */
    val charged: Int = -1,
    val refunded: Int = -1,
    /** The newest version its owner told the crew about, and when; null until they first did. */
    val versionCode: Long? = null,
    val versionName: String = "",
    val versionAt: String = "",
    /** Nobody owes this app the reader's tonight: marked down by its owner, or let off. */
    val offTonight: Boolean = false,
    /** On the reader's own seat only: nights left to mark it down, and changes of [notes] left today (null: not known). */
    val downsLeft: Int = 0,
    val signInChangesLeft: Int? = null,
    /** Its owner's appeal to get it back into the run, on the reader's own seat only. */
    val appeal: SeatAppeal? = null,
    /** Whether its owner may ask to get it back, and the server's words when not. */
    val canAppeal: Boolean = true,
    val appealBlocked: String = "",
    /** Set when [owner] is a name the server gave itself. */
    val ownerKey: String = "",
    /** The testers group it takes to install it. */
    val testerGroup: String = FIRST_GROUP,
) {
    /** Reports newest first: [reportNotes], or from an older server [reasons] reversed. */
    val reportList: List<SeatReport>
        get() = reportNotes.ifEmpty { reasons.reversed().map { SeatReport(it) } }
}

/**
 * An owner asking to get their app back into the run it was taken out of, and the team's answer.
 *
 * [state] is waiting, accepted, refused, or closed (the run ended before an answer). While one
 * waits, its owner takes no new seat anywhere.
 */
data class SeatAppeal(
    val state: String,
    val text: String = "",
    val answer: String = "",
) {
    val waiting: Boolean get() = state == "waiting"
}

/**
 * One member's fortnight, from the outside, in their own calendar.
 *
 * [day] is theirs, not the reader's: members keep their own midnights, so two people in one crew
 * can be a day apart and both be on time. See docs/crew.md.
 */
data class CrewMember(
    val id: String,
    val name: String,
    val appName: String,
    val day: Int = 0,
    val doneToday: Int = 0,
    val owedToday: Int = 0,
    /** Everything they owe today is opened. */
    val nightDone: Boolean = false,
    val missed: Int = 0,
    /** Yesterday was short: one more and their app leaves. */
    val missedYesterday: Boolean = false,
    val mine: Boolean = false,
    /** Out of the run: two missed days in a row, or the team took the app out. */
    val out: Boolean = false,
    /** Opened the reader's own app on their current day, and when (an ISO time, or blank). */
    val openedMineToday: Boolean = false,
    val openedMineAt: String = "",
    /** On how many of their days they have opened the reader's app. */
    val openedMineDays: Int = 0,
    /** Tonight's picture of the reader's app from them, and whether they picked it by hand. */
    val openedMinePicture: String = "",
    val openedMineByHand: Boolean = false,
    /** Their face, as an address, and their email; empty when the server does not send them. */
    val photo: String = "",
    val email: String = "",
    /** Their app's package and Play icon, for the profile popup. */
    val packageName: String = "",
    val icon: String = "",
    /** When their app was taken out of the run (ISO time); blank while it is in. */
    val outAt: String = "",
    /** A volunteer: no app here, testing everyone's. Never in [Crew.members], only [Crew.volunteers]. */
    val volunteer: Boolean = false,
    /** Their first night in the run: 1 for a member unless put in part-way, later for a volunteer. */
    val firstNight: Int = 1,
)

/** How the reader is in a crew: with an app of their own, or as a volunteer with none. */
enum class CrewRole { MEMBER, VOLUNTEER }

/**
 * The reader's own volunteer spot in a crew. [state] is the server's: active, left, out (one
 * missed night), released (an app came back and took the spot), removed (by the team) or done.
 */
data class CrewVolunteer(
    val id: String,
    val state: String = "active",
    /** Whole nights paid so far, and the tix they came to. */
    val nightsPaid: Int = 0,
    val tixEarned: Int = 0,
    /** Why the spot ended, in the server's words; blank while active. */
    val endReason: String = "",
    /** The last whole night that counted for them; null while active. */
    val lastNight: Int? = null,
    /** The server lets this spot report apps and take a report back. */
    val canReport: Boolean = false,
) {
    /** The spot is over before the run: left, out, released or removed. Not a run that finished. */
    val ended: Boolean get() = state in ENDED

    private companion object {
        val ENDED = setOf("left", "out", "released", "removed")
    }
}

/**
 * One app owed a visit tonight.
 *
 * [crew] is on the app rather than looked up, because tonight's list is every crew's apps in one
 * column. Which crew an app came from is not why you are opening it, so it is a tag rather than a
 * heading, but it has to be there: without it two crews' lists are one undifferentiated wall.
 */
data class CrewApp(
    val id: String,
    val label: String,
    /** What actually gets launched and timed. A row without it cannot be opened, only claimed. */
    val packageName: String = "",
    val owner: String,
    val crew: String = "",
    val done: Boolean = false,
    /** Reported by this account as not installing, so it is excused rather than owed. */
    val reported: Boolean = false,
    /** Opened tonight, but its picture is not on the server yet, so it has not counted. */
    val pictureDue: Boolean = false,
    /** This account's own night in the app's crew: the night its picture is kept and sent for. */
    val day: Int = 0,
    /** The owner's newest version, and whether its 24 hours are over, so an older copy no longer counts. */
    val versionCode: Long? = null,
    val updateRequired: Boolean = false,
    /** That version's name, and when its owner told the crew (ISO time), for the deadline. */
    val versionName: String = "",
    val versionAt: String = "",
    /** This account's Play feedback on it: sent, the last night to send it by, and whether it is late. */
    val feedbackSent: Boolean = false,
    val feedbackDueDay: Int = 0,
    val feedbackLate: Boolean = false,
    /** When it was taken out of the run (ISO time), for an app in Left the run; blank otherwise. */
    val outAt: String = "",
    /** Taken out of the run: on the tile's strip only, faded with a cross, and never counted. */
    val out: Boolean = false,
    /**
     * Quiet skips of it: nights its owner left this account's app unopened, each letting this one
     * go unopened once without a miss. Shown only as a bare number; nothing invites a skip.
     */
    val skips: Int = 0,
    /** A private test's ask: opened through the round, never owed and never in a crew's night. */
    val privateTestId: String = "",
    /** Its sign-in, for an app with no seat in the reader's crews to read it from. */
    val notes: String = "",
    /** The reader's own app, added last to Open all as a reminder: nothing is sent for it. */
    val own: Boolean = false,
    /** Set when [owner] is a name the server gave itself. */
    val ownerKey: String = "",
    /** The testers group it takes to install it. */
    val testerGroup: String = FIRST_GROUP,
)

/**
 * Everything one crew is, at whatever point it has reached.
 *
 * One type across all four phases rather than four, because the phases are the same crew getting
 * older and the screen wants to say so. Fields that mean nothing yet are empty rather than absent.
 */
data class Crew(
    val id: String,
    val name: String,
    val phase: CrewPhase,
    /** Still taking seats, on the server. A lobby can also be full and waiting for midnight. */
    val filling: Boolean = false,
    /** Seats holding a place, and those of them seen on Play. From the server, not the list. */
    val taken: Int = 0,
    val filled: Int = 0,
    /** The taken seats' app icons, confirmed first, for the seat tiles. Faces only, no names. */
    val icons: List<String> = emptyList(),
    val seats: List<CrewSeat> = emptyList(),
    val members: List<CrewMember> = emptyList(),
    val apps: List<CrewApp> = emptyList(),
    /** Nobody owes these tonight, since the team put an app back, and they still count if opened. */
    val optional: List<CrewApp> = emptyList(),
    /** Others' apps taken out of the run: nobody owes them, and they are left on the page so the
     * reader knows which to uninstall, once it is clear they will not come back. */
    val left: List<CrewApp> = emptyList(),
    /**
     * Every other app in the run, each with tonight's done mark, for the tile's strip: those still
     * in first, then those taken out ([CrewApp.out]). Unlike [apps] it is there on every night of
     * the run: a night let off, the reader's nights done, or the reader's app out.
     */
    val strip: List<CrewApp> = emptyList(),
    /** Which day of the run, in this account's own calendar. Zero before it starts. */
    val day: Int = 0,
    /** Milliseconds until this account's midnight, once it is full. */
    val startsIn: Long = 0L,
    /** How the fortnight went, once there is a fortnight to talk about. */
    val finishedDays: Int = 0,
    /** The day this account's own run starts on: 1 unless its app joined part-way through. */
    val firstNight: Int = 1,
    /** How many nights the crew runs: [CrewRules.RUN_DAYS] unless the team extended it. */
    val runDays: Int = CrewRules.RUN_DAYS,
    /** When a filling crew will probably be full (an ISO time) and what that rests on; see [startEstimate]. */
    val likelyFullAt: String? = null,
    val likelyBasis: String? = null,
    /** A finished crew's full detail is kept until this ISO time; [pruned] once it is gone. */
    val detailsUntil: String? = null,
    val pruned: Boolean = false,
    /** Its chat, and how many of others' messages wait unread; muted ones still count on the tile. */
    val chatState: ChatState = ChatState.OFF,
    val chatUnread: Int = 0,
    val chatMuted: Boolean = false,
    /** The crew's volunteers, who test every app and have none here; members only, so never the reader. */
    val volunteers: List<CrewMember> = emptyList(),
    /** The reader's own volunteer spot, when that is how they are in this crew; null for a member. */
    val volunteer: CrewVolunteer? = null,
) {
    /** A member with an app here, or a volunteer with none. */
    val role: CrewRole get() = if (volunteer != null) CrewRole.VOLUNTEER else CrewRole.MEMBER

    /** Report and Withdraw show here: always for a member, for a volunteer only when the server says so. */
    val canReport: Boolean get() = volunteer?.canReport ?: true

    /**
     * A volunteer in a running crew whose own first night has not come: a Run, with nothing owed
     * yet and the apps to install, as a member's lobby would show them.
     */
    val volunteerWaiting: Boolean get() = volunteer?.state == "active" && day < firstNight

    /** Days of the run that are this account's: all of them, or what was left when it joined. */
    val ownNights: Int get() = (runDays - firstNight + 1).coerceAtLeast(0)

    /**
     * This account's own nights are over while the others are still on their last: members ahead
     * in time zone finish first. Nothing is left to open, and the crew closes when everyone is done.
     */
    val nightsDone: Boolean get() = phase == CrewPhase.RUN && (day > runDays || volunteer?.state == "done")

    /** Which of this account's own days it is, counted from its first night. */
    val ownDay: Int get() = (day - firstNight + 1).coerceAtLeast(0)

    /** This account's seat in it, in whatever state. */
    val mine: CrewSeat? get() = seats.firstOrNull { it.mine }

    /**
     * This account may answer for apps waiting on members: its own app is in, which is what shows
     * its setup works, and the crew is still filling.
     */
    val mayVote: Boolean get() = filling && mine?.state == SeatState.CONFIRMED

    /** This account's app is no longer part of it, or its volunteer spot ended. */
    val out: Boolean get() = mine?.state == SeatState.REJECTED || mine?.state == SeatState.REMOVED || volunteer?.ended == true

    /** Owed tonight, in this crew alone. */
    val owed: Int get() = apps.count { !it.done && !it.reported }

    /** Days this account has already missed here. */
    val myMisses: Int get() = members.firstOrNull { it.mine }?.missed ?: 0

    /**
     * One more missed day and this account's app is out of this crew.
     *
     * The reason the run screen sorts by this rather than by crew. Somebody in three crews who
     * gets through twenty of forty-two apps has chosen, without being told, which crews to lose;
     * the list can make that choice a good one by putting the costly rows first.
     */
    val atRisk: Boolean get() = phase == CrewPhase.RUN && !nightsDone && members.firstOrNull { it.mine }?.missedYesterday == true

    /** Members still in the run. */
    val stayed: Int get() = members.count { !it.out }

    /** The others still in the run, volunteers too: the people testing this account's app. */
    val testers: List<CrewMember> get() = members.filter { !it.mine && !it.out } + volunteers.filter { !it.out }

    /** Of [testers], those who have opened this account's app on their current day. */
    val openedMineTonight: Int get() = testers.count { it.openedMineToday }

    /** Of [testers], those who opened this account's app on every day of a finished run. */
    val testedEveryDay: Int get() = testers.count { it.openedMineDays >= finishedDays && finishedDays > 0 }

    /** What the crew row says about itself, in one line. */
    val standing: String
        get() =
            when {
                volunteer?.ended == true -> tr(R.string.cpage_standing_volunteer_out)
                volunteerWaiting -> startsLine(startsIn)
                out && phase != CrewPhase.RECORD -> tr(R.string.cpage_your_app_is_out)
                phase == CrewPhase.OPEN -> trn(R.plurals.cpage_standing_seats_left, CrewRules.SEATS - taken)
                phase == CrewPhase.LOBBY && filling -> tr(R.string.cpage_standing_filling, filled, CrewRules.SEATS)
                phase == CrewPhase.LOBBY -> startsLine(startsIn)
                nightsDone -> tr(R.string.cpage_standing_nights_done)
                phase == CrewPhase.RUN -> tr(R.string.cpage_standing_day, ownDay, ownNights)
                else -> trn(R.plurals.cpage_standing_finished, finishedDays)
            }
}

/** The whole line for a crew waiting on its midnight. */
private fun startsLine(ms: Long): String =
    if (ms < 60_000L) tr(R.string.cpage_standing_starts_any_moment) else tr(R.string.cpage_standing_starts_in, untilStart(ms))

/** "9h 14m", for the wait between filling and midnight. Never seconds: nobody is counting. */
fun untilStart(ms: Long): String {
    val minutes = (ms / 60_000L).coerceAtLeast(0L)
    val hours = minutes / 60
    return when {
        hours < 1L -> tr(R.string.common_time_minutes, minutes)
        else -> tr(R.string.cpage_wait_hours_minutes, hours, minutes % 60)
    }
}
