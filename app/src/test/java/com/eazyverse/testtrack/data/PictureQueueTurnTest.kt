package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Whose picture a pass may send, who a picture from an old build is given to, and what a deleted account takes with it. */
class PictureQueueTurnTest {
    private fun pic(
        account: String?,
        path: String = "p.webp",
    ) = VisitPictures.Waiting(seatId = "s", label = "s", path = path, day = 1, account = account)

    @Test
    fun `a picture of the signed in account is sent`() {
        assertEquals(PictureQueue.Turn.Send, PictureQueue.turnOf(pic("a@x.com"), "a@x.com"))
    }

    @Test
    fun `another account's picture is skipped and waits`() {
        assertEquals(PictureQueue.Turn.Skip, PictureQueue.turnOf(pic("a@x.com"), "b@x.com"))
    }

    @Test
    fun `a picture with no account is never sent under anyone`() {
        assertEquals(PictureQueue.Turn.Skip, PictureQueue.turnOf(pic(null), "b@x.com"))
    }

    @Test
    fun `old pictures are stamped with the account signed in as the queue is read`() {
        val (kept, dropped) = PictureQueue.attributing(listOf(pic(null, "old"), pic("a@x.com", "new")), "b@x.com")
        assertEquals(listOf("b@x.com", "a@x.com"), kept.map { it.account })
        assertEquals(emptyList<String>(), dropped.map { it.path })
    }

    @Test
    fun `old pictures with nobody signed in are dropped, tagged ones stay`() {
        val (kept, dropped) = PictureQueue.attributing(listOf(pic(null, "old"), pic("a@x.com", "new")), null)
        assertEquals(listOf("new"), kept.map { it.path })
        assertEquals(listOf("old"), dropped.map { it.path })
    }

    @Test
    fun `a deleted account takes only its own pictures`() {
        val (kept, gone) = PictureQueue.without(listOf(pic("a@x.com", "a1"), pic("b@x.com", "b1"), pic("a@x.com", "a2")), "a@x.com")
        assertEquals(listOf("b1"), kept.map { it.path })
        assertEquals(listOf("a1", "a2"), gone.map { it.path })
    }
}
