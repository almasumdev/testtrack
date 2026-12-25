package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.net.Uri
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.HoldCheck
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.ui.ReviewJob
import com.eazyverse.testtrack.ui.ReviewViewModel
import com.eazyverse.testtrack.ui.Snacks
import java.io.IOException

// The review page's answers that end or reshape the reviewer's part, beside the view model.

/**
 * The reviewer's one answer to a refusal: words, a picture, or both. Too late, or already decided,
 * the server says so and the review is read again, so the page stops offering an answer.
 */
fun ReviewViewModel.reply(
    activity: Activity,
    text: String,
    picture: Uri?,
) {
    val current = job ?: return
    run(waits = true, onOffline = { Snacks.offline { reply(activity, text, picture) } }) {
        val answered =
            try {
                replyWithPicture(activity, current, text, picture)
            } catch (e: ApiError) {
                if (e.status != 409) throw e
                val over = e.code == ANSWER_OVER
                // The page moves on at once, even when the fresh read below does not get through.
                if (over) keep(current.copy(review = current.review.copy(answerUntil = null)))
                refreshReview(current)
                if (!over) throw e
                Snacks.error(tr(R.string.review_answer_over))
                return@run
            }
        keep(current.copy(review = answered))
    }
}

/**
 * It would not install: the developer is told why and nothing counts against you.
 *
 * Told to hold (a new server), the review stays claimed with its clock stopped, so the page stays
 * and what was kept for it is not dropped. Otherwise the slot goes back, as it always did.
 */
fun ReviewViewModel.report(
    reason: String,
    note: String,
    onDone: () -> Unit,
) {
    val current = job ?: return
    run(waits = true, onOffline = { Snacks.offline { report(reason, note, onDone) } }) {
        val next =
            try {
                current.copy(review = Api.reportPost(current.review.postId, reason, note))
            } catch (e: ApiError) {
                // No reports left: show the server's line, and fetch the review again so the button goes.
                if (e.status == 409 && e.details["reason"] in SPENT_REPORTS) refreshReview(current)
                throw e
            }
        keep(next)
        app?.let { HoldCheck.cancel(it, current.review.id) }
        if (next.held) {
            Snacks.done(tr(R.string.review_report_sent))
        } else {
            dropProof(current.review.id)
            onDone()
        }
    }
}

/** The 409 code for an answer sent after its 24 hours. */
private const val ANSWER_OVER = "answer_over"

/** The 409 reasons that mean this tester has no "can't install" report left on this request. */
private val SPENT_REPORTS = setOf("report_limit", "already_reported")

/** Read this review again from the server; a failed read leaves the page as it was. */
private suspend fun ReviewViewModel.refreshReview(current: ReviewJob) {
    val fresh =
        try {
            Api.myReviews().firstOrNull { it.id == current.review.id }
        } catch (_: ApiError) {
            null
        } catch (_: IOException) {
            null
        } ?: return
    keep(current.copy(review = fresh))
}

/** Give the slot back so somebody else can take it. Whatever was kept for it goes too. */
fun ReviewViewModel.abandon(onDone: () -> Unit) {
    val current = job ?: return
    run(waits = true, onOffline = { Snacks.offline { abandon(onDone) } }) {
        keep(current.copy(review = Api.abandon(current.review.id)))
        app?.let { HoldCheck.cancel(it, current.review.id) }
        dropProof(current.review.id)
        onDone()
    }
}
