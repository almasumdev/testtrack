package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AfterRefusal
import com.eazyverse.testtrack.domain.OpensForm
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.clockTime
import com.eazyverse.testtrack.domain.closeTo
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.leftToAnswer
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.domain.shortDate
import com.eazyverse.testtrack.domain.shownPhrase
import com.eazyverse.testtrack.domain.timeLeft
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import java.time.Instant
import java.time.ZoneId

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

/** What to do next, for a review in progress. [hour24] is the phone's own clock setting. */
internal fun mineNext(
    review: MyReview,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    hour24: Boolean = false,
): String =
    when (review.state) {
        "claimed" -> claimedLine(review, now, zone, hour24)
        "installed" ->
            if (review.isLive) {
                liveUseLine(review, now, hour24)
            } else {
                trn(R.plurals.circle_next_use_minutes, FeedRules.CLOSED_USE_SECONDS / 60)
            }
        "used" -> tr(if (review.isLive) R.string.circle_next_review_on_play else R.string.circle_next_feedback_on_play)
        "checking" -> tr(R.string.circle_next_retake)
        else -> ""
    }

/** A review not installed yet: paused by a report, or where its hold on the slot stands. */
private fun claimedLine(
    review: MyReview,
    now: Instant,
    zone: ZoneId,
    hour24: Boolean,
): String {
    if (review.held) return tr(R.string.circle_next_paused)
    return when (val hold = review.slotHold(now)) {
        is SlotHold.Held -> tr(R.string.circle_next_install_by, clockTime(hold.until, hour24, zone))
        SlotHold.Over -> tr(R.string.circle_next_start_again)
        SlotHold.NoSlots -> tr(R.string.circle_next_no_slots)
        // The hour as well only for today: with "tomorrow" it would not fit.
        is SlotHold.WaitUntil -> {
            val today = hold.at?.takeIf { it.atZone(zone).toLocalDate() == now.atZone(zone).toLocalDate() }
            if (today != null) {
                tr(R.string.circle_next_try_at, clockTime(today, hour24, zone))
            } else {
                tr(R.string.circle_next_try_tomorrow)
            }
        }
        SlotHold.None -> tr(R.string.circle_next_install)
    }
}

/** Who has the review now, for one that is sent. */
internal fun mineWaitingWith(
    review: MyReview,
    now: Instant = Instant.now(),
): String =
    when (review.afterRefusal(now)) {
        AfterRefusal.None -> tr(R.string.circle_with_developer)
        is AfterRefusal.Answering -> tr(R.string.circle_with_you)
        is AfterRefusal.Deciding -> tr(R.string.circle_with_team)
    }

/** The last line of a sent review: when it went or why it pays half; refused, the time to answer. */
internal fun mineWaitNote(
    review: MyReview,
    zone: ZoneId = ZoneId.systemDefault(),
    now: Instant = Instant.now(),
): String =
    when (val after = review.afterRefusal(now)) {
        AfterRefusal.None -> sentNote(review, zone)
        is AfterRefusal.Answering -> after.leftToAnswer(now) ?: tr(R.string.circle_note_answer_once)
        is AfterRefusal.Deciding -> tr(if (after.answered) R.string.circle_note_answer_in else R.string.circle_note_answer_over)
    }

private fun sentNote(
    review: MyReview,
    zone: ZoneId,
): String =
    when {
        review.noBox -> tr(R.string.circle_note_half)
        else -> mineDate(review.submittedAt, zone)?.let { tr(R.string.circle_note_sent_on, it) } ?: tr(R.string.circle_note_sent)
    }

/** How a decided review ended, with the day where the server gave one. */
internal fun mineHistory(
    review: MyReview,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    val on = mineDate(review.decidedAt, zone)
    return when (review.state) {
        "approved" -> on?.let { tr(R.string.circle_history_paid_on, it) } ?: tr(R.string.circle_history_paid)
        "rejected" ->
            review.reason.trim().let {
                if (it.isEmpty()) tr(R.string.circle_refused) else tr(R.string.circle_history_refused_why, shownPhrase(it))
            }
        "expired" -> on?.let { tr(R.string.circle_history_ran_out_on, it) } ?: tr(R.string.circle_ran_out)
        "abandoned" ->
            if (review.requestClosed) {
                on?.let { tr(R.string.circle_history_closed_on, it) } ?: tr(R.string.circle_history_closed)
            } else {
                on?.let { tr(R.string.circle_history_given_up_on, it) } ?: tr(R.string.circle_given_up)
            }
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
): String = timeLeft(until, now, R.string.common_time_left, daysOnly = true)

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
    hour24: Boolean = false,
): String {
    if (review.timing >= FeedRules.LIVE_TIMING) return pacedUseLine(review, now, hour24)
    val opens = instantOf(review.opensAt)
    return when {
        review.daysUsed >= 2 && opens != null && opens.isAfter(now) ->
            tr(R.string.circle_next_opens, opensShort(opens, now, hour24))
        review.daysUsed >= 2 && review.usedEnough -> tr(R.string.circle_next_ready)
        review.daysUsed >= 2 -> tr(R.string.circle_next_use_longer)
        review.usedEnough || review.daysUsed == 1 -> tr(R.string.circle_next_another_day)
        else -> tr(R.string.circle_next_two_days)
    }
}

/**
 * The same under timing 2, by the server's times: the first visit, when to come back, the second
 * visit, then when it opens. "Back tomorrow 12:30 PM" is the longest.
 */
private fun pacedUseLine(
    review: MyReview,
    now: Instant,
    hour24: Boolean,
): String {
    val minutes = FeedRules.LIVE_STEP_SECONDS / 60
    val again = instantOf(review.useAgainFrom)
    val opens = instantOf(review.reviewFrom)
    return when {
        !review.firstVisitDone -> trn(R.plurals.circle_next_use_minutes, minutes)
        !review.secondVisitDone && again != null && again.isAfter(now) ->
            tr(R.string.circle_next_back, opensShort(again, now, hour24))
        !review.secondVisitDone -> trn(R.plurals.circle_next_use_more, minutes)
        opens != null && opens.isAfter(now) -> tr(R.string.circle_next_opens, opensShort(opens, now, hour24))
        else -> tr(R.string.circle_next_ready)
    }
}

private fun opensShort(
    at: Instant,
    now: Instant,
    hour24: Boolean,
): String = opensWhen(at, now, hour24 = hour24, form = OpensForm.SHORT)
