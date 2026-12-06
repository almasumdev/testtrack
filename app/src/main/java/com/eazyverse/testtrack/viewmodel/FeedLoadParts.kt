package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiCache
import com.eazyverse.testtrack.net.ApiDispute
import com.eazyverse.testtrack.net.ApiError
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
 * A case changing is the cases, whether the server says so on the feed or on your own channel. Tix moving is not a list here, and anything unknown is ignored.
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
            (event.channel == "feed" || event.channel.startsWith("user:")) && event.type.startsWith("dispute.") ->
                parts += FeedPart.DISPUTES
        }
    }
    return parts
}

/**
 * Which lists a server answer has filled, and the newest load that asked for each.
 *
 * A kept copy arriving late never replaces a filled list, and an older load's answer is dropped.
 * The set is state, so a tab that waits for its own list reacts the moment that list answers.
 */
class FeedAnswers {
    var fresh by mutableStateOf(emptySet<FeedPart>())
        private set
    private val newest = mutableMapOf<FeedPart, Int>()

    fun asked(
        parts: Set<FeedPart>,
        load: Int,
    ) {
        parts.forEach { newest[it] = load }
    }

    fun newestFor(part: FeedPart): Int? = newest[part]

    operator fun contains(part: FeedPart): Boolean = part in fresh

    /** Whether [load] is still the newest to ask for [part]; if so its answer is the server's word on it. */
    fun took(
        part: FeedPart,
        load: Int,
    ): Boolean {
        if (newest[part] != load) return false
        fresh += part
        return true
    }
}

/**
 * What the phone kept of each list, read in one go so the disk is touched off the main thread.
 *
 * [posts] is any age and is always read, but only drawn when [showPosts]: online the Feedback list
 * waits for the server, and the kept posts are just a lookup for app names. The personal lists
 * are kept at any age and drawn at once, so those tabs open on the last copy.
 */
class FeedKept(
    val posts: PostPage?,
    val showPosts: Boolean,
    val mine: List<ApiReview>?,
    val waiting: List<ApiReview>?,
    val disputes: List<ApiDispute>?,
    val requests: List<ApiMyPost>?,
) {
    companion object {
        /** From IO only. [afterFailure] means a fetch just failed for want of a connection. */
        fun read(
            afterFailure: Boolean,
            signedIn: Boolean,
        ): FeedKept =
            FeedKept(
                Api.lastPosts(true),
                afterFailure || !ApiCache.online(),
                if (signedIn) Api.lastMyReviews(true) else null,
                if (signedIn) Api.lastWaiting(true) else null,
                if (signedIn) Api.lastDisputes(true) else null,
                when {
                    !signedIn -> null
                    afterFailure -> Api.lastMyPosts(true)
                    else -> Api.recentMyPosts()
                },
            )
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

/**
 * One personal part: null when it failed, so its list keeps what it had; an auth refusal is raised and ends the load.
 * With no connection ([java.io.IOException]) [offline] runs first, to put the kept copy up.
 */
internal suspend fun <T> keepOnFailure(
    block: suspend () -> T,
    offline: suspend () -> Unit,
): T? =
    try {
        block()
    } catch (e: ApiError) {
        if (e.isAuth) throw e
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is java.io.IOException) offline()
        null
    }

/** The first failure among [results], if any, to raise once the answers that did come have been applied. */
internal fun firstFailure(vararg results: Any?): Throwable? = results.firstNotNullOfOrNull { (it as? Result<*>)?.exceptionOrNull() }

internal fun newFeedSeed(): String =
    java.util.UUID
        .randomUUID()
        .toString()
        .replace("-", "")
        .take(16)
