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
        assertEquals(LaunchItem.VOLUNTEER, first(facts))
        facts = facts.copy(volunteer = false)
        assertEquals(LaunchItem.COMMUNITY_CARD, first(facts))
        assertNull(first(facts.copy(communityCard = false)))
    }

    @Test
    fun `no dialog but the group's stands over a notice, and every card but a notice waits behind them`() {
        val facts = everything.copy(forcedUpdate = false, restart = false, newGroup = false)
        assertFalse(dialogTurn(LaunchItem.RATING, facts, null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts, null, false))
        // The card is in the list under the forced update, the restart and the group dialog.
        assertEquals(LaunchItem.NOTICE, cardTurn(everything, null, false))
        for (ahead in listOf(
            LaunchFacts(forcedUpdate = true, volunteer = true),
            LaunchFacts(restart = true, volunteer = true),
            LaunchFacts(newGroup = true, volunteer = true),
            LaunchFacts(rating = true, volunteer = true),
            LaunchFacts(community = true, volunteer = true),
        )) {
            assertNull(cardTurn(ahead, null, false))
        }
    }

    @Test
    fun `a notice still shows after the restart and the group dialog, and after nothing else`() {
        val facts = LaunchFacts(notice = true, volunteer = true)
        assertEquals(LaunchItem.NOTICE, cardTurn(facts, LaunchItem.RESTART, false))
        assertEquals(LaunchItem.NOTICE, cardTurn(facts, LaunchItem.NEW_GROUP, false))
        assertNull(cardTurn(facts, LaunchItem.RATING, false))
        assertNull(cardTurn(facts, LaunchItem.COMMUNITY, false))
    }

    @Test
    fun `an open that has had its one brings nothing more`() {
        val facts = LaunchFacts(rating = true, community = true, volunteer = true, communityCard = true)
        for (taken in listOf(LaunchItem.RESTART, LaunchItem.NEW_GROUP, LaunchItem.NOTICE)) {
            assertNull(cardTurn(facts, taken, false))
            assertFalse(dialogTurn(LaunchItem.RATING, facts, taken, false))
            assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(rating = false), taken, false))
        }
    }

    @Test
    fun `the group dialog may follow a card, never another pop-up`() {
        val facts = LaunchFacts(newGroup = true)
        for (card in listOf(LaunchItem.NOTICE, LaunchItem.VOLUNTEER, LaunchItem.COMMUNITY_CARD)) {
            assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, card, false))
            assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, card, closed = true))
        }
        for (popUp in listOf(LaunchItem.RESTART, LaunchItem.RATING, LaunchItem.OFFER, LaunchItem.COMMUNITY)) {
            assertFalse(dialogTurn(LaunchItem.NEW_GROUP, facts, popUp, false))
            // A notice taken since does not undo it.
            assertFalse(dialogTurn(LaunchItem.NEW_GROUP, facts, LaunchItem.NOTICE, false, popUp = popUp))
        }
        // It stays up over the card it followed, and the card stays under it.
        assertTrue(dialogTurn(LaunchItem.NEW_GROUP, facts, LaunchItem.VOLUNTEER, false, popUp = LaunchItem.NEW_GROUP))
        assertEquals(LaunchItem.VOLUNTEER, cardTurn(facts.copy(volunteer = true), LaunchItem.VOLUNTEER, false))
    }

    @Test
    fun `a notice whose notification was tapped shows whatever the open has had`() {
        val facts = LaunchFacts(notice = true, noticeAsked = true, volunteer = true)
        assertEquals(LaunchItem.NOTICE, cardTurn(facts, LaunchItem.RATING, false))
        assertEquals(LaunchItem.NOTICE, cardTurn(facts, LaunchItem.VOLUNTEER, closed = true))
        assertNull(cardTurn(facts.copy(notice = false), LaunchItem.RATING, false))
    }

    @Test
    fun `the rating and the offer of notifications never share an open`() {
        assertFalse(dialogTurn(LaunchItem.OFFER, LaunchFacts(rating = true), null, false))
        assertFalse(dialogTurn(LaunchItem.OFFER, LaunchFacts(), LaunchItem.RATING, false))
        assertFalse(dialogTurn(LaunchItem.RATING, LaunchFacts(rating = true), LaunchItem.OFFER, false))
        assertTrue(dialogTurn(LaunchItem.OFFER, LaunchFacts(), null, false))
    }

    @Test
    fun `a card that is up stays, whatever has come since`() {
        val facts = LaunchFacts(notice = true, rating = true, volunteer = true)
        assertEquals(LaunchItem.VOLUNTEER, cardTurn(facts, LaunchItem.VOLUNTEER, false))
        // Its place was taken meanwhile: gone, and nothing in its stead.
        assertNull(cardTurn(facts.copy(volunteer = false), LaunchItem.VOLUNTEER, false))
        val community = LaunchFacts(notice = true, communityCard = true)
        assertEquals(LaunchItem.COMMUNITY_CARD, cardTurn(community, LaunchItem.COMMUNITY_CARD, false))
    }

    @Test
    fun `closing a card leaves the place empty until the next open`() {
        val facts = LaunchFacts(notice = true, rating = true, volunteer = true, communityCard = true)
        assertNull(cardTurn(facts, LaunchItem.NOTICE, closed = true))
        assertFalse(dialogTurn(LaunchItem.RATING, facts.copy(notice = false), LaunchItem.NOTICE, closed = true))
        assertEquals(LaunchItem.NOTICE, cardTurn(facts, taken = null, closed = false))
    }

    @Test
    fun `the community dialog waits for the group's answer and is skipped without one`() {
        val facts = LaunchFacts(community = true)
        assertTrue(dialogTurn(LaunchItem.COMMUNITY, facts, null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(groupAnswer = GroupAnswer.WAITING), null, false))
        assertFalse(dialogTurn(LaunchItem.COMMUNITY, facts.copy(groupAnswer = GroupAnswer.FAILED), null, false))
    }

    @Test
    fun `the volunteer card waits only where the group dialog may come`() {
        val waiting = LaunchFacts(volunteer = true, groupAnswer = GroupAnswer.WAITING)
        assertEquals(LaunchItem.VOLUNTEER, cardTurn(waiting, null, false))
        assertNull(cardTurn(waiting.copy(groupLikely = true), null, false))
        assertEquals(LaunchItem.VOLUNTEER, cardTurn(waiting.copy(groupLikely = true, groupAnswer = GroupAnswer.FAILED), null, false))
    }
}
