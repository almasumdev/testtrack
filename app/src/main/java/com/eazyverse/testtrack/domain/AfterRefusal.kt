package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.time.Duration
import java.time.Instant

/*
 * What happens to a review once its developer refuses it: the reviewer has a day to answer once,
 * then the TestTrack team decides. The server rules on all of it; this only reads its answer
 * against the clock.
 */

/** Whose turn it is on a refused review. Every time here is on this phone's clock. */
sealed interface AfterRefusal {
    /** Not a refused review waiting on anybody. */
    data object None : AfterRefusal

    /** The reviewer can still answer, by [until]; null from an older server, which names no time. */
    data class Answering(
        val until: Instant?,
    ) : AfterRefusal

    /** With the TestTrack team: the reviewer [answered], or their time ran out. */
    data class Deciding(
        val answered: Boolean,
    ) : AfterRefusal
}

/** The server left `answer_until` out: one from before the time to answer. A null means the time is over. */
const val ANSWER_TIME_UNKNOWN = ""

/** [state], [answered] and [answerUntil] are the server's words on the review. */
fun afterRefusalOf(
    state: String,
    answered: Boolean,
    answerUntil: String?,
    now: Instant,
    ahead: Duration = ServerClock.ahead,
): AfterRefusal {
    if (state != "disputed") return AfterRefusal.None
    if (answered) return AfterRefusal.Deciding(answered = true)
    if (answerUntil == null) return AfterRefusal.Deciding(answered = false)
    val until = instantOf(answerUntil)?.let { ServerClock.onPhone(it, ahead) } ?: return AfterRefusal.Answering(null)
    return if (now.isBefore(until)) AfterRefusal.Answering(until) else AfterRefusal.Deciding(answered = false)
}

/** "23h left to answer", or null when it is not the reviewer's turn or no time is known. */
fun AfterRefusal.leftToAnswer(now: Instant): String? =
    (this as? AfterRefusal.Answering)?.until?.let { timeLeft(it.toEpochMilli(), now.toEpochMilli(), R.string.common_time_left_to_answer) }
