package com.eazyverse.testtrack.ui

import android.content.Context
import com.eazyverse.testtrack.viewmodel.CrewStrips
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.StripList

/*
 * What the Crew tab reads off its view model: counts and lists worked out from the crews it holds.
 * Kept beside the view model rather than in it, as plain reads over its state, so the class itself
 * stays the part that talks to the server.
 */

/** What the pill for a tab counts, or zero where the tab has nothing outstanding. */
fun CrewViewModel.badge(phase: CrewPhase) =
    when (phase) {
        CrewPhase.RUN -> tonight.size
        CrewPhase.LOBBY -> sentBack.size + toAnswer
        CrewPhase.OPEN -> 0
        CrewPhase.RECORD -> 0
    }

/** The crew being looked at. Only ever one of yours. */
val CrewViewModel.current: Crew?
    get() = opened?.let { id -> crews.firstOrNull { it.id == id } }

/** Whether the open crew is one you already have an app in. */
val CrewViewModel.inOpen: Boolean
    get() = open?.let { o -> crews.any { it.id == o.id && !it.out } } == true

/**
 * Everything owed tonight, across every running crew.
 *
 * One column rather than one per crew. Which crew an app belongs to is not the reason anybody
 * opens it, and a member with two runs going has one evening, not two.
 */
val CrewViewModel.tonight: List<CrewApp>
    get() = tonightIn(crews)

/** Everything settled tonight, for the count under the list. */
val CrewViewModel.doneTonight: Int
    get() = doneTonightIn(crews)

/** Apps waiting on members that this account may answer for and has not. */
val CrewViewModel.toAnswer: Int
    get() = crews.filter { it.mayVote }.sumOf { c -> c.seats.count { it.state == SeatState.CHECKING && !it.mine && it.myVote == null } }

/** Your apps sent back before a run, to fix and put in again. */
val CrewViewModel.sentBack: List<CrewSeat>
    get() = sentBackIn(crews)

/** How many runs are going. */
val CrewViewModel.running: Int
    get() = crews.count { it.phase == CrewPhase.RUN }

/** Each list's strips as drawn, kept so the next first load is drawn with as many. */
internal fun keepStrips(crews: List<Crew>) {
    CrewStrips.keep(StripList.LOBBY, crews.filter { it.phase == CrewPhase.LOBBY }.map { it.size })
    CrewStrips.keep(StripList.RUN, crews.filter { it.phase == CrewPhase.RUN && it.strip.isNotEmpty() }.map { it.strip.size })
}

/** The value moments a fresh answer can show: only fresh answers count. */
internal fun CrewViewModel.noteMoments(context: Context) {
    // A test cycle completed is TestTrack's value moment.
    ReviewMoment.noteFinished(context, crews.filter { it.phase == CrewPhase.RECORD && !it.out }.map { it.id }.toSet())
    // So is a seat that got every tix back. Unknown amounts (-1, older server) never count.
    if (!signedOut) {
        val refunded = crews.mapNotNull { it.mine }.filter { it.charged > 0 && it.refunded >= it.charged }
        ReviewMoment.noteRefunded(context, refunded.map { it.id }.toSet())
    }
}

/** Rows and rounds share the same install state, including gallery and dev demo overrides. */
fun CrewViewModel.isInstalled(
    context: Context,
    pkg: String,
): Boolean = copyOf(context, pkg).installed
