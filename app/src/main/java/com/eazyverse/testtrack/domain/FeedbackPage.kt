package com.eazyverse.testtrack.domain

/**
 * Whether the Play page a feedback run asked for is the one on screen, so a picture is never of the
 * app before it. Play is often in front already when the next page is asked for, so "Play is in
 * front" says nothing by itself: what does is Play's screen resuming after the page was asked for,
 * which it logs even when it was on top.
 */
enum class FeedbackPage {
    /** On its way. */
    OPENING,

    /** On screen: the camera may work. */
    READY,

    /** Not there: it is offered to be opened. */
    AWAY,
}

/** What is known about the page asked for. [resumedAt], [askedAt] and [now] are the phone's clock. */
data class FeedbackPageSigns(
    /** The phone's usage record could be read. */
    val access: Boolean,
    /** Play is in front. Always true without [access], since nothing can be checked then. */
    val playInFront: Boolean,
    /** When Play's screen last resumed, or null. */
    val resumedAt: Long?,
    val askedAt: Long,
    val now: Long,
    /** Since the page was asked for, by a clock that cannot be set. */
    val sinceAskedMs: Long,
    /** This page was already seen on screen. */
    val seen: Boolean,
    /** The run's first page, which Play has to start for. */
    val first: Boolean,
    /** Opened again by hand after it did not show. */
    val secondTry: Boolean,
)

/** The least a page is given to draw once Play has resumed, or without usage access for the first one. */
const val FEEDBACK_OPEN_MIN_MS = 1_200L

/** Without usage access, what every later page is given: Play still shows the one before at first. */
const val FEEDBACK_BLIND_MIN_MS = 3_000L

/** How long the page has to show before it is offered again. */
const val FEEDBACK_OPEN_LIMIT_MS = 8_000L

fun feedbackPage(signs: FeedbackPageSigns): FeedbackPage =
    with(signs) {
        // Once it showed, going to another app and back to Play is enough.
        if (seen) return if (playInFront) FeedbackPage.READY else FeedbackPage.AWAY
        val waiting = if (sinceAskedMs < FEEDBACK_OPEN_LIMIT_MS) FeedbackPage.OPENING else FeedbackPage.AWAY
        if (!playInFront) return waiting
        if (!access) {
            val min = if (first) FEEDBACK_OPEN_MIN_MS else FEEDBACK_BLIND_MIN_MS
            return if (sinceAskedMs >= min) FeedbackPage.READY else waiting
        }
        if (resumedAt != null && resumedAt >= askedAt) {
            return if (now - resumedAt >= FEEDBACK_OPEN_MIN_MS) FeedbackPage.READY else FeedbackPage.OPENING
        }
        // A phone that logs it some other way is not left stuck: the second time, Play in front will do.
        if (secondTry && sinceAskedMs >= FEEDBACK_OPEN_LIMIT_MS) FeedbackPage.READY else waiting
    }
