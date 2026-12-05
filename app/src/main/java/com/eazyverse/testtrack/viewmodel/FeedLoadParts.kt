package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiDispute
import com.eazyverse.testtrack.net.ApiMyPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.Live
import com.eazyverse.testtrack.net.PostPage
import kotlinx.coroutines.CancellationException

/*
 * The pieces Circle fetches and which news touches which.
 *
 * Kept out of the view model so the routing is a plain function that can be tested without one.
 */

/** One list on the Circle tab, fetched and replaced on its own. */
enum class FeedPart { POSTS, MINE, WAITING, REQUESTS, DISPUTES }

/**
 * What a window of news from the socket means for Circle's lists.
 *
 * A gap in the stream, a reconnect or the safety timer (no events at all) could have changed
 * anything, so they refetch everything. A post changing is the feed, and also the requests when it
 * is one of yours. A review changing is Mine, the reviews waiting on you and your requests' counts,
 * and the feed too: a post's myState, which decides the Feedback list, follows the reader's review.
 * A case changing is the cases. Tix moving is not a list here, and anything unknown is ignored.
 */
fun feedPartsFor(
    events: List<Live.Event>,
    requestIds: Set<String>,
): Set<FeedPart> {
    if (events.isEmpty() || events.any { it.reconcile }) return FeedPart.entries.toSet()
    val parts = mutableSetOf<FeedPart>()
    for (event in events) {
        when {
            event.channel == "feed" && event.type.startsWith("post.") -> {
                parts += FeedPart.POSTS
                if (event.ref == null || event.ref in requestIds) parts += FeedPart.REQUESTS
            }
            event.channel.startsWith("user:") && event.type.startsWith("review.") ->
                parts += setOf(FeedPart.POSTS, FeedPart.MINE, FeedPart.WAITING, FeedPart.REQUESTS)
            event.channel.startsWith("user:") && event.type.startsWith("dispute.") -> parts += FeedPart.DISPUTES
        }
    }
    return parts
}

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

/** [block]'s answer or its failure, so a failing request does not cancel its siblings in a parallel load. */
internal suspend fun <T> attempt(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/** The first failure among [results], if any, to raise once the answers that did come have been applied. */
internal fun firstFailure(vararg results: Any?): Throwable? = results.firstNotNullOfOrNull { (it as? Result<*>)?.exceptionOrNull() }

internal fun newFeedSeed(): String =
    java.util.UUID
        .randomUUID()
        .toString()
        .replace("-", "")
        .take(16)
