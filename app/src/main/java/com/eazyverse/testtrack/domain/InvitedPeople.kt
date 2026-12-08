package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.net.InvitedWire
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/*
 * The "People you invited" list: where each invite stands, in one plain line. Pure, so the desk
 * tests cover every wording.
 */

/** Where an invite stands. The server sends it as a lowercase word. */
enum class InviteStatus { WAITING, PAID, LIMIT, THEM_ONLY, EXPIRED, NOT_COUNTED, GONE, OTHER }

/** The status for the server's word; anything new the server adds reads as [InviteStatus.OTHER]. */
fun inviteStatusOf(wire: String): InviteStatus =
    when (wire) {
        "waiting" -> InviteStatus.WAITING
        "paid" -> InviteStatus.PAID
        "limit" -> InviteStatus.LIMIT
        "them_only" -> InviteStatus.THEM_ONLY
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
)

fun InvitedWire.toPerson(): InvitedPerson =
    InvitedPerson(
        id = id,
        name = name,
        photo = photo,
        joinedAt = instantOf(joinedAt),
        deadline = instantOf(deadline),
        status = inviteStatusOf(status),
        youGot = youGot,
        theyGot = theyGot,
    )

private const val DAY_SECONDS = 24 * 60 * 60L

/** Whole days until [deadline], rounded up so the last hours still read as a day; never below 0. */
fun daysLeft(
    deadline: Instant,
    now: Instant,
): Int {
    val seconds = Duration.between(now, deadline).seconds
    if (seconds <= 0) return 0
    return ((seconds + DAY_SECONDS - 1) / DAY_SECONDS).toInt()
}

/** The one line under a person's name. */
fun invitedLine(
    p: InvitedPerson,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    when (p.status) {
        InviteStatus.WAITING -> {
            val days = p.deadline?.let { daysLeft(it, now) } ?: 0
            when {
                days <= 0 -> "Waiting for a first crew"
                days == 1 -> "Waiting for a first crew, 1 day left"
                else -> "Waiting for a first crew, $days days left"
            }
        }
        InviteStatus.PAID -> "Crew started, you got ${p.youGot} tix"
        InviteStatus.LIMIT -> "Crew started. You were at your invite limit"
        InviteStatus.THEM_ONLY -> "Crew started. Only they got tix"
        InviteStatus.EXPIRED ->
            p.deadline?.let { "No crew started by ${shortDate(it, zone)}" } ?: "No crew was started"
        InviteStatus.NOT_COUNTED -> "This invite didn't qualify"
        InviteStatus.GONE -> "Account closed"
        InviteStatus.OTHER -> "Joined from your link"
    }
