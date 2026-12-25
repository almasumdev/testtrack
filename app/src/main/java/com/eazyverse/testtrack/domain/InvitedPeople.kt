package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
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
                null -> tr(R.string.you_invited_waiting)
                0 -> tr(R.string.you_invited_waiting_last_day)
                else -> trn(R.plurals.you_invited_waiting_days, days)
            }
        InviteStatus.IN_CREW ->
            p.crewDay?.let { tr(R.string.you_invited_in_crew_day, it, p.crewDays) } ?: tr(R.string.you_invited_in_crew)
        InviteStatus.PAID -> tr(R.string.you_invited_paid, trn(R.plurals.common_tix, p.youGot))
        InviteStatus.THEM_ONLY -> tr(R.string.you_invited_them_only)
        InviteStatus.NOT_FINISHED -> tr(R.string.you_invited_not_finished)
        InviteStatus.EXPIRED -> trn(R.plurals.you_invited_expired, startDays)
        InviteStatus.NOT_COUNTED -> tr(R.string.you_invited_not_counted)
        InviteStatus.GONE -> tr(R.string.you_invited_gone)
        InviteStatus.OTHER -> tr(R.string.you_invited_other)
    }

/** [invitedMarked] as it reads, with no marks. */
fun invitedLine(
    p: InvitedPerson,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    startDays: Int = 60,
): String = invitedMarked(p, now, zone, startDays).replace("[b]", "").replace("[/b]", "")
