package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.ui.MyReview
import com.eazyverse.testtrack.ui.shownAppName

/*
 * Circle's reviews, from the server's words into the Mine and waiting lists' rows.
 *
 * The part of the feed's mapping that fills a gap from what the view model holds: the feed's
 * posts and their app names are passed in, so nothing here needs the view model itself.
 */

/** How long an owner has to answer, as the server's rule; only used when it did not say. */
private const val ONE_DAY = 24 * 3_600_000L

fun myReviewOf(
    it: ApiReview,
    appNameFor: (String) -> String,
) = MyReview(
    id = it.id,
    postId = it.postId,
    appName = it.appName.ifBlank { appNameFor(it.postId) },
    state = it.state,
    reward = it.reward,
    reason = serverText(it.reason, it.reasonKey),
    packageName = it.packageName,
    testerGroup = it.testerGroup,
    isLive = it.isLive,
    icon = it.icon,
    daysUsed = it.daysUsed,
    usedEnough = it.usedMs >= it.neededMs,
    opensAt = it.returnsAt,
    noBox = it.noBox,
    checkBy = it.checkBy,
    decidedAt = it.decidedAt,
    submittedAt = it.submittedAt,
    timing = it.timing,
    firstVisitDone = it.step1DoneAt != null,
    secondVisitDone = it.step2NeededMs > 0 && it.step2Ms >= it.step2NeededMs,
    useAgainFrom = it.useAgainFrom,
    reviewFrom = it.reviewFrom,
    held = it.state == "claimed" && it.installBlockedAt != null,
    holdState = it.slotHold,
    installBy = it.installBy,
    canRestart = it.canRestart,
    restartAt = it.restartAt,
    answered = it.repliedAt != null,
    answerUntil = it.answerUntil,
    requestClosed = it.state == "abandoned" && it.endedReason == "request_deleted",
)

// Mapped here, not drawn raw: a post id means nothing on a card. An older server leaves blanks the feed's post fills.
fun waitingOf(
    it: ApiReview,
    posts: List<ApiPost>,
    appNameFor: (String) -> String,
): Waiting {
    val post = posts.firstOrNull { p -> p.id == it.postId }
    return Waiting(
        id = it.id,
        appName = it.appName.ifBlank { appNameFor(it.postId) },
        written = it.written,
        proofRef = it.proofRef,
        reviewerName = serverText(it.reviewerName, it.reviewerNameKey),
        reviewerNameKey = it.reviewerNameKey,
        reward = it.reward.takeIf { r -> r > 0 } ?: post?.reward ?: 0,
        isLive = if (it.appName.isBlank()) post?.isLive ?: it.isLive else it.isLive,
        decideBy = millis(it.decideBy) ?: millis(it.submittedAt)?.plus(ONE_DAY),
        packageName = it.packageName.ifBlank { post?.packageName.orEmpty() },
        kept = it.kept,
        icon = it.icon,
        feedback = it.feedback,
        needsChars = it.needsChars,
        textUse = it.textUse,
        noBox = it.noBox,
        recheckedRef = it.recheckedRef,
        checked = it.checkedAt != null,
        sentAt = millis(it.submittedAt),
        askedAt = millis(it.checkedAt),
    ).withUpdate(it)
}

/**
 * The post to open one of my reviews through. The live one when it is still on the feed;
 * otherwise rebuilt from the review itself, since a post that has had all its reviews is gone
 * from the feed but its reviews still need opening. Either way it names the review, so the
 * page opens that one rather than claiming a new one.
 */
fun postOf(
    posts: List<ApiPost>,
    review: MyReview,
): ApiPost =
    posts.firstOrNull { it.id == review.postId }?.copy(myReviewId = review.id, myState = review.state)
        ?: ApiPost(
            id = review.postId,
            appName = review.shownAppName,
            packageName = review.packageName,
            testerGroup = review.testerGroup,
            ask = "",
            isLive = review.isLive,
            reward = review.reward,
            reviewsBought = 0,
            reviewsDone = 0,
            ownerName = "",
            mine = false,
            myReviewId = review.id,
            myState = review.state,
            createdAt = "",
        )
