package com.eazyverse.testtrack.net

/*
 * The developer saying an app that testers could not install is fixed. Kept apart from Api.kt,
 * which is at its size limit.
 */

/**
 * Tell the server the app is fixed: its open reports clear, a paused request goes back on the feed
 * and the testers who could not install it are told.
 *
 * A server from before "fixed" has no such route and answers 404 or 405 with no code of ours, which
 * reads as "unknown". There a paused request ([unlisted]) is put back with the old relist; one that
 * is not paused has nothing the old server can do, so the refusal is thrown as it came.
 */
suspend fun Api.fixPost(
    postId: String,
    unlisted: Boolean,
): ApiMyPost =
    try {
        post("/feed/posts/$postId/fixed", Empty())
    } catch (e: ApiError) {
        if (unlisted && fixedMissing(e)) relistPost(postId) else throw e
    }

/** Whether this refusal is an older server saying it has no "fixed" route. */
internal fun fixedMissing(e: ApiError): Boolean = e.code == "unknown" && e.status in setOf(404, 405)
