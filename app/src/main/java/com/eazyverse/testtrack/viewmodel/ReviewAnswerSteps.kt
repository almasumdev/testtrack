package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.net.Uri
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.ui.ReviewViewModel
import com.eazyverse.testtrack.ui.Snacks

// The review page's answers that end or reshape the reviewer's part, beside the view model.

/** The reviewer's one answer to a refusal: words, a picture, or both. */
fun ReviewViewModel.reply(
    activity: Activity,
    text: String,
    picture: Uri?,
) {
    val current = job ?: return
    run(waits = true, onOffline = { Snacks.offline { reply(activity, text, picture) } }) {
        keep(current.copy(review = replyWithPicture(activity, current, text, picture)))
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
        val next = current.copy(review = Api.reportPost(current.review.postId, reason, note))
        keep(next)
        if (next.held) {
            Snacks.done("Sent. We'll tell you when it's fixed.")
        } else {
            dropProof(current.review.id)
            onDone()
        }
    }
}

/** Give the slot back so somebody else can take it. Whatever was kept for it goes too. */
fun ReviewViewModel.abandon(onDone: () -> Unit) {
    val current = job ?: return
    run(waits = true, onOffline = { Snacks.offline { abandon(onDone) } }) {
        keep(current.copy(review = Api.abandon(current.review.id)))
        dropProof(current.review.id)
        onDone()
    }
}
