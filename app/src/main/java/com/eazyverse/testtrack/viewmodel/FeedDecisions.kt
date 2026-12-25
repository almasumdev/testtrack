package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.firstName
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.Answer
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.Decided
import com.eazyverse.testtrack.net.acceptLater
import com.eazyverse.testtrack.net.check
import com.eazyverse.testtrack.ui.FeedRules
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** A review answered, so My apps can take it off its count before it has read its list again. */
object ReviewAnswered {
    private val answers = MutableSharedFlow<Decided>(extraBufferCapacity = 4)

    val events = answers.asSharedFlow()

    fun tell(decided: Decided) {
        answers.tryEmit(decided)
    }
}

/** Accept a review of your app. The reviewer is paid and the post is one closer to done. */
fun FeedViewModel.approve(
    context: Context,
    review: Waiting,
) = decide(context, review.id, Answer.ACCEPTED, Snack(tr(R.string.circle_snack_accepted, review.firstName), SnackTone.DONE)) {
    Api.approve(review.id)
}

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
) = decide(
    context,
    review.id,
    Answer.REFUSED,
    Snack(trn(R.plurals.circle_snack_refused, FeedRules.ANSWER_HOURS)),
) {
    rejectWithPicture(context, review.id, reason, picture)
}

/** Can't find it on Play: ask its reviewer for a new screenshot. Once per review. */
fun FeedViewModel.askAgain(
    context: Context,
    review: Waiting,
) = decide(context, review.id, Answer.ASKED_AGAIN, Snack(trn(R.plurals.circle_snack_asked, FeedRules.RECHECK_HOURS))) {
    Api.check(review.id)
}

/** Accept a review you refused, before the team has decided. The reviewer is paid. */
fun FeedViewModel.acceptLater(
    context: Context,
    reviewId: String,
    name: String = tr(R.string.circle_the_reviewer),
) = decide(context, reviewId, Answer.ACCEPTED, Snack(tr(R.string.circle_snack_accepted, name), SnackTone.DONE)) {
    Api.acceptLater(reviewId)
}
