package com.eazyverse.testtrack.domain

/*
 * Which apps a feedback run goes through, and in what order. docs/crew.md, Private feedback.
 */

/** One other app of a crew, as far as a feedback run needs to know it. */
data class FeedbackCandidate(
    val seatId: String,
    val packageName: String,
    /** The reader's last night to send it; 0 when the server named none. */
    val dueDay: Int,
    /** The feedback is in, or its picture is on the way. */
    val sent: Boolean,
    /** The reader reported it, which excuses them from it. */
    val reported: Boolean,
    val installed: Boolean,
    /** Known to come from somewhere other than Google Play. */
    val sideloaded: Boolean,
)

/** Why an app is not part of a run. */
enum class FeedbackLeftOut { DONE, REPORTED, NOT_INSTALLED, NOT_FROM_PLAY, NO_PACKAGE }

/** Why [app] is left out of a run, or null when the run takes it. */
fun feedbackLeftOut(app: FeedbackCandidate): FeedbackLeftOut? =
    when {
        app.sent -> FeedbackLeftOut.DONE
        app.reported -> FeedbackLeftOut.REPORTED
        app.packageName.isBlank() -> FeedbackLeftOut.NO_PACKAGE
        !app.installed -> FeedbackLeftOut.NOT_INSTALLED
        app.sideloaded -> FeedbackLeftOut.NOT_FROM_PLAY
        else -> null
    }

/**
 * The seats of a run, in order, from [apps] in the page's order: the soonest due first, which puts
 * the overdue ones at the front, then the page's order. [lastStopped], the app that was on screen
 * when the last run was stopped, goes to the end, so one app with no feedback box on Play cannot
 * hold back all the others.
 */
fun feedbackRunOrder(
    apps: List<FeedbackCandidate>,
    lastStopped: String?,
): List<String> =
    apps
        .filter { feedbackLeftOut(it) == null }
        .distinctBy { it.seatId }
        // Stable, so apps due the same night keep the page's order.
        .sortedWith(
            compareBy<FeedbackCandidate> { it.seatId == lastStopped }
                .thenBy { if (it.dueDay > 0) it.dueDay else Int.MAX_VALUE },
        ).map { it.seatId }
