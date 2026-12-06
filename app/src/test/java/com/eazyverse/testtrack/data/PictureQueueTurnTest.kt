package com.eazyverse.testtrack.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** Whose picture a pass may send: its own account's, never another's, and never by deleting it. */
class PictureQueueTurnTest {
    private fun pic(account: String?) = VisitPictures.Waiting(seatId = "s", label = "s", path = "p.webp", day = 1, account = account)

    @Test
    fun `a picture of the signed in account is sent`() {
        assertEquals(PictureQueue.Turn.Send, PictureQueue.turnOf(pic("a@x.com"), "a@x.com"))
    }

    @Test
    fun `another account's picture is skipped and waits`() {
        assertEquals(PictureQueue.Turn.Skip, PictureQueue.turnOf(pic("a@x.com"), "b@x.com"))
    }

    @Test
    fun `a picture from a build before accounts were kept goes to whoever is signed in`() {
        assertEquals(PictureQueue.Turn.Claim, PictureQueue.turnOf(pic(null), "b@x.com"))
    }
}
