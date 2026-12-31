package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pictures waiting under an address follow the account to its new one, and are sent from there. */
class PictureQueueRekeyTest {
    private fun pic(
        account: String?,
        path: String,
    ) = VisitPictures.Waiting(seatId = "s", label = "s", path = path, day = 1, account = account)

    @Test
    fun `only the renamed account's pictures move`() {
        val queue = listOf(pic("A@x.com", "1"), pic("other@x.com", "2"), pic(null, "3"))
        val moved = PictureQueue.rekeyed(queue, "a@x.com", "new@x.com")
        assertEquals(listOf("new@x.com", "other@x.com", null), moved.map { it.account })
        assertEquals(listOf("1", "2", "3"), moved.map { it.path })
        assertEquals(PictureQueue.Turn.Send, PictureQueue.turnOf(moved.first(), "new@x.com"))
    }
}
