package com.eazyverse.testtrack.domain

import java.time.Instant
import java.time.ZoneId

/** When the crew list must be read again because a new local day began under it. */
object DayRollover {
    /** The pause after midnight, so the server's own day has turned too. */
    const val SLACK_MS = 5_000L

    /** Milliseconds from [nowMs] to the next local midnight in [zone] plus [SLACK_MS]. Always positive. */
    fun untilReload(
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val next =
            Instant
                .ofEpochMilli(nowMs)
                .atZone(zone)
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
        return next - nowMs + SLACK_MS
    }
}
