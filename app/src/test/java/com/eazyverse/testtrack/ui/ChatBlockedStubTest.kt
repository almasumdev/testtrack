package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.domain.ChatLine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A stub says "You blocked this member" only for someone in the reader's own blocked list. */
class ChatBlockedStubTest {
    private val stub = ChatLine(id = "m", authorId = "u1", blocked = true)

    @Test
    fun `own block is named`() {
        assertTrue(ChatView("Crew", blockedIds = setOf("u1")).blockedBy(stub))
    }

    @Test
    fun `a stub from someone who blocked the reader is not called a block of theirs`() {
        assertFalse(ChatView("Crew", blockedIds = setOf("u2")).blockedBy(stub))
        assertFalse(ChatView("Crew").blockedBy(stub))
        assertFalse(ChatView("Crew", blockedIds = setOf("u1")).blockedBy(stub.copy(authorId = null)))
    }
}
