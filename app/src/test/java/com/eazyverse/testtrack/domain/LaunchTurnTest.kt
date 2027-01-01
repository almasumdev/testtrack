package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One thing by itself an app open, in the owner's order. */
class LaunchTurnTest {
    private val everything =
        LaunchFacts(
            forcedUpdate = true,
            restart = true,
            newGroup = true,
            notice = true,
            rating = true,
            offer = true,
            community = true,
            volunteer = true,
            communityCard = true,
        )

    /** What a fresh open brings: a dialog that may open, or the card. */
    private fun first(facts: LaunchFacts): LaunchItem? =
        when {
            facts.forcedUpdate -> LaunchItem.FORCED_UPDATE
            facts.restart -> LaunchItem.RESTART
            facts.newGroup && dialogTurn(LaunchItem.NEW_GROUP, facts, null, false) -> LaunchItem.NEW_GROUP
            facts.rating && dialogTurn(LaunchItem.RATING, facts, null, false) -> LaunchItem.RATING
            facts.offer && dialogTurn(LaunchItem.OFFER, facts, null, false) -> LaunchItem.OFFER
            dialogTurn(LaunchItem.COMMUNITY, facts, null, false) -> LaunchItem.COMMUNITY
            else -> cardTurn(facts, null, false)
        }

    @Test
    fun `the first in line comes, each in its turn`() {
        var facts = everything
        assertEquals(LaunchItem.FORCED_UPDATE, first(facts))
        facts = facts.copy(forcedUpdate = false)
        assertEquals(LaunchItem.RESTART, first(facts))
        facts = facts.copy(restart = false)
        assertEquals(LaunchItem.NEW_GROUP, first(facts))
        facts = facts.copy(newGroup = false)
        assertEquals(LaunchItem.NOTICE, first(facts))
        facts = facts.copy(notice = false)
        assertEquals(LaunchItem.RATING, first(facts))
        facts = facts.copy(rating = false)
        assertEquals(LaunchItem.OFFER, first(facts))
        facts = facts.copy(offer = false)
        assertEquals(LaunchItem.COMMUNITY, first(facts))
        facts = facts.copy(community = false)
        // The volunteer card takes no turn, and the community card waits while it is there.
        assertNull(first(facts))
        facts = facts.copy(volunteer = false)
        assertEquals(LaunchItem.COMMUNITY_CARD, first(facts))
        assertNull(first(facts.copy(communityCard = false)))
    }

    @Test
    fun `a volunteer spot changes nothing for a dialog or a notice`() {
        val facts = listOf(LaunchFacts(), LaunchFacts(rating = true), LaunchFacts(community = true), LaunchFacts(newGroup = true))
        for (fact in facts + LaunchFacts(notice = true) + LaunchFacts(offer = true)) {
            for (taken in LaunchItem.entries + null) {
                for (item in LaunchItem.entries) {
                    assertEquals(
                        "$item after $taken with $fact",
                        dialogTurn(item, fact, taken, false),
                        dialogTurn(item, fact.copy(volunteer = true), taken, false),
                    )
                }
            }
        }
        assertEquals(LaunchItem.NOTICE, cardTurn(LaunchFacts(notice = true, volunteer = true), null, false))
    }

    @Test
    fun `no dialog but the group's stands over a notice, and every card but a notice waits behind them`() {
        val facts = everything.copy(forcedUpdate = false, restart = false, newGroup = false)
        assertFalse(dialogTurn(LaunchItem.RATING, facts, null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts, null, false))
        // The card is in the list under the forced update, the restart and the group dialog.
        assertEquals(LaunchItem.NOTICE, cardTurn(everything, null, false))
        for (ahead in listOf(
            LaunchFacts(forcedUpdate = true, communityCard = true),
            LaunchFacts(restart = true, communityCard = true),
            LaunchFacts(newGroup = true, communityCard = true),
            LaunchFacts(rating = true, communityCard = true),
            LaunchFacts(community = true, communityCard = true),
        )) {
            assertNull(cardTurn(ahead, null, false))
        }
    }

    @Test
    fun `a notice shows whatever the open has had, over a community card too`() {
        val facts = LaunchFacts(notice = true, rating = true, volunteer = true, communityCard = true)
        for (taken in LaunchItem.entries + null) {
            assertEquals("$taken", LaunchItem.NOTICE, cardTurn(facts, taken, false))
            assertEquals("$taken", LaunchItem.NOTICE, cardTurn(facts, taken, closed = true))
        }
    }

    @Test
    fun `an open that has had its one brings nothing more`() {
        val facts = LaunchFacts(rating = true, community = true, communityCard = true)
        for (taken in listOf(LaunchItem.RESTART, LaunchItem.NEW_GROUP, LaunchItem.NOTICE)) {
            assertNull(cardTurn(facts, taken, false))
            assertFalse(dialogTurn(LaunchItem.RATING, facts, taken, false))
            assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(rating = false), taken, false))
        }
    }

    @Test
    fun `the group dialog may follow a card, never another pop-up`() {
        val facts = LaunchFacts(newGroup = true)
        for (card in listOf(LaunchItem.NOTICE, LaunchItem.COMMUNITY_CARD)) {
            assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, card, false))
            assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, card, closed = true))
        }
        for (popUp in listOf(LaunchItem.RESTART, LaunchItem.RATING, LaunchItem.OFFER, LaunchItem.COMMUNITY)) {
            assertFalse(dialogTurn(LaunchItem.NEW_GROUP, facts, popUp, false))
            // A notice taken since does not undo it.
            assertFalse(dialogTurn(LaunchItem.NEW_GROUP, facts, LaunchItem.NOTICE, false, popUp = popUp))
        }
        // It stays up over the card it followed, and the card stays under it.
        assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, LaunchItem.COMMUNITY_CARD, false, popUp = LaunchItem.NEW_GROUP))
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(facts.copy(communityCard = true), LaunchItem.COMMUNITY_CARD, false))
    }

    @Test
    fun `the rating and the offer of notifications never share an open`() {
        assertFalse(dialogTurn(LaunchItem.OFFER, LaunchFacts(rating = true), null, false))
        assertFalse(dialogTurn(LaunchItem.OFFER, LaunchFacts(), LaunchItem.RATING, false))
        assertFalse(dialogTurn(LaunchItem.RATING, LaunchFacts(rating = true), LaunchItem.OFFER, false))
        assertTrue(dialogTurn(LaunchItem.OFFER, LaunchFacts(), null, false))
    }

    @Test
    fun `a community card that is up stays, whatever has come since but a notice or a volunteer spot`() {
        val facts = LaunchFacts(rating = true, communityCard = true)
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(facts, LaunchItem.COMMUNITY_CARD, false))
        assertNull(cardTurn(facts.copy(volunteer = true), LaunchItem.COMMUNITY_CARD, false))
        assertEquals(LaunchItem.NOTICE, cardTurn(facts.copy(notice = true), LaunchItem.COMMUNITY_CARD, false))
    }

    @Test
    fun `after a close no other card pops into the place until the next open`() {
        val facts = LaunchFacts(rating = true, communityCard = true)
        for (taken in listOf(null, LaunchItem.NOTICE, LaunchItem.COMMUNITY_CARD)) {
            assertNull("$taken", cardTurn(facts.copy(rating = false), taken, closed = true))
        }
        assertFalse(dialogTurn(LaunchItem.RATING, facts, LaunchItem.NOTICE, closed = true))
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(facts.copy(rating = false), taken = null, closed = false))
    }

    @Test
    fun `the community dialog waits for the group's answer and is skipped without one`() {
        val facts = LaunchFacts(community = true)
        assertTrue(dialogTurn(LaunchItem.COMMUNITY, facts, null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(groupAnswer = GroupAnswer.WAITING), null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(groupAnswer = GroupAnswer.FAILED), null, false))
    }

    @Test
    fun `the community card waits only where the group dialog may come`() {
        val waiting = LaunchFacts(communityCard = true, groupAnswer = GroupAnswer.WAITING)
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(waiting, null, false))
        assertNull(cardTurn(waiting.copy(groupLikely = true), null, false))
        val failed = waiting.copy(groupLikely = true, groupAnswer = GroupAnswer.FAILED)
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(failed, null, false))
    }
}
