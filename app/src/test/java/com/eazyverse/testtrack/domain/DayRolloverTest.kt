package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DayRolloverTest {
    private val zone = ZoneId.of("Asia/Dhaka")

    private fun at(text: String) = ZonedDateTime.parse("$text[Asia/Dhaka]").toInstant().toEpochMilli()

    @Test fun mid_afternoon_waits_until_just_after_the_coming_midnight() {
        val now = at("2026-12-05T18:00:00+06:00")
        assertEquals(6 * 3_600_000L + DayRollover.SLACK_MS, DayRollover.untilReload(now, zone))
    }

    @Test fun exactly_at_midnight_waits_a_whole_day() {
        val now = at("2026-12-06T00:00:00+06:00")
        assertEquals(24 * 3_600_000L + DayRollover.SLACK_MS, DayRollover.untilReload(now, zone))
    }

    @Test fun the_last_second_of_the_day_is_always_positive() {
        val now = at("2026-12-05T23:59:59+06:00")
        assertEquals(1_000L + DayRollover.SLACK_MS, DayRollover.untilReload(now, zone))
        assertTrue(DayRollover.untilReload(now, zone) > 0)
    }
}
