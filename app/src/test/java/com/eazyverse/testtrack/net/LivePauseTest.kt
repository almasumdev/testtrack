package com.eazyverse.testtrack.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePauseTest {
    @Test
    fun aSocketThatNeverSubscribedKeepsTheGrowingPause() {
        assertEquals(8_000L, Live.pauseAfter(8_000L, null, null))
    }

    @Test
    fun aSocketThatClosedRightAfterSubscribingKeepsTheGrowingPause() {
        assertEquals(16_000L, Live.pauseAfter(16_000L, 5_000L, null))
    }

    @Test
    fun aHealthySocketStartsThePauseOver() {
        assertEquals(Live.MIN_PAUSE_MS, Live.pauseAfter(32_000L, Live.HEALTHY_MS, null))
    }

    @Test
    fun tooManySocketsWaitsTheLongestPauseEvenAfterAHealthyOne() {
        assertEquals(Live.MAX_PAUSE_MS, Live.pauseAfter(2_000L, null, Live.TOO_MANY_CLOSE))
        assertEquals(Live.MAX_PAUSE_MS, Live.pauseAfter(2_000L, 90_000L, Live.TOO_MANY_CLOSE))
    }

    @Test
    fun accessChangedReconnectsAtOnceWithoutSwappingTheToken() {
        assertEquals(Live.MIN_PAUSE_MS, Live.pauseAfter(Live.MIN_PAUSE_MS, null, Live.ACCESS_CHANGED_CLOSE))
        assertFalse(Live.refusedToken(Live.ACCESS_CHANGED_CLOSE, null))
        assertFalse(Live.refusedToken(Live.TOO_MANY_CLOSE, null))
        assertTrue(Live.refusedToken(Live.AUTH_CLOSE, null))
    }
}
