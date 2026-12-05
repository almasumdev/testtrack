package com.eazyverse.testtrack.domain

import java.time.Instant
import java.time.ZoneId

/**
 * Whether a kept answer written at [writtenAt] may be drawn first, before the server has answered,
 * at [now] (both epoch milliseconds).
 *
 * Not usable when it was never written (zero or less), when its time is in the future (the phone's
 * clock moved back, so its age cannot be trusted), or when it is older than [maxAgeMs]. With
 * [sameDay] it must also have been written on today's date in [zone], for lists that mean "today".
 * Pass [Long.MAX_VALUE] as [maxAgeMs] for a list that is fine at any age.
 */
fun cacheUsable(
    writtenAt: Long,
    now: Long,
    maxAgeMs: Long,
    sameDay: Boolean,
    zone: ZoneId = ZoneId.systemDefault(),
): Boolean {
    if (writtenAt <= 0 || writtenAt > now) return false
    if (now - writtenAt > maxAgeMs) return false
    if (!sameDay) return true
    val written = Instant.ofEpochMilli(writtenAt).atZone(zone).toLocalDate()
    return written == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
}
