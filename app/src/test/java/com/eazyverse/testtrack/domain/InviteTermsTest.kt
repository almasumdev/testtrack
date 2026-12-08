package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteTermsTest {
    private fun row(
        paidRecent: Int = 0,
        rewardInviter: Int = 50,
        invited: Int = 0,
        waiting: Int = 0,
    ) = inviteRow(
        rewardNew = 50,
        rewardInviter = rewardInviter,
        monthlyCap = 5,
        paidRecent = paidRecent,
        capDays = 30,
        startDays = 60,
        invited = invited,
        waiting = waiting,
    )

    @Test
    fun equalRewardsSayTheyGetTixAndSoCanYou() {
        assertEquals("They get 50 tix when their first crew starts, and so can you", row().line)
    }

    @Test
    fun differentRewardsNameBothAmounts() {
        val r = row(rewardInviter = 30)
        assertEquals("They get 50 tix when their first crew starts, and you can get 30", r.line)
        assertTrue(
            r.terms.any {
                it.startsWith(
                    "When their first crew starts, they get 50 tix, and you get 30 tix if you are under your invite limit.",
                )
            },
        )
    }

    @Test
    fun cappedRowOnlyPromisesTheFriend() {
        assertEquals("Friends still get 50 tix when their first crew starts", row(paidRecent = 5).line)
        assertEquals("They get 50 tix when their first crew starts, and so can you", row(paidRecent = 4).line)
    }

    @Test
    fun termsStateEveryRulePlainly() {
        val text = row().terms.joinToString("\n")
        assertTrue(
            text.contains(
                "When their first crew starts, they get 50 tix, and so do you if you are under your invite limit.",
            ),
        )
        assertFalse(text.contains("You both get"))
        assertTrue(text.contains("Installing or signing up earns nothing."))
        assertTrue(text.contains("60 days"))
        assertTrue(text.contains("at most 5 invites in any 30 days"))
        assertTrue(text.contains("Each phone can be invited once."))
    }

    @Test
    fun cappedTermsDoNotPromiseTheInviter() {
        val text = row(paidRecent = 5).terms.joinToString("\n")
        assertTrue(text.contains("When their first crew starts, they get 50 tix."))
        assertFalse(text.contains("and so do you"))
    }

    @Test
    fun cappedTermsSayOnlyTheyGetTix() {
        assertTrue(row(paidRecent = 5).terms.joinToString("\n").contains("only they get tix this time"))
        assertFalse(row().terms.joinToString("\n").contains("only they get tix"))
    }

    @Test
    fun copyHasNoDashesOrDots() {
        val r = row()
        for (text in r.terms + r.line) {
            assertFalse(text.contains(0x2014.toChar()))
            assertFalse(text.contains(0xB7.toChar()))
        }
    }

    @Test
    fun peopleIsNullWhenNobodyJoined() {
        assertEquals(null, row().people)
        assertEquals(null, row(invited = 0, waiting = 2).people)
    }

    @Test
    fun peopleCountsJoinedAndWaiting() {
        assertEquals("3 joined, 1 waiting for a first crew", row(invited = 3, waiting = 1).people)
        assertEquals("2 joined", row(invited = 2, waiting = 0).people)
    }

    @Test
    fun peopleLineHasNoDashesOrDots() {
        val text = row(invited = 3, waiting = 1).people.orEmpty()
        assertFalse(text.contains(0x2014.toChar()))
        assertFalse(text.contains(0xB7.toChar()))
    }
}
