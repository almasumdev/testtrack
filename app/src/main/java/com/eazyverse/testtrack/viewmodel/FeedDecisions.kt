package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.firstName
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.acceptLater
import com.eazyverse.testtrack.net.check
import com.eazyverse.testtrack.ui.FeedRules
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone

/** Accept a review of your app. The reviewer is paid and the post is one closer to done. */
fun FeedViewModel.approve(
    context: Context,
    review: Waiting,
) = decide(context, review.id, Snack("Accepted. ${review.firstName} has been paid.", SnackTone.DONE)) { Api.approve(review.id) }

/**
 * Refuse one, which is not free.
 *
 * The reviewer may answer, then the team decides, and tix are held until then, so the screen says
 * so before the button is pressed rather than after the tix have gone.
 */
fun FeedViewModel.reject(
    context: Context,
    review: Waiting,
    reason: String,
    picture: Uri? = null,
) = decide(context, review.id, Snack("Refused. They have ${FeedRules.ANSWER_HOURS} hours to answer, then our team decides.")) {
    rejectWithPicture(context, review.id, reason, picture)
}

/** Can't find it on Play: ask its reviewer for a new screenshot. Once per review. */
fun FeedViewModel.askAgain(
    context: Context,
    review: Waiting,
) = decide(context, review.id, Snack("Asked for a new screenshot. They have ${FeedRules.RECHECK_HOURS} hours.")) {
    Api.check(review.id)
}

/** Accept a review you refused, before the team has decided. The reviewer is paid. */
fun FeedViewModel.acceptLater(
    context: Context,
    reviewId: String,
    name: String = "The reviewer",
) = decide(context, reviewId, Snack("Accepted. $name has been paid.", SnackTone.DONE)) { Api.acceptLater(reviewId) }
