package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.net.Answer
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiCache
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiMyPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.net.Decided
import com.eazyverse.testtrack.net.Live
import com.eazyverse.testtrack.net.PostPage
import kotlinx.coroutines.CancellationException

/*
 * The pieces Circle fetches and which news touches which.
 *
 * Kept out of the view model so the routing is a plain function that can be tested without one.
 */

/** One list on the Circle tab, fetched and replaced on its own. */
enum class FeedPart { POSTS, MINE, WAITING, REQUESTS }

/**
 * What a window of news from the socket means for Circle's lists.
 *
 * A gap in the stream, a reconnect or the safety timer (no events at all) could have changed
 * anything, so they refetch everything. A post changing is the feed, and also the requests when it
 * is one of yours. A review changing is Mine, the reviews waiting on you and your requests' counts,
 * and the feed too: a post's myState, which decides the Feedback list, follows the reader's review.
 * A refusal moving on (dispute.*, on your own channel only as one of its two sides) is Mine and your
 * requests. Tix moving is not a list here, and anything unknown is ignored.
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
            event.channel.startsWith("user:") && event.type.startsWith("dispute.") ->
                parts += setOf(FeedPart.MINE, FeedPart.REQUESTS)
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
 * The rows of [load]'s answer to show: not one answered here after that load was asked for, as it
 * may still hold it. [answeredAt] is, by review id, the last load asked for before the server
 * accepted the answer; a later one is the truth, and may list the same id again. A kept copy is load 0.
 */
internal fun <T> rowsKept(
    rows: List<T>,
    load: Int,
    answeredAt: Map<String, Int>,
    id: (T) -> String,
): List<T> = rows.filter { load > (answeredAt[id(it)] ?: -1) }

/**
 * The reviews the server accepted an answer for here, each with the last load asked for before it
 * did. State, so the Check page reacts to an answer.
 */
internal class AnsweredHere {
    private var at by mutableStateOf(emptyMap<String, Int>())

    /** The reviews answered here and not listed again since. */
    val ids: Set<String> get() = at.keys

    fun add(
        id: String,
        lastLoad: Int,
    ) {
        at = at + (id to lastLoad)
    }

    /**
     * The rows of [load]'s answer to show (see [rowsKept]). One listed again by a later answer is
     * waiting again, as when the screenshot asked for comes in.
     */
    fun <T> keep(
        rows: List<T>,
        load: Int,
        id: (T) -> String,
    ): List<T> {
        val kept = rowsKept(rows, load, at, id)
        at = at - kept.map(id).toSet()
        return kept
    }
}

/** Your requests with [decided] in them, ahead of the reload that says the same. */
internal fun requestsAfter(
    requests: List<Request>,
    decided: Decided,
): List<Request> =
    requests.map { request ->
        val hit = request.reviews.firstOrNull { it.id == decided.reviewId && it.state in decided.answer.from }
        if (hit == null) {
            request
        } else {
            val outcome =
                when {
                    decided.answer == Answer.REFUSED -> "open"
                    decided.answer == Answer.ACCEPTED && hit.state == "disputed" -> "accepted"
                    else -> hit.outcome
                }
            val answered = hit.copy(state = decided.answer.state, outcome = outcome)
            request.copy(
                done = if (decided.answer == Answer.ACCEPTED) request.done + 1 else request.done,
                reviews = request.reviews.map { if (it.id == hit.id) answered else it },
            )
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
