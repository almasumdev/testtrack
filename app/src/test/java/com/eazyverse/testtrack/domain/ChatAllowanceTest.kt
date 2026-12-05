package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the composer shows and allows, from the day's allowance the server sent. */
class ChatAllowanceTest {
    private val limits = ChatLimits(maxLength = 10, maxMentions = 2)

    @Test
    fun `send needs words, a message left and nothing wrong`() {
        val draft = ChatDraft("Hi all")
        assertTrue(ChatAllowance.canSend(draft, DraftProblem.NONE, 1, canPost = true))
        assertFalse(ChatAllowance.canSend(draft, DraftProblem.NONE, 0, canPost = true))
        assertFalse(ChatAllowance.canSend(ChatDraft("   "), DraftProblem.NONE, 5, canPost = true))
        assertFalse(ChatAllowance.canSend(draft, DraftProblem.LINK, 5, canPost = true))
        assertFalse(ChatAllowance.canSend(draft, DraftProblem.NONE, 5, canPost = false))
    }

    @Test
    fun `a picture needs a message and a picture left`() {
        assertTrue(ChatAllowance.canPickPicture(DraftProblem.NONE, 1, 1, canPost = true))
        assertFalse(ChatAllowance.canPickPicture(DraftProblem.NONE, 0, 3, canPost = true))
        assertFalse(ChatAllowance.canPickPicture(DraftProblem.NONE, 4, 0, canPost = true))
        assertFalse(ChatAllowance.canPickPicture(DraftProblem.LINK, 4, 2, canPost = true))
    }

    @Test
    fun `nothing is sent or picked before the server has answered`() {
        assertFalse(ChatAllowance.canSend(ChatDraft("Hi all"), DraftProblem.NONE, 5, canPost = true, ready = false))
        assertFalse(ChatAllowance.canPickPicture(DraftProblem.NONE, 4, 2, canPost = true, ready = false))
        assertFalse(ChatAllowance.canAttach(4, 2, canPost = true, ready = false))
        val day = ChatLimits(messagesPerDay = 10, picturesPerDay = 3)
        assertEquals(null, ChatAllowance.pictureBadge(4, 2, day, canPost = true, ready = false))
    }

    @Test
    fun `the field counts only the last three messages`() {
        assertEquals(null, ChatAllowance.fieldCount(4))
        assertEquals(3, ChatAllowance.fieldCount(3))
        assertEquals(1, ChatAllowance.fieldCount(1))
        assertEquals(null, ChatAllowance.fieldCount(0))
    }

    @Test
    fun `the picture badge counts what is left unless pictures never run out first`() {
        val day = ChatLimits(messagesPerDay = 10, picturesPerDay = 3)
        assertEquals("2", ChatAllowance.pictureBadge(5, 2, day, canPost = true))
        assertEquals(null, ChatAllowance.pictureBadge(5, 0, day, canPost = true))
        assertEquals(null, ChatAllowance.pictureBadge(5, 5, ChatLimits(messagesPerDay = 10, picturesPerDay = 10), canPost = true))
        assertEquals("9+", ChatAllowance.pictureBadge(30, 12, ChatLimits(messagesPerDay = 50, picturesPerDay = 20), canPost = true))
    }

    @Test
    fun `a greyed picture button has no badge`() {
        val day = ChatLimits(messagesPerDay = 10, picturesPerDay = 3)
        assertEquals(null, ChatAllowance.pictureBadge(0, 2, day, canPost = true))
        assertEquals(null, ChatAllowance.pictureBadge(5, 2, day, canPost = false))
    }

    @Test
    fun `the picture button needs a message and a picture left, not clean words`() {
        assertTrue(ChatAllowance.canAttach(1, 1, canPost = true))
        assertFalse(ChatAllowance.canAttach(0, 3, canPost = true))
        assertFalse(ChatAllowance.canAttach(4, 0, canPost = true))
        assertFalse(ChatAllowance.canAttach(4, 2, canPost = false))
    }

    @Test
    fun `the problem is the link first, then length, then mentions`() {
        assertEquals(DraftProblem.LINK, ChatAllowance.problem(ChatDraft("see a.com now and more"), limits, emptySet()))
        assertEquals(DraftProblem.TOO_LONG, ChatAllowance.problem(ChatDraft("eleven char"), limits, emptySet()))
        assertEquals(DraftProblem.NONE, ChatAllowance.problem(ChatDraft("ten chars!"), limits, emptySet()))
        val three =
            ChatDraft(
                "@A @B @C",
                listOf(MentionSpan(0, 2, false, "a"), MentionSpan(3, 5, false, "b"), MentionSpan(6, 8, true, "c")),
            )
        assertEquals(DraftProblem.TOO_MANY_MENTIONS, ChatAllowance.problem(three, limits, emptySet()))
    }

    @Test
    fun `a mention counts as one character`() {
        val draft = ChatDraft("@Amir Haddad hi", listOf(MentionSpan(0, 12, false, "s1")))
        assertEquals(4, draft.visibleLength())
        assertEquals(DraftProblem.NONE, ChatAllowance.problem(draft, limits, emptySet()))
    }

    @Test
    fun `length is counted in code points`() {
        assertEquals(2, ChatDraft("\uD83D\uDE00\uD83D\uDC4D").visibleLength())
        assertEquals(2, ChatDraft("  hi  ").visibleLength())
    }

    @Test
    fun `polling slows down while quiet and is capped`() {
        assertEquals(5_000L, ChatPolling.nextDelayMs(5, 30, 0, 0))
        assertEquals(7_500L, ChatPolling.nextDelayMs(5, 30, 1, 0))
        assertEquals(11_250L, ChatPolling.nextDelayMs(5, 30, 0, 2))
        assertEquals(30_000L, ChatPolling.nextDelayMs(5, 30, 9, 0))
        assertEquals(5_000L, ChatPolling.nextDelayMs(5, 2, 4, 0))
    }
}
