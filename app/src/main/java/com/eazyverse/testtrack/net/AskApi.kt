package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.R
import kotlinx.serialization.Serializable

/** A request's text for testers, in full; empty for none. */
@Serializable
data class AskTextIn(
    val ask: String,
)

/**
 * The owner changes a request's text for testers while it is open, and nothing else about it. An
 * older server has no such route, which is said as not possible right now.
 */
suspend fun Api.changeAsk(
    postId: String,
    ask: String,
): ApiMyPost = saidIfMissing(R.string.circle_note_unavailable) { put("/feed/posts/$postId/ask", AskTextIn(ask)) }
