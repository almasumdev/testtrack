package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.time.Instant

/*
 * The owner's side of a feedback request, after the asking: what came in and how each ended.
 * Plain values, like Waiting.kt beside it.
 */

/** One of this account's own requests for feedback. */
data class Request(
    val id: String,
    val appName: String,
    val packageName: String = "",
    val isLive: Boolean = true,
    val reward: Int = 0,
    val bought: Int = 0,
    val done: Int = 0,
    /** Slots nobody has taken yet. */
    val open: Int = 0,
    val closed: Boolean = false,
    /** What closing it now would give back. */
    val refundable: Int = 0,
    val reviews: List<RequestReview> = emptyList(),
    /** The app's icon as its owner's My apps has it; empty where it has none, or from an older server. */
    val icon: String = "",
    /** Paused: off the feed because enough testers could not install it, until the developer says it is fixed. */
    val unlisted: Boolean = false,
    /** Why testers could not install it, newest first, without who said so. Fixed ones stay on the list, marked not open. */
    val reports: List<InstallReport> = emptyList(),
    /** Reports the developer has not fixed yet. From an older server, all of them. */
    val openReports: Int = reports.count { it.open },
    /** How many open reports pause it. An older server pauses at two. */
    val reportsToPause: Int = 2,
    /** What it asks of each reviewer (stars, written or detailed), and the characters that takes. */
    val feedback: String = "stars",
    val needsChars: Int = 0,
    /** Its ready-written reviews, in the order they are handed out. */
    val readyTexts: List<String> = emptyList(),
    /** When it was asked for, in epoch milliseconds; null from an older server. */
    val createdAt: Long? = null,
    /** When it was closed or filled, in epoch milliseconds; null while open or unknown. */
    val closedAt: Long? = null,
    /** The tix that came back when it closed; null when not known. */
    val refunded: Int? = null,
    /** The testers group its app is shared with. */
    val testerGroup: String = FIRST_GROUP,
    /** Its text for testers: what to look at, and often how to sign in. Never logged. */
    val ask: String = "",
    /** How often [ask] can still be changed today; null when not known. */
    val askChangesLeft: Int? = null,
) {
    /** The developer can tap Fixed: it is paused, or testers have told them it will not install. */
    val canFix: Boolean get() = !closed && (unlisted || openReports > 0)

    /** The reports still waiting on a fix, in the order they came. */
    val openReportList: List<InstallReport> get() = reports.filter { it.open }
}

/** One review a request has had. */
data class RequestReview(
    val id: String,
    val state: String,
    val reviewerName: String = "",
    val proofRef: String = "",
    val written: String = "",
    val reason: String = "",
    /** A refusal's outcome: open, upheld, overturned or accepted; null if it was never refused. */
    val outcome: String? = null,
    /** When a submitted one accepts itself, in epoch milliseconds. */
    val decideBy: Long? = null,
    /** Whether they used the ready-written review they were given: used, changed or own. */
    val textUse: String? = null,
    /** Sent in TestTrack because Play showed no review box: pays half. */
    val noBox: Boolean = false,
    /** The new screenshot sent after the owner could not find it on Play; blank for none. */
    val recheckedRef: String = "",
    /** The owner asked for a new screenshot (once); with the state rejected, none came. */
    val checked: Boolean = false,
    /** The first screenshot, when it was swapped for a new one (then [proofRef] is the new one); blank otherwise. */
    val firstProofRef: String = "",
    /** The reviewer's note with the swapped screenshot; blank for none. */
    val updateNote: String = "",
    /** When the screenshot was swapped, in epoch milliseconds; null when it was not. */
    val updatedAt: Long? = null,
    /** What each side showed once it was refused. */
    val evidence: Evidence = Evidence(),
    /** Refused: until when the reviewer can answer, in the server's words (see [afterRefusalOf]). */
    val answerUntil: String? = ANSWER_TIME_UNKNOWN,
    /** Set when [reviewerName] is one the server gave itself. */
    val reviewerNameKey: String = "",
) {
    /** Whose turn it is on a refused one. A reply is never blank on both sides, so either is an answer. */
    fun afterRefusal(now: Instant = Instant.now()): AfterRefusal =
        afterRefusalOf(state, evidence.reply.isNotBlank() || evidence.replyProofRef.isNotBlank(), answerUntil, now)

    /** Refused and not decided yet: the owner can still accept it. */
    val canAcceptLater: Boolean get() = state == "disputed" && outcome == "open"
}

/** How a sent text compares with the ready-written review its reviewer was given, in words. */
fun textUseLabel(use: String?): String? =
    when (use) {
        "used" -> tr(R.string.circle_text_used)
        "changed" -> tr(R.string.circle_text_changed)
        "own" -> tr(R.string.circle_text_own)
        else -> null
    }

/** Where one review of your app stands, in a few words. */
fun requestReviewStatus(
    review: RequestReview,
    now: Instant = Instant.now(),
): String =
    when (review.state) {
        "claimed", "installed", "used" -> tr(R.string.circle_status_in_progress)
        "checking" -> tr(R.string.circle_status_new_picture)
        "submitted" -> tr(R.string.circle_status_on_you)
        "approved" ->
            when (review.outcome) {
                "overturned" -> tr(R.string.circle_status_paid_dispute)
                "accepted" -> tr(R.string.circle_status_accepted_late)
                else -> tr(R.string.circle_accepted)
            }
        "disputed" ->
            tr(
                if (review.afterRefusal(now) is AfterRefusal.Answering) {
                    R.string.circle_status_their_answer
                } else {
                    R.string.circle_refused_deciding
                },
            )
        "rejected" ->
            tr(
                if (review.checked && review.recheckedRef.isBlank()) {
                    R.string.circle_status_no_picture
                } else {
                    R.string.circle_status_upheld
                },
            )
        "abandoned" -> tr(R.string.circle_given_up)
        "expired" -> tr(R.string.circle_ran_out)
        else -> review.state
    }

/**
 * One tester who could not install the app, in the fixed reason's words and their own note.
 *
 * [reason] is the reason's code and [sent] the server's short words for it; [open] is false once the
 * developer fixed it.
 */
data class InstallReport(
    val label: String,
    val note: String = "",
    val sent: String = "",
    val open: Boolean = true,
    val reason: String = "",
) {
    /** The same reason in a few words for a chip. */
    val shortLabel: String get() = installShortLabel(reason, label, sent)
}
