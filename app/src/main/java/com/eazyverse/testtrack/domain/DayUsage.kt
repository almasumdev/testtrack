package com.eazyverse.testtrack.domain

import java.time.Instant
import java.time.ZoneId

/**
 * How much of an app's twenty seconds the day has already given, apart from the phone.
 *
 * A tester who opened a crew app on their own earlier today, or whose round was cancelled, has
 * that time in the phone's usage record. The round counts it, so the app only needs what is left.
 *
 * The day is the phone's local calendar day: the same one [com.eazyverse.testtrack.data.VisitProgress]
 * keys its entries on, and the one a visit is dated by (the server uses the member's own time zone).
 */
object DayUsage {
    /** Midnight at the start of the local day [nowMs] falls on, in [zone]. */
    fun startOfDay(
        nowMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long =
        Instant
            .ofEpochMilli(nowMs)
            .atZone(zone)
            .toLocalDate()
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()

    /**
     * Milliseconds [pkg] was in front from [dayStart] to [now]. Time before [dayStart] never counts
     * (a sitting under way at midnight is clipped), a sitting still open runs to [now], and
     * overlapping screens of the one app are one sitting, never added twice. [events] may reach
     * earlier than [dayStart], so a sitting already under way is seen opening.
     */
    fun foregroundMs(
        events: List<UsageSessions.Event>,
        pkg: String,
        dayStart: Long,
        now: Long,
        helpers: Set<String> = emptySet(),
    ): Long {
        if (now <= dayStart) return 0L
        return UsageSessions.foregroundMs(events, pkg, dayStart, now, helpers).coerceIn(0L, now - dayStart)
    }

    /**
     * What the app has today: the larger of the time on the round's own clock ([roundMs]) and the
     * phone's usage record for the day ([usageMs]). Not their sum, since the round's own time is in
     * the usage record too. With no usage record ([usageMs] 0) it is the round's time alone.
     */
    fun doneMs(
        roundMs: Long,
        usageMs: Long,
    ): Long = maxOf(roundMs, usageMs, 0L)
}
