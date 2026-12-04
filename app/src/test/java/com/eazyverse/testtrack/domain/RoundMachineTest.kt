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

    @Test
    fun `the picture of a fresh visit comes between the count and half a second before the end`() {
        repeat(200) { seed ->
            val at = RoundMachine.pictureAtMs(0, count, visit, Random(seed))
            assertTrue("$at", at in count..(visit - 500))
        }
    }

    @Test
    fun `the picture waits at least a second and a half after a later start`() {
        repeat(200) { seed ->
            val at = RoundMachine.pictureAtMs(12_000, count, visit, Random(seed))
            assertTrue("$at", at in 13_500L..(visit - 500))
        }
    }

    @Test
    fun `with too little left the picture comes at the end, or at once when that has passed`() {
        assertEquals(19_500L, RoundMachine.pictureAtMs(19_000, count, visit, Random(1)))
        assertEquals(19_800L, RoundMachine.pictureAtMs(19_800, count, visit, Random(1)))
    }

    @Test
    fun `a picture only start gets its picture a moment later`() {
        repeat(200) { seed ->
            val at = RoundMachine.pictureAtMs(visit, count, visit, Random(seed))
            assertTrue("$at", at in (visit + 1_500)..(visit + 4_000))
        }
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
