package com.eazyverse.testtrack.domain

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * The "People you invited" list: where each invite stands, in one plain line. Pure, so the desk
 * tests cover every wording.
 */

/** Where an invite stands. The server sends it as a lowercase word. */
enum class InviteStatus { WAITING, IN_CREW, PAID, THEM_ONLY, NOT_FINISHED, EXPIRED, NOT_COUNTED, GONE, OTHER }

/** The status for the server's word; anything new or old the server sends reads as [InviteStatus.OTHER]. */
fun inviteStatusOf(wire: String): InviteStatus =
    when (wire) {
        "waiting" -> InviteStatus.WAITING
        "in_crew" -> InviteStatus.IN_CREW
        "paid" -> InviteStatus.PAID
        "them_only" -> InviteStatus.THEM_ONLY
        "not_finished" -> InviteStatus.NOT_FINISHED
        "expired" -> InviteStatus.EXPIRED
        "not_counted" -> InviteStatus.NOT_COUNTED
        "gone" -> InviteStatus.GONE
        else -> InviteStatus.OTHER
    }

data class InvitedPerson(
    val id: String,
    val name: String,
    val photo: String,
    val joinedAt: Instant?,
    val deadline: Instant?,
    val status: InviteStatus,
    val youGot: Int,
    val theyGot: Int,
    /** The day of their crew while [status] is in crew; null otherwise. */
    val crewDay: Int? = null,
    val crewDays: Int = 14,
)

/**
 * Whole calendar days from today to the day of [deadline], in [zone]; never below 0. 0 is the last
 * day, so a deadline that has just passed but is not yet closed reads the same.
 */
fun daysLeft(
    deadline: Instant,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): Int {
    val days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), deadline.atZone(zone).toLocalDate())
    return days.coerceAtLeast(0).toInt()
}

/**
 * The one line under a person's name, with its state word between [b] and [/b], to draw in the
 * state's colour wherever a language puts it. [startDays] is the days a new member has to start a
 * first crew, for the expired line.
 */
fun invitedMarked(
    p: InvitedPerson,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    startDays: Int = 60,
): String =
    when (p.status) {
        InviteStatus.WAITING ->
            when (val days = p.deadline?.let { daysLeft(it, now, zone) }) {
                null -> "[b]Waiting for a crew[/b]"
                0 -> "[b]Waiting for a crew[/b], last day"
                1 -> "[b]Waiting for a crew[/b], 1 day left"
                else -> "[b]Waiting for a crew[/b], $days days left"
            }
        InviteStatus.IN_CREW ->
            p.crewDay?.let { "[b]In a crew[/b], day $it of ${p.crewDays}" } ?: "[b]In a crew[/b]"
        InviteStatus.PAID -> "[b]Paid[/b]. You got ${p.youGot} tix"
        InviteStatus.THEM_ONLY -> "[b]Only they got tix[/b]"
        InviteStatus.NOT_FINISHED -> "[b]Crew didn't finish[/b]"
        InviteStatus.EXPIRED -> "[b]Expired[/b]. No crew in $startDays days"
        InviteStatus.NOT_COUNTED -> "[b]Didn't count[/b]. No tix were paid"
        InviteStatus.GONE -> "[b]Left TestTrack[/b]"
        InviteStatus.OTHER -> "[b]Joined from your link[/b]"
    }

/** [invitedMarked] as it reads, with no marks. */
fun invitedLine(
    p: InvitedPerson,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    startDays: Int = 60,
): String = invitedMarked(p, now, zone, startDays).replace("[b]", "").replace("[/b]", "")
