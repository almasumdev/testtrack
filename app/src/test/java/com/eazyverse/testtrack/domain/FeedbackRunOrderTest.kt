package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which apps a feedback run takes, and in what order. */
class FeedbackRunOrderTest {
    private fun app(
        seat: String,
        due: Int = 7,
        sent: Boolean = false,
        reported: Boolean = false,
        installed: Boolean = true,
        sideloaded: Boolean = false,
        pkg: String = "com.example.$seat",
    ) = FeedbackCandidate(seat, pkg, due, sent, reported, installed, sideloaded)

    @Test
    fun `overdue first, then the soonest due, then the page's order`() {
        // On night 9, 5 and 8 are over; 12 is still to come.
        val page = listOf(app("later", 12), app("a", 8), app("unknown", 0), app("old", 5), app("b", 8))
        assertEquals(listOf("old", "a", "b", "later", "unknown"), feedbackRunOrder(page, lastStopped = null))
    }

    @Test
    fun `the app the last run was stopped on comes last, overdue or not`() {
        val page = listOf(app("old", 5), app("a", 8), app("b", 9))
        assertEquals(listOf("a", "b", "old"), feedbackRunOrder(page, lastStopped = "old"))
        assertEquals(listOf("old", "a", "b"), feedbackRunOrder(page, lastStopped = "gone"))
    }

    @Test
    fun `sent, reported, missing and sideloaded apps are left out, each for its reason`() {
        val page =
            listOf(
                app("ok"),
                app("sent", sent = true),
                app("reported", reported = true),
                app("missing", installed = false),
                app("side", sideloaded = true),
                app("blank", pkg = ""),
                app("ok"),
            )
        assertEquals(listOf("ok"), feedbackRunOrder(page, lastStopped = "missing"))
        assertNull(feedbackLeftOut(page[0]))
        assertEquals(
            listOf(
                FeedbackLeftOut.DONE,
                FeedbackLeftOut.REPORTED,
                FeedbackLeftOut.NOT_INSTALLED,
                FeedbackLeftOut.NOT_FROM_PLAY,
                FeedbackLeftOut.NO_PACKAGE,
            ),
            page.subList(1, 6).map { feedbackLeftOut(it) },
        )
    }
}
