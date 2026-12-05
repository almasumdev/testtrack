package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiDispute
import com.eazyverse.testtrack.net.ApiMyPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.PostPage

/*
 * The pieces Circle fetches, kept out of the view model.
 */

/** One list on the Circle tab, fetched and replaced on its own. */
enum class FeedPart { POSTS, MINE, WAITING, REQUESTS, DISPUTES }

/** What the phone kept of each list, read in one go so the disk is touched off the main thread. */
class FeedKept(
    val posts: PostPage?,
    val mine: List<ApiReview>?,
    val waiting: List<ApiReview>?,
    val disputes: List<ApiDispute>?,
    val requests: List<ApiMyPost>?,
) {
    companion object {
        /** From IO only. Online only young enough answers count; [afterFailure] takes any kept one. */
        fun read(
            afterFailure: Boolean,
            signedIn: Boolean,
        ): FeedKept =
            if (afterFailure) {
                FeedKept(
                    Api.lastPosts(true),
                    if (signedIn) Api.lastMyReviews(true) else null,
                    if (signedIn) Api.lastWaiting(true) else null,
                    if (signedIn) Api.lastDisputes(true) else null,
                    if (signedIn) Api.lastMyPosts(true) else null,
                )
            } else {
                FeedKept(
                    Api.recentPosts(),
                    if (signedIn) Api.recentMyReviews() else null,
                    if (signedIn) Api.recentWaiting() else null,
                    if (signedIn) Api.recentDisputes() else null,
                    if (signedIn) Api.recentMyPosts() else null,
                )
            }
    }
}
