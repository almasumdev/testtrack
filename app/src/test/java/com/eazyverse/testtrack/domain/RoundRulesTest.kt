package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A round found on disk after Android closed TestTrack mid-visit.
 *
 * It used to come back without the camera, open the next app as soon as TestTrack was in front,
 * and could even record last night's use as today's.
 */
class RoundRulesTest {
    private val today = 1_000_000_000L

    @Test
    fun `a round with pictures whose camera went with the process ends`() {
        assertFalse(RoundRules.resumes(pictures = true, cameraOn = false, startedAt = today + 5, startOfToday = today))
    }

    @Test
    fun `a round from an earlier day ends`() {
        assertFalse(RoundRules.resumes(pictures = true, cameraOn = true, startedAt = today - 5, startOfToday = today))
        assertFalse(RoundRules.resumes(pictures = false, cameraOn = false, startedAt = today - 5, startOfToday = today))
    }

    @Test
    fun `a round kept by an older build, with no start, ends`() {
        assertFalse(RoundRules.resumes(pictures = false, cameraOn = false, startedAt = 0, startOfToday = today))
    }

    @Test
    fun `a round from today with its camera, or without pictures, goes on`() {
        assertTrue(RoundRules.resumes(pictures = true, cameraOn = true, startedAt = today + 5, startOfToday = today))
        assertTrue(RoundRules.resumes(pictures = false, cameraOn = false, startedAt = today + 5, startOfToday = today))
    }

    @Test
    fun `the first resume just after the screen-share yes is TestTrack's own`() {
        val resume = ConsentResume().apply { yes(50_000) }
        assertTrue(resume.swallows(50_000 + RoundRules.OWN_RESUME_MS - 1))
    }

    @Test
    fun `a second resume within the second is the tester back`() {
        val resume = ConsentResume().apply { yes(50_000) }
        assertTrue(resume.swallows(50_100))
        assertFalse(resume.swallows(50_400))
    }

    @Test
    fun `a resume without the yes is the tester back`() {
        assertFalse(ConsentResume().swallows(500))
    }

    @Test
    fun `a resume after the second, or before the yes, is the tester back and uses the yes up`() {
        val late = ConsentResume().apply { yes(50_000) }
        assertFalse(late.swallows(50_000 + RoundRules.OWN_RESUME_MS))
        assertFalse(late.swallows(50_000 + RoundRules.OWN_RESUME_MS + 1))
        assertFalse(ConsentResume().apply { yes(50_000) }.swallows(40_000))
    }

    @Test
    fun `a failed send is tried again when offline or on a server error`() {
        assertTrue(RoundRules.retryRecord(null, auth = false, attempt = 1))
        assertTrue(RoundRules.retryRecord(null, auth = false, attempt = 2))
        assertTrue(RoundRules.retryRecord(500, auth = false, attempt = 1))
        assertTrue(RoundRules.retryRecord(503, auth = false, attempt = 2))
    }

    @Test
    fun `a failed send stops after the last try`() {
        assertFalse(RoundRules.retryRecord(null, auth = false, attempt = RoundMachine.RECORD_TRIES))
        assertFalse(RoundRules.retryRecord(500, auth = false, attempt = RoundMachine.RECORD_TRIES))
    }

    @Test
    fun `too many tries is waited out once only`() {
        assertTrue(RoundRules.retryRecord(429, auth = false, attempt = 1))
        assertFalse(RoundRules.retryRecord(429, auth = false, attempt = 2))
    }

    @Test
    fun `a lost session or a refusal is never tried again`() {
        assertFalse(RoundRules.retryRecord(401, auth = false, attempt = 1))
        assertFalse(RoundRules.retryRecord(403, auth = true, attempt = 1))
        assertFalse(RoundRules.retryRecord(null, auth = true, attempt = 1))
        assertFalse(RoundRules.retryRecord(404, auth = false, attempt = 1))
        assertFalse(RoundRules.retryRecord(422, auth = false, attempt = 1))
    }

    @Test
    fun `only a lost session ends the round`() {
        assertTrue(RoundRules.endsRound(401, auth = false))
        assertTrue(RoundRules.endsRound(403, auth = true))
        assertTrue(RoundRules.endsRound(null, auth = true))
        assertFalse(RoundRules.endsRound(null, auth = false))
        assertFalse(RoundRules.endsRound(500, auth = false))
        assertFalse(RoundRules.endsRound(429, auth = false))
    }

    @Test
    fun `the skipped lines count the apps and name the first reason`() {
        assertEquals("1 app skipped.", RoundRules.skippedLead(1))
        assertEquals("3 apps skipped.", RoundRules.skippedLead(3))
        assertEquals("", RoundRules.lastWord(emptyList()))
        assertEquals("2 apps skipped. Update A.", RoundRules.lastWord(listOf("Update A.", "Update B.")))
    }

    @Test
    fun `a refusal skips the app but a lost session or a busy server does not`() {
        assertTrue(RoundRules.refusedOpen(409))
        assertFalse(RoundRules.refusedOpen(401))
        assertFalse(RoundRules.refusedOpen(403, auth = true))
        assertFalse(RoundRules.refusedOpen(429))
        assertFalse(RoundRules.refusedOpen(500))
    }

    @Test
    fun `the own app counts on the phone once its timer ran ten seconds, never sooner`() {
        assertEquals(StopEnd.COUNTED, RoundRules.ownEnd(10_000L, 10_000L))
        assertEquals(StopEnd.COUNTED, RoundRules.ownEnd(20_000L, 10_000L))
        assertEquals(StopEnd.SHORT, RoundRules.ownEnd(9_999L, 10_000L))
        assertEquals(StopEnd.SHORT, RoundRules.ownEnd(0L, 10_000L))
    }
}
