package com.eazyverse.testtrack.domain

import java.time.Duration
import java.time.Instant

/**
 * How far our server's clock is ahead of this phone's, from the `Date` header of its answers, so
 * a time the server names is shown and counted down right on a phone set wrong. Zero until the
 * first answer. Here rather than in net so the screens may read times through it.
 */
object ServerClock {
    @Volatile var ahead: Duration = Duration.ZERO
        private set

    /** An answer dated [serverMillis] arrived when the phone's clock read [phoneMillis]. */
    fun heard(
        serverMillis: Long,
        phoneMillis: Long,
    ) {
        ahead = Duration.ofMillis(serverMillis - phoneMillis)
    }

    /** The server's [at], as this phone's clock will read at that moment. */
    fun onPhone(
        at: Instant,
        by: Duration = ahead,
    ): Instant = at.minus(by)
}
