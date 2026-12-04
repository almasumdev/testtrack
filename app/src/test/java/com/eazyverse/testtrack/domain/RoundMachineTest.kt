package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The pure choices the round driver makes for one app: where its clock starts, when its picture is taken, when it is cut. */
class RoundMachineTest {
    private val visit = 20_000L
    private val count = 10_000L

    @Test
    fun `a fresh app starts at zero and a carried one where it stopped`() {
        assertEquals(0L, RoundMachine.startMs(0, pictureOnly = false, visitMs = visit))
        assertEquals(7_000L, RoundMachine.startMs(7_000, pictureOnly = false, visitMs = visit))
    }

    @Test
    fun `carried time is capped at the visit and never negative`() {
        assertEquals(visit, RoundMachine.startMs(45_000, pictureOnly = false, visitMs = visit))
        assertEquals(0L, RoundMachine.startMs(-5, pictureOnly = false, visitMs = visit))
    }

    @Test
    fun `a picture only redo starts at the full visit whatever was carried`() {
        assertEquals(visit, RoundMachine.startMs(0, pictureOnly = true, visitMs = visit))
        assertEquals(visit, RoundMachine.startMs(3_000, pictureOnly = true, visitMs = visit))
    }

    private val minFront = RoundMachine.PICTURE_MIN_FRONT_MS

    @Test
    fun `the picture of a fresh visit comes between the count and half a second before the end`() {
        repeat(200) { seed ->
            val at = RoundMachine.pictureAtMs(0, count, visit, minFront, Random(seed))
            assertTrue("$at", at in count..(visit - 500))
        }
    }

    @Test
    fun `the picture waits at least five seconds after a later start`() {
        repeat(200) { seed ->
            val at = RoundMachine.pictureAtMs(12_000, count, visit, minFront, Random(seed))
            assertTrue("$at", at in 17_000L..(visit - 500))
        }
    }

    @Test
    fun `with under five seconds left the picture comes five seconds after the start`() {
        assertEquals(20_000L, RoundMachine.pictureAtMs(15_000, count, visit, minFront, Random(1)))
        assertEquals(22_500L, RoundMachine.pictureAtMs(17_500, count, visit, minFront, Random(1)))
    }

    @Test
    fun `a picture only start gets its picture five seconds on`() {
        repeat(50) { seed ->
            assertEquals(visit + minFront, RoundMachine.pictureAtMs(visit, count, visit, minFront, Random(seed)))
        }
    }

    @Test
    fun `the picture is never sooner than five seconds after the start and never after the end`() {
        for (start in 0L..25_000L step 500L) {
            repeat(20) { seed ->
                val at = RoundMachine.pictureAtMs(start, count, visit, minFront, Random(seed))
                val end = RoundMachine.endMs(start, visit, minFront)
                assertTrue("$start $at", at >= start + minFront)
                assertTrue("$start $at $end", at <= end)
            }
        }
    }

    @Test
    fun `an app with a picture stays the larger of what is left and five seconds`() {
        assertEquals(20_000L, RoundMachine.endMs(0, visit, minFront))
        assertEquals(20_000L, RoundMachine.endMs(12_000, visit, minFront))
        assertEquals(20_000L, RoundMachine.endMs(15_000, visit, minFront))
        assertEquals(22_000L, RoundMachine.endMs(17_000, visit, minFront))
        assertEquals(25_000L, RoundMachine.endMs(visit, visit, minFront))
    }

    @Test
    fun `an app with no picture stays only what is left`() {
        assertEquals(visit, RoundMachine.endMs(12_000, visit, 0))
        assertEquals(visit, RoundMachine.endMs(visit, visit, 0))
    }

    @Test
    fun `twelve seconds of own use leaves eight to run`() {
        val start = RoundMachine.startMs(DayUsage.doneMs(0, 12_000), pictureOnly = false, visitMs = visit)
        assertEquals(8_000L, RoundMachine.endMs(start, visit, minFront) - start)
    }

    @Test
    fun `the control counts down to the end and holds short of it while a picture is owed`() {
        // A picture only redo: five seconds to run.
        assertEquals(15_000L, RoundMachine.shownMs(visit, visit + minFront, visit, pictureOwed = true))
        assertEquals(visit - 1, RoundMachine.shownMs(visit + minFront, visit + minFront, visit, pictureOwed = true))
        assertEquals(visit, RoundMachine.shownMs(visit + minFront, visit + minFront, visit, pictureOwed = false))
        // The usual visit shows its clock as it is.
        assertEquals(7_000L, RoundMachine.shownMs(7_000, visit, visit, pictureOwed = true))
    }

    @Test
    fun `a resume with the app seen in front is the tester coming back`() {
        assertTrue(RoundMachine.resumeIsReturn(seenInFront = true, sinceLaunchMs = 100))
    }

    @Test
    fun `a resume while the app is still opening is not a return`() {
        assertFalse(RoundMachine.resumeIsReturn(seenInFront = false, sinceLaunchMs = RoundMachine.RETURN_GRACE_MS - 1))
    }

    @Test
    fun `a resume long after launch is a return even if the app was never seen`() {
        assertTrue(RoundMachine.resumeIsReturn(seenInFront = false, sinceLaunchMs = RoundMachine.RETURN_GRACE_MS))
    }

    @Test
    fun `two apps in a row that did not open end the round`() {
        assertFalse(RoundMachine.endsAfterNotOpened(0))
        assertFalse(RoundMachine.endsAfterNotOpened(1))
        assertTrue(RoundMachine.endsAfterNotOpened(2))
        assertTrue(RoundMachine.endsAfterNotOpened(3))
    }

    @Test
    fun `two apps in a row that were not saved end the round`() {
        assertFalse(RoundMachine.endsAfterNotSaved(0))
        assertFalse(RoundMachine.endsAfterNotSaved(1))
        assertTrue(RoundMachine.endsAfterNotSaved(2))
        assertTrue(RoundMachine.endsAfterNotSaved(3))
    }

    @Test
    fun `the pause before a retry grows and stays at the last`() {
        assertEquals(2_000L, RoundMachine.backoffMs(1))
        assertEquals(5_000L, RoundMachine.backoffMs(2))
        assertEquals(5_000L, RoundMachine.backoffMs(3))
        assertEquals(2_000L, RoundMachine.backoffMs(0))
    }

    @Test
    fun `a result keeps its label and end and has no reason or time by default`() {
        val result = StopResult("Steps", StopEnd.COUNTED)
        assertEquals("Steps", result.label)
        assertEquals(StopEnd.COUNTED, result.end)
        assertEquals("", result.reason)
        assertEquals(0L, result.ms)
    }
}
