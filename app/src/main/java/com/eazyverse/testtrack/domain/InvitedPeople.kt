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
 * The one line under a person's name. [startDays] is the days a new member has to start a first
 * crew, for the expired line.
 */
fun invitedLine(
    p: InvitedPerson,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    startDays: Int = 60,
): String =
    when (p.status) {
        InviteStatus.WAITING ->
            when (val days = p.deadline?.let { daysLeft(it, now, zone) }) {
                null -> "Waiting for a crew"
                0 -> "Waiting for a crew, last day"
                1 -> "Waiting for a crew, 1 day left"
                else -> "Waiting for a crew, $days days left"
            }
        InviteStatus.IN_CREW ->
            p.crewDay?.let { "In a crew, day $it of ${p.crewDays}" } ?: "In a crew"
        InviteStatus.PAID -> "Paid. You got ${p.youGot} tix"
        InviteStatus.THEM_ONLY -> "Crew finished. Only they got tix"
        InviteStatus.NOT_FINISHED -> "Crew didn't finish"
        InviteStatus.EXPIRED -> "Expired. No crew in $startDays days"
        InviteStatus.NOT_COUNTED -> "Didn't count. No tix were paid"
        InviteStatus.GONE -> "Left TestTrack"
        InviteStatus.OTHER -> "Joined from your link"
    }

/**
 * How many characters of a [line] are its state word, to draw in the state's colour: up to the
 * first comma or full stop ("Paid", "Waiting for a crew"), or all of it when it has neither.
 */
fun invitedLead(line: String): Int {
    val at = line.indexOfFirst { it == ',' || it == '.' }
    return if (at < 0) line.length else at
}
