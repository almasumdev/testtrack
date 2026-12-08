package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteTermsTest {
    private fun row(
        paidRecent: Int = 0,
        rewardInviter: Int = 50,
    ) = inviteRow(
        rewardNew = 50,
        rewardInviter = rewardInviter,
        monthlyCap = 5,
        paidRecent = paidRecent,
        capDays = 30,
        startDays = 60,
    )

    @Test
    fun equalRewardsReadAsEach() {
        assertEquals("50 tix each when their first crew starts", row().line)
    }

    @Test
    fun differentRewardsNameBothAmounts() {
        val r = row(rewardInviter = 30)
        assertEquals("You get 30 tix and they get 50 when their first crew starts", r.line)
        assertTrue(r.terms.any { it.startsWith("You get 30 tix and they get 50 tix when their first crew starts.") })
    }

    @Test
    fun cappedRowOnlyPromisesTheFriend() {
        assertEquals("Friends still get 50 tix when their first crew starts", row(paidRecent = 5).line)
        assertEquals("50 tix each when their first crew starts", row(paidRecent = 4).line)
    }

    @Test
    fun termsStateEveryRulePlainly() {
        val text = row().terms.joinToString("\n")
        assertTrue(text.contains("You both get 50 tix when their first crew starts."))
        assertTrue(text.contains("Installing or signing up earns nothing."))
        assertTrue(text.contains("60 days"))
        assertTrue(text.contains("at most 5 invites in any 30 days"))
        assertTrue(text.contains("Each phone can be invited once."))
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
}
