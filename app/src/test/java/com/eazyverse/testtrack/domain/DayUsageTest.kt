package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.domain.UsageSessions.Event
import com.eazyverse.testtrack.domain.UsageSessions.Kind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** How much of the day an app already has: the day's start, the usage clipped to it, and the larger-of rule. */
class DayUsageTest {
    private val pkg = "com.crew.app"
    private val day = 1_000_000_000L
    private val screen = "Main"

    private fun resumed(at: Long) = Event(Kind.RESUMED, pkg, screen, at)

    private fun paused(at: Long) = Event(Kind.PAUSED, pkg, screen, at)

    private fun other(at: Long) = Event(Kind.RESUMED, "com.other", screen, at)

    @Test
    fun `a sitting today counts in full`() {
        val events = listOf(resumed(day + 10_000), paused(day + 22_000), other(day + 22_050))
        assertEquals(12_000L, DayUsage.foregroundMs(events, pkg, day, day + 60_000))
    }

    @Test
    fun `sittings add up`() {
        val events =
            listOf(
                resumed(day + 1_000),
                paused(day + 6_000),
                other(day + 6_050),
                resumed(day + 30_000),
                paused(day + 37_000),
                other(day + 37_050),
            )
        assertEquals(12_000L, DayUsage.foregroundMs(events, pkg, day, day + 60_000))
    }

    @Test
    fun `a sitting under way at midnight counts only from midnight`() {
        val events = listOf(resumed(day - 30_000), paused(day + 4_000), other(day + 4_050))
        assertEquals(4_000L, DayUsage.foregroundMs(events, pkg, day, day + 60_000))
    }

    @Test
    fun `yesterday's use counts nothing`() {
        val events = listOf(resumed(day - 90_000), paused(day - 60_000), other(day - 59_950))
        assertEquals(0L, DayUsage.foregroundMs(events, pkg, day, day + 60_000))
    }

    @Test
    fun `a sitting still open runs to now`() {
        val events = listOf(resumed(day + 50_000))
        assertEquals(9_000L, DayUsage.foregroundMs(events, pkg, day, day + 59_000))
    }

    @Test
    fun `two screens of the app at once are one sitting`() {
        val events =
            listOf(
                Event(Kind.RESUMED, pkg, "Splash", day + 1_000),
                Event(Kind.RESUMED, pkg, "Home", day + 1_500),
                Event(Kind.PAUSED, pkg, "Splash", day + 1_600),
                Event(Kind.PAUSED, pkg, "Home", day + 9_000),
                other(day + 9_050),
            )
        assertEquals(8_000L, DayUsage.foregroundMs(events, pkg, day, day + 60_000))
    }

    @Test
    fun `no events or an empty window is zero`() {
        assertEquals(0L, DayUsage.foregroundMs(emptyList(), pkg, day, day + 60_000))
        assertEquals(0L, DayUsage.foregroundMs(listOf(resumed(day + 1_000)), pkg, day, day))
        assertEquals(0L, DayUsage.foregroundMs(listOf(resumed(day + 1_000)), pkg, day, day - 5))
    }

    @Test
    fun `done is the larger of the round and the day, never their sum`() {
        assertEquals(12_000L, DayUsage.doneMs(8_000, 12_000))
        assertEquals(15_000L, DayUsage.doneMs(15_000, 12_000))
        assertEquals(8_000L, DayUsage.doneMs(8_000, 0))
        assertEquals(0L, DayUsage.doneMs(-3, -9))
    }

    @Test
    fun `the round's own time inside the day's use is not counted twice`() {
        // 12s on their own, then a round for 8s: the day holds 20s, the round's clock 8s.
        val events =
            listOf(
                resumed(day + 1_000),
                paused(day + 13_000),
                other(day + 13_050),
                resumed(day + 40_000),
                paused(day + 48_000),
                other(day + 48_050),
            )
        val used = DayUsage.foregroundMs(events, pkg, day, day + 60_000)
        assertEquals(20_000L, used)
        assertEquals(20_000L, DayUsage.doneMs(8_000, used))
    }

    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test
    fun `the day starts at local midnight in the phone's zone`() {
        // 2026-12-05 03:00 in Dhaka (UTC+6) is 2026-12-04 21:00 UTC; midnight Dhaka is 18:00 UTC.
        val now = at("2026-12-04T21:00:00Z")
        assertEquals(at("2026-12-04T18:00:00Z"), DayUsage.startOfDay(now, ZoneId.of("Asia/Dhaka")))
        assertEquals(at("2026-12-04T00:00:00Z"), DayUsage.startOfDay(now, ZoneId.of("UTC")))
    }
}
