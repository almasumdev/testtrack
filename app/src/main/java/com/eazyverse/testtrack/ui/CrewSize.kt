package com.eazyverse.testtrack.ui

/*
 * How big a crew is and what that asks of a night. The server keeps the size per crew, so a new
 * crew of sixteen fills beside a run of fifteen and each says its own number.
 */

/** Every app in it but the reader's own, which is what a member opens each night. */
val Crew.others: Int get() = size - 1

/** The size of the crew the next seat goes into: the one filling, or a new one when none is. */
fun nextSize(open: Crew?): Int = open?.size ?: CrewRules.SEATS

/** Of [crews], those the reader has an app in that have filled: the ones a night is owed to. */
fun filledIn(crews: List<Crew>): List<Crew> =
    crews.filter { it.role == CrewRole.MEMBER && !it.out && !it.filling && (it.phase == CrewPhase.LOBBY || it.phase == CrewPhase.RUN) }

/** Of [crews], the runs that still ask the reader for a night, as a member or a volunteer. */
fun askingIn(crews: List<Crew>): List<Crew> =
    crews.filter { it.phase == CrewPhase.RUN && !it.out && !it.nightsDone && it.volunteer?.ended != true }

/**
 * Apps a night for an account with [filled] crews that have filled, which the profile counts
 * without their sizes. One of them not in [crews] yet counts as a crew that does not say.
 */
fun appsANight(
    filled: Int,
    crews: List<Crew>,
): Int {
    val known = filledIn(crews).take(filled)
    return known.sumOf { it.others } + (filled - known.size) * (CrewRules.OLD_SEATS - 1)
}
