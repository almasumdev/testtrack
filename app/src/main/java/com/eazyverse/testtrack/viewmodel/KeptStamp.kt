package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.ApiSession

/**
 * The session a read of kept data began in, taken before the disk is touched.
 *
 * A kept read runs off the main thread, so a sign-out can land in the middle of it and the next
 * account could then be handed the last one's lists. [holds] is asked right before applying: it
 * is false once the session was cleared since [take], or the signed-in state has moved.
 */
class KeptStamp private constructor(
    private val generation: Long,
    private val signedIn: Boolean,
) {
    fun holds(): Boolean = generation == ApiSession.generation && signedIn == ApiSession.signedIn

    companion object {
        fun take() = KeptStamp(ApiSession.generation, ApiSession.signedIn)
    }
}
