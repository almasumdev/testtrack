package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTest
import com.eazyverse.testtrack.viewmodel.PrivateTester

/*
 * Private testers in the shapes the screens draw: the owner's grid and tiles, built on the crew's
 * own [CrewTester], and the lines the person asked reads. Pure values, tested on a desk.
 *
 * No night is owed here, so nothing is ever a miss: a night opened is the solid square, a night
 * not opened is the grey one a crew uses for a night not owed.
 */

/** One square per night of the run; none at all for somebody who has not said yes. */
internal fun privateSquares(
    tester: PrivateTester,
    runDays: Int,
): List<Square> {
    if (tester.firstNight <= 0) return emptyList()
    val opened =
        tester.nights
            .filter { it.opened }
            .map { it.day }
            .toSet()
    val listed = tester.nights.map { it.day }.toSet()
    val testing = tester.state == PrivateState.ACCEPTED
    return (1..runDays).map { day ->
        when {
            day < tester.firstNight -> Square.BEFORE
            day in opened -> Square.PICTURE
            testing && day == tester.day -> Square.TONIGHT
            day in listed -> Square.NOT_OWED
            else -> Square.TO_COME
        }
    }
}

/** The short line under their name on the owner's list. */
internal fun privateLineOf(tester: PrivateTester): Pair<String, Tone> =
    when (tester.state) {
        PrivateState.INVITED -> tr(R.string.lobby_tester_invited) to Tone.QUIET
        PrivateState.DECLINED -> tr(R.string.lobby_tester_declined) to Tone.BAD
        PrivateState.LEFT -> tr(R.string.lobby_tester_left) to Tone.QUIET
        PrivateState.ENDED -> tr(R.string.lobby_tester_ended) to Tone.QUIET
        PrivateState.REMOVED -> tr(R.string.lobby_tester_removed) to Tone.QUIET
        PrivateState.ACCEPTED ->
            if (tester.openedTonight) {
                tr(R.string.lobby_opened_tonight) to Tone.OK
            } else {
                tr(R.string.lobby_not_opened_tonight) to Tone.QUIET
            }
    }

/** A private tester as the grid and the tile draw a crew's tester. */
internal fun privateTesterOf(
    tester: PrivateTester,
    runDays: Int,
): CrewTester {
    val (line, tone) = privateLineOf(tester)
    return CrewTester(
        id = tester.id,
        name = tester.name,
        photo = tester.photo,
        email = tester.email,
        day = tester.day,
        days = tester.openedDays,
        line = line,
        tone = tone,
        squares = privateSquares(tester, runDays),
        openedTonight = tester.openedTonight,
        // Not testing now: their line says it all, with no day beside it.
        over = tester.state != PrivateState.ACCEPTED,
        firstNight = tester.firstNight.coerceAtLeast(1),
    )
}

/** Beside the name: the nights they have been in since they said yes; blank before. */
internal fun privateNightsLabel(tester: PrivateTester): String =
    tester.nights.size.let { if (it > 0) trn(R.plurals.common_nights, it) else "" }

/** The owner's list in the order it reads: testing (opened tonight first), asked, then the rest. */
internal fun privateOrder(testers: List<PrivateTester>): List<PrivateTester> =
    testers.sortedWith(
        compareBy(
            {
                when (it.state) {
                    PrivateState.ACCEPTED -> 0
                    PrivateState.INVITED -> 1
                    else -> 2
                }
            },
            { !it.openedTonight },
        ),
    )

/** The grid's chip: how many of those testing now opened the app tonight. */
internal fun privateChipOf(testers: List<PrivateTester>): Pair<String, Tone> {
    val testing = testers.filter { it.state == PrivateState.ACCEPTED }
    if (testing.isEmpty()) return tr(R.string.lobby_tester_nobody) to Tone.QUIET
    return tr(R.string.lobby_tester_opened_of, testing.count { it.openedTonight }, testing.size) to Tone.ACCENT
}

/** When testing ends: with the crew, said in days. */
internal fun privateEndsLine(
    crewName: String,
    daysLeft: Int,
): String =
    if (daysLeft <= 0) {
        tr(R.string.lobby_private_ends_tonight, crewName)
    } else {
        trn(R.plurals.lobby_private_ends_in, daysLeft, crewName, daysLeft)
    }

/** Why an ask the reader said yes to stopped, as far as the phone can tell. */
internal fun PrivateTest.stoppedLine(): String =
    if (runOver) tr(R.string.lobby_stopped_crew_ended, crewShown(crewName)) else tr(R.string.lobby_stopped_owner, ownerName)

/** [stoppedLine] as a full sentence, where it stands as text rather than a label. */
internal fun PrivateTest.stoppedSentence(): String =
    if (runOver) {
        tr(R.string.lobby_stopped_crew_ended_sentence, crewShown(crewName))
    } else {
        tr(R.string.lobby_stopped_owner_sentence, ownerName)
    }

/** How it is going, for the person testing: nights opened, and who sees them. */
internal fun PrivateTest.openedLine(): String =
    if (nightsIn <= 0) {
        tr(R.string.lobby_opened_none, ownerName)
    } else {
        trn(R.plurals.lobby_opened_of, nightsIn, openedDays, nightsIn, ownerName)
    }
