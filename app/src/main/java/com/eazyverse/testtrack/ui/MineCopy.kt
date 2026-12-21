package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.closeTo
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.timeLeft
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/*
 * The words on a My reviews ticket. Each line has to fit beside the app's mark without wrapping,
 * so the next steps are kept to about 24 characters.
 */

/** Where a review in progress has got to, out of the four steps. */
internal fun mineStep(review: MyReview): Int =
    when (review.state) {
        "claimed" -> 1
        "installed" -> 2
        "checking" -> 4
        else -> 3
    }

/** What to do next, for a review in progress. */
internal fun mineNext(
    review: MyReview,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    when (review.state) {
        "claimed" -> claimedLine(review, now, zone)
        "installed" -> if (review.isLive) liveUseLine(review, now) else "Use it for ${FeedRules.CLOSED_USE_SECONDS / 60} minutes"
        "used" -> if (review.isLive) "Review it on Play" else "Send feedback on Play"
        "checking" -> "Retake your screenshot"
        else -> ""
    }

/** A review not installed yet: paused by a report, or where its hold on the slot stands. */
private fun claimedLine(
    review: MyReview,
    now: Instant,
    zone: ZoneId,
): String {
    if (review.held) return "Paused: can't install"
    return when (val hold = review.slotHold(now)) {
        is SlotHold.Held -> "Install by " + DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(hold.until.atZone(zone))
        SlotHold.Over -> "Start again for a slot"
        SlotHold.NoSlots -> "No slots left"
        is SlotHold.WaitUntil -> "Try again tomorrow"
        SlotHold.None -> "Install from Play"
    }
}

/** Who has the review now, for one that is sent. */
internal fun mineWaitingWith(review: MyReview): String = if (review.state == "disputed") "Members are deciding" else "With the developer"

/** The last line of a sent review: when it went, why it pays half, or what was asked for. */
internal fun mineWaitNote(
    review: MyReview,
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    when {
        review.state == "disputed" -> "You asked for a second look"
        review.noBox -> "Sent here, so it pays half"
        else -> mineDate(review.submittedAt, zone)?.let { "Sent on $it" } ?: "Sent"
    }

/** How a decided review ended, with the day where the server gave one. */
internal fun mineHistory(
    review: MyReview,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val on = mineDate(review.decidedAt, zone)
    return when (review.state) {
        "approved" -> on?.let { "Paid on $it" } ?: "Paid"
        "rejected" -> review.reason.trim().let { if (it.isEmpty()) "Refused" else "Refused. $it" }
        "expired" -> on?.let { "Ran out on $it" } ?: "Ran out"
        "abandoned" -> on?.let { "Given up on $it" } ?: "Given up"
        else -> ""
    }
}

/** "Nov 9" for a time the server sent, or null where there is none. */
internal fun mineDate(
    iso: String?,
    zone: ZoneId = ZoneId.systemDefault(),
): String? = instantOf(iso)?.let { shortDate(it, zone) }

/** When a review in progress runs out: the new screenshot's due time, or the end of a running hold. */
internal fun mineDeadline(
    review: MyReview,
    now: Instant = Instant.now(),
): Instant? = if (review.state == "checking") instantOf(review.checkBy) else (review.slotHold(now) as? SlotHold.Held)?.until

/** "2d left", "23h left", "40m left"; "Due now" once it has come. */
internal fun shortLeft(
    until: Long,
    now: Long,
): String = timeLeft(until, now, " left", daysOnly = true)

/** Under twelve hours, or held up: worth the warning colour. */
internal fun leftIsUrgent(
    review: MyReview,
    until: Long,
    now: Long,
): Boolean = review.state == "checking" || closeTo(until, now)

/**
 * Where a live review is with its two days, so a row never asks for what is already done. At most
 * 24 characters, the longest being the day it opens: "Opens tomorrow 12:30 PM".
 */
internal fun liveUseLine(
    review: MyReview,
    now: Instant = Instant.now(),
): String {
    if (review.timing >= FeedRules.LIVE_TIMING) return pacedUseLine(review, now)
    val opens = instantOf(review.opensAt)
    return when {
        review.daysUsed >= 2 && opens != null && opens.isAfter(now) -> "Opens ${opensShort(opens, now)}"
        review.daysUsed >= 2 && review.usedEnough -> "Ready for your review"
        review.daysUsed >= 2 -> "Use it a bit longer"
        review.usedEnough || review.daysUsed == 1 -> "Open it on another day"
        else -> "Use it on two days"
    }
}

/**
 * The same under timing 2, by the server's times: the first visit, when to come back, the second
 * visit, then when it opens. "Back tomorrow 12:30 PM" is the longest.
 */
private fun pacedUseLine(
    review: MyReview,
    now: Instant,
): String {
    val minutes = FeedRules.LIVE_STEP_SECONDS / 60
    val again = instantOf(review.useAgainFrom)
    val opens = instantOf(review.reviewFrom)
    return when {
        !review.firstVisitDone -> "Use it for $minutes minutes"
        !review.secondVisitDone && again != null && again.isAfter(now) -> "Back ${opensShort(again, now)}"
        !review.secondVisitDone -> "Use it $minutes more minutes"
        opens != null && opens.isAfter(now) -> "Opens ${opensShort(opens, now)}"
        else -> "Ready for your review"
    }
}

/** [opensWhen] without its filler: "today 9:40 AM", "tomorrow 9:40 AM", "Fri 9:40 AM". */
private fun opensShort(
    at: Instant,
    now: Instant,
): String =
    opensWhen(at, now)
        .replace("today at ", "today ")
        .replace("tomorrow at ", "tomorrow ")
        .replace(Regex("^on (\\p{L}{1,3})\\p{L}* at "), "$1 ")
