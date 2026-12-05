package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.CrewList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The crews kept on the phone from the last answer, read off the main thread, or null when none
 * are kept, they are too old to draw, or they hold no crew. Without a connection the kept list
 * is always handed back; [afterFailure] reads it after a request that has just failed for want
 * of one. Null too when the session changed while it was read. A list with no crew in it is not drawn: a blank tab would say "nothing running" from memory.
 */
suspend fun keptCrews(afterFailure: Boolean = false): CrewList? {
    val stamp = KeptStamp.take()
    val kept =
        withContext(Dispatchers.IO) {
            runCatching { if (afterFailure) Api.lastCrews(afterFailure = true) else Api.recentCrews() }
                .getOrNull()
                ?.takeIf { it.mine.isNotEmpty() || it.volunteering.isNotEmpty() }
        }
    // A sign-out while the disk was read: those crews are the last account's.
    return kept?.takeIf { stamp.holds() }
}
