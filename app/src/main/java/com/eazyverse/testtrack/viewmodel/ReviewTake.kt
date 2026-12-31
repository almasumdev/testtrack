package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.HoldCheck
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.ReviewClock
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.claimTimed
import com.eazyverse.testtrack.net.readPost
import com.eazyverse.testtrack.ui.FeedRules
import com.eazyverse.testtrack.ui.ReviewJob
import com.eazyverse.testtrack.ui.ReviewViewModel
import com.eazyverse.testtrack.ui.Snacks
import java.time.Instant

/*
 * Taking a review on, and taking it again once its hour is up. Beside its view model.
 */

/** A review of the reader's still waiting for its app, and until when its slot is held. */
data class WaitingToInstall(
    val post: ApiPost,
    val until: Instant,
)

/** Refused because too many apps wait to be installed: the server's words, and the ones waiting. */
data class HoldCap(
    val message: String,
    val waiting: List<WaitingToInstall>,
)

/**
 * Whether the server has to be asked for the review before going to Play: it is not taken yet, or
 * its hour is up. Not one from an older server, which holds nothing, nor one held by a "can't
 * install" report.
 */
internal fun claimsFirst(
    job: ReviewJob,
    now: Instant = Instant.now(),
): Boolean = job.review.id.isEmpty() || job.slotHold(now).let { it != SlotHold.None && it !is SlotHold.Held }

/**
 * Start, Start again and Get it on Play, each one tap. The review is taken first where it has to
 * be, then Play opens; with the app already from Play it starts straight away instead. A refusal
 * never opens Play.
 */
fun ReviewViewModel.startReview(
    context: Context,
    openPlay: () -> Unit,
) {
    if (job == null || starting) return
    starting = true
    run(waits = true, onOffline = { Snacks.offline { startReview(context, openPlay) } }) {
        try {
            val now = job ?: return@run
            val here = InstalledApps.read(context, now.post.packageName).fromPlay
            if (claimsFirst(now) && !claim(context, now, here)) return@run
            // Already on the phone: the look reports the install (where the claim did not) and starts measuring.
            if (here) refresh(context, waits = true) else openPlay()
        } finally {
            starting = false
        }
    }
}

/** True when the review is theirs. A refusal is shown on the page and answers false. */
private suspend fun ReviewViewModel.claim(
    context: Context,
    from: ReviewJob,
    here: Boolean,
): Boolean {
    val fingerprint = Device.fingerprint(context)
    if (fingerprint == null) {
        Snacks.error(tr(R.string.review_no_identity))
        return false
    }
    val review =
        try {
            Api.claimTimed(from.post.id, fingerprint, FeedRules.LIVE_TIMING, installed = here)
        } catch (e: ApiError) {
            if (e.status != 409) throw e
            refused(from, e)
            return false
        }
    // Taken again after it was given up or ran out: same id, so its clock starts again.
    ReviewClock.restart(context, review.id)
    keep(ReviewJob(from.post, review, leftReview = leftFor(context, review.id), onPhone = here))
    restore(context, review.id)
    if (review.state == "claimed" && review.slotHold == "held") {
        HoldCheck.schedule(context, review.id, from.post.packageName, from.post.appName, FeedRules.HOLD_MINUTES)
    }
    return true
}

/** The page is brought up to what the server says now, then its words are shown. */
private suspend fun ReviewViewModel.refused(
    from: ReviewJob,
    e: ApiError,
) {
    if (from.review.id.isEmpty()) {
        refreshPost()
    } else {
        fetchReview(from.review.id)?.let { keep(from.copy(review = it)) }
    }
    if (e.details["reason"] == "hold_cap") {
        holdCap = HoldCap(e.message.orEmpty(), waitingToInstall())
    } else {
        Snacks.error(e.message)
    }
}

/** The reader's reviews whose hour is running, the soonest first. Empty when they can't be read. */
private suspend fun waitingToInstall(): List<WaitingToInstall> {
    val reviews = runCatching { Api.myReviews() }.getOrDefault(emptyList())
    return reviews
        .mapNotNull { review -> runningUntil(review)?.let { review to it } }
        .sortedBy { it.second }
        .map { (review, until) ->
            val post =
                runCatching { Api.readPost(review.postId) }.getOrNull()?.copy(myReviewId = review.id, myState = review.state)
                    ?: postOf(emptyList(), myReviewOf(review) { "" })
            WaitingToInstall(post, until)
        }
}

private fun runningUntil(review: ApiReview): Instant? {
    if (review.state != "claimed" || review.installBlockedAt != null) return null
    return (myReviewOf(review) { "" }.slotHold() as? SlotHold.Held)?.until
}

fun ReviewViewModel.dismissHoldCap() {
    holdCap = null
}

/**
 * The request read again. Its text for testers may have changed since the review was taken, and the
 * page opened on a copy of it; for one not taken yet, it is also what turns "Full right now" into
 * Start by itself once a slot opens. A failed read leaves the page as it was.
 */
internal suspend fun ReviewViewModel.refreshPost() {
    val id = job?.post?.id ?: return
    val fresh = runCatching { Api.readPost(id) }.getOrNull() ?: return
    job =
        job?.let {
            if (it.post.id != id) return@let it
            val post = it.post.copy(ask = fresh.ask)
            it.copy(post = if (it.review.id.isEmpty()) post.copy(fullNow = fresh.fullNow, slotsOpen = fresh.slotsOpen) else post)
        }
}
