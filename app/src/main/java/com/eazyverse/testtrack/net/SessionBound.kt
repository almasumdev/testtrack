package com.eazyverse.testtrack.net

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Pins the requests made inside `withContext(SessionBound(generation))` to one sign-in.
 *
 * A background pass (the waiting pictures) is for one account. Each request it makes checks, right
 * after choosing its token and again before a retry after a 401, that [ApiSession.generation] is
 * still [generation]; if not it throws [SessionMoved] and sends nothing, so one account's data can
 * never leave under another's token.
 */
class SessionBound(
    val generation: Long,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<SessionBound>
}

/** The sign-in a request was bound to ended or changed before it could be sent. */
class SessionMoved : Exception("The account changed")

/** Throws [SessionMoved] when this context is bound to a sign-in that is no longer the current one. */
internal fun CoroutineContext.checkBound() {
    val bound = this[SessionBound.Key] ?: return
    if (bound.generation != ApiSession.generation) throw SessionMoved()
}
