package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** When the community is asked about again, when the volunteer card comes back, and what a notice opens. */
class TopCardTest {
    private val day = 24 * 60 * 60_000L
    private val start = 1_800_000_000_000L

    @Test
    fun `the community is asked about a day after the account came, then after 3 days, then after 7`() {
        var memory = CommunityMemory(since = start)
        assertFalse(memory.dialogDue(start))
        assertFalse(memory.dialogDue(start + day - 1))
        assertTrue(memory.dialogDue(start + day))

        memory = memory.asked(start + day)
        assertFalse(memory.dialogDue(start + 4 * day - 1))
        assertTrue(memory.dialogDue(start + 4 * day))
        assertFalse(memory.lastAsk)

        memory = memory.asked(start + 4 * day)
        assertFalse(memory.dialogDue(start + 11 * day - 1))
        assertTrue(memory.dialogDue(start + 11 * day))

        // The third is the last: then the card, for one open.
        memory = memory.asked(start + 11 * day)
        assertTrue(memory.lastAsk)
        assertFalse(memory.dialogDue(start + 400 * day))
        assertTrue(memory.cardDue)
        assertFalse(memory.copy(carded = true).cardDue)
    }

    @Test
    fun `opening a place or Don't show again ends the dialog and the card`() {
        val asked = CommunityMemory(since = start, asks = 1, askedAt = start, over = true)
        assertFalse(asked.dialogDue(start + 100 * day))
        assertFalse(asked.copy(asks = 3).cardDue)
    }

    @Test
    fun `an account not seen before is not asked, and a clock set back is no time gone by`() {
        assertFalse(CommunityMemory().dialogDue(start))
        assertFalse(CommunityMemory(since = start).dialogDue(start - day))
        assertFalse(VolunteerMemory().close("a", start).due("b", start - 30 * day))
    }

    @Test
    fun `the volunteer card returns only for another crew, a week after it was closed`() {
        val memory = VolunteerMemory()
        assertTrue(memory.due("a", start))
        val once = memory.close("a", start)
        assertFalse(once.due("a", start + 60 * day))
        assertFalse(once.due("b", start + 7 * day - 1))
        assertTrue(once.due("b", start + 7 * day))
    }

    @Test
    fun `after the third close it stays away for 30 days`() {
        val thrice = VolunteerMemory().close("a", start).close("b", start).close("c", start)
        assertFalse(thrice.due("d", start + 30 * day - 1))
        assertTrue(thrice.due("d", start + 30 * day))
    }

    @Test
    fun `a notice opens a page of the app or an https link, and nothing else`() {
        assertEquals(NoticeTarget.Page(CardPlace.CREW), noticeTarget("crew"))
        assertEquals(NoticeTarget.Page(CardPlace.CIRCLE), noticeTarget("circle"))
        assertEquals(NoticeTarget.Page(CardPlace.APPS), noticeTarget("apps"))
        assertEquals(NoticeTarget.Link("https://eazyverse.com/x"), noticeTarget("https://eazyverse.com/x"))
        for (other in listOf("", "ranks", "http://eazyverse.com", "https://", "intent://x", "javascript:alert(1)", "https:// a b")) {
            assertNull(other, noticeTarget(other))
        }
    }

    @Test
    fun `no button that leads to the tab the card is on`() {
        val notice = TeamNotice("n", "Title", button = NoticeButton("Open", NoticeTarget.Page(CardPlace.CREW)))
        assertNull(notice.buttonOn(CardPlace.CREW))
        assertEquals("Open", notice.buttonOn(CardPlace.CIRCLE)?.label)
        val link = notice.copy(button = NoticeButton("Open", NoticeTarget.Link("https://a.b")))
        assertEquals("Open", link.buttonOn(CardPlace.CREW)?.label)
    }

    @Test
    fun `the newest notice that was not closed and has not ended shows`() {
        val now = Instant.ofEpochMilli(start)
        val ended = TeamNotice("1", "Ended", endsAt = now)
        val closed = TeamNotice("2", "Closed")
        val next = TeamNotice("3", "Next", endsAt = now.plusSeconds(1))
        assertEquals(next, listOf(ended, closed, next).toShow(listOf("2"), now))
        assertNull(listOf(ended, closed).toShow(listOf("2"), now))
    }

    @Test
    fun `only the latest closed notices are remembered`() {
        val memory = (1..100).fold(TopCardMemory()) { kept, n -> kept.closeNotice("$n") }
        assertEquals("100", memory.closedNotices.last())
        assertTrue(memory.closedNotices.size < 100)
    }
}
