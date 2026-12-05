package com.eazyverse.testtrack.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CacheFreshnessTest {
    private val zone = ZoneId.of("Asia/Dhaka")

    private fun at(
        hour: Int,
        day: Int = 5,
    ) = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    private val sixHours = 6 * 60 * 60 * 1000L

    @Test fun neverWrittenIsNotUsable() {
        assertFalse(cacheUsable(0, at(10), Long.MAX_VALUE, sameDay = false, zone = zone))
    }

    @Test fun youngEnoughIsUsable() {
        assertTrue(cacheUsable(at(8), at(10), sixHours, sameDay = false, zone = zone))
    }

    @Test fun exactlyAtTheLimitIsUsableAndOneMillisecondOverIsNot() {
        assertTrue(cacheUsable(at(4), at(10), sixHours, sameDay = false, zone = zone))
        assertFalse(cacheUsable(at(4) - 1, at(10), sixHours, sameDay = false, zone = zone))
    }

    @Test fun aTimeInTheFutureIsNotUsable() {
        assertFalse(cacheUsable(at(11), at(10), Long.MAX_VALUE, sameDay = false, zone = zone))
    }

    @Test fun anyAgeIsUsableWhenNotSameDay() {
        assertTrue(cacheUsable(at(10, day = 1), at(10), Long.MAX_VALUE, sameDay = false, zone = zone))
    }

    @Test fun sameDayRefusesYesterdayEvenWhenYoung() {
        // One hour old, but either side of local midnight.
        val late = ZonedDateTime.of(2026, 12, 4, 23, 30, 0, 0, zone).toInstant().toEpochMilli()
        val early = ZonedDateTime.of(2026, 12, 5, 0, 30, 0, 0, zone).toInstant().toEpochMilli()
        assertFalse(cacheUsable(late, early, sixHours, sameDay = true, zone = zone))
        assertTrue(cacheUsable(at(1), at(23), Long.MAX_VALUE, sameDay = true, zone = zone))
    }

    @Test fun sameDayStillObeysTheAgeLimit() {
        assertFalse(cacheUsable(at(1), at(23), sixHours, sameDay = true, zone = zone))
    }
}
