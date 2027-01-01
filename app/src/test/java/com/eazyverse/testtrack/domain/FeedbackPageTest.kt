package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** When a feedback run's camera may work: only once the page asked for is the one on screen. */
class FeedbackPageTest {
    private val asked = 100_000L

    /** [after] ms past asking, with Play in front and its screen last resumed at [resumedAt]. */
    private fun signs(
        after: Long,
        resumedAt: Long? = null,
        access: Boolean = true,
        playInFront: Boolean = true,
        seen: Boolean = false,
        first: Boolean = false,
        secondTry: Boolean = false,
    ) = FeedbackPageSigns(access, playInFront, resumedAt, asked, asked + after, after, seen, first, secondTry)

    @Test
    fun anOldResumeIsNotThisPage() {
        val before = asked - 5_000
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(2_000, before)))
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(7_999, before)))
        assertEquals(FeedbackPage.AWAY, feedbackPage(signs(8_000, before)))
        assertEquals(FeedbackPage.AWAY, feedbackPage(signs(8_000)))
    }

    @Test
    fun aNewResumeIsReadyOnceThePageHasHadTimeToDraw() {
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(1_300, asked + 200)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(1_400, asked + 200)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(1_200, asked)))
        assertEquals(FeedbackPage.AWAY, feedbackPage(signs(9_000, asked + 200, playInFront = false)))
    }

    @Test
    fun withoutUsageAccessLaterPagesGetLonger() {
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(1_199, access = false, first = true)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(1_200, access = false, first = true)))
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(2_999, access = false)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(3_000, access = false)))
    }

    @Test
    fun theSecondTryTakesPlayInFront() {
        assertEquals(FeedbackPage.OPENING, feedbackPage(signs(7_999, secondTry = true)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(8_000, secondTry = true)))
        assertEquals(FeedbackPage.AWAY, feedbackPage(signs(8_000, secondTry = true, playInFront = false)))
        // The signal still counts first.
        assertEquals(FeedbackPage.READY, feedbackPage(signs(2_000, asked + 100, secondTry = true)))
    }

    @Test
    fun aPageOnceSeenIsReadyAgainOnTheWayBack() {
        assertEquals(FeedbackPage.AWAY, feedbackPage(signs(20_000, playInFront = false, seen = true)))
        assertEquals(FeedbackPage.READY, feedbackPage(signs(21_000, asked - 5_000, seen = true)))
    }
}
