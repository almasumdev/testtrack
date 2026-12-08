package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.net.InvitedWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class InvitedPeopleTest {
    private val now = Instant.parse("2026-12-01T12:00:00Z")
    private val utc = ZoneOffset.UTC

    private fun person(
        status: InviteStatus,
        deadline: Instant? = now.plusSeconds(10 * 86_400L),
        youGot: Int = 50,
    ) = InvitedPerson("1", "Sam", "", now, deadline, status, youGot, 50)

    private fun line(p: InvitedPerson) = invitedLine(p, now, utc)

    @Test
    fun waitingShowsDaysLeft() {
        assertEquals("Waiting for a first crew, 10 days left", line(person(InviteStatus.WAITING)))
    }

    @Test
    fun oneDayIsSingular() {
        val p = person(InviteStatus.WAITING, deadline = now.plusSeconds(86_400L))
        assertEquals("Waiting for a first crew, 1 day left", line(p))
    }

    @Test
    fun partOfADayRoundsUp() {
        val p = person(InviteStatus.WAITING, deadline = now.plusSeconds(3_600L))
        assertEquals("Waiting for a first crew, 1 day left", line(p))
        assertEquals(2, daysLeft(now.plusSeconds(86_401L), now))
    }

    @Test
    fun pastOrMissingDeadlineShowsNoDays() {
        assertEquals("Waiting for a first crew", line(person(InviteStatus.WAITING, deadline = now.minusSeconds(5_000L))))
        assertEquals("Waiting for a first crew", line(person(InviteStatus.WAITING, deadline = now)))
        assertEquals("Waiting for a first crew", line(person(InviteStatus.WAITING, deadline = null)))
        assertEquals(0, daysLeft(now.minusSeconds(999_999L), now))
    }

    @Test
    fun paidSaysWhatYouGot() {
        assertEquals("Crew started, you got 50 tix", line(person(InviteStatus.PAID)))
    }

    @Test
    fun limitAndThemOnly() {
        assertEquals("Crew started. You were at your invite limit", line(person(InviteStatus.LIMIT)))
        assertEquals("Crew started. Only they got tix", line(person(InviteStatus.THEM_ONLY)))
    }

    @Test
    fun expiredNamesTheDeadlineDay() {
        val p = person(InviteStatus.EXPIRED, deadline = Instant.parse("2026-11-09T08:00:00Z"))
        assertEquals("No crew started by Nov 9", line(p))
    }

    @Test
    fun theRestHavePlainLines() {
        assertEquals("This invite didn't qualify", line(person(InviteStatus.NOT_COUNTED)))
        assertEquals("Account closed", line(person(InviteStatus.GONE)))
        assertEquals("Joined from your link", line(person(InviteStatus.OTHER)))
    }

    @Test
    fun serverWordsMapAndUnknownIsOther() {
        assertEquals(InviteStatus.WAITING, inviteStatusOf("waiting"))
        assertEquals(InviteStatus.PAID, inviteStatusOf("paid"))
        assertEquals(InviteStatus.LIMIT, inviteStatusOf("limit"))
        assertEquals(InviteStatus.THEM_ONLY, inviteStatusOf("them_only"))
        assertEquals(InviteStatus.EXPIRED, inviteStatusOf("expired"))
        assertEquals(InviteStatus.NOT_COUNTED, inviteStatusOf("not_counted"))
        assertEquals(InviteStatus.GONE, inviteStatusOf("gone"))
        assertEquals(InviteStatus.OTHER, inviteStatusOf("something_new"))
        assertEquals(InviteStatus.OTHER, inviteStatusOf(""))
    }

    @Test
    fun wireMapsToPerson() {
        val p =
            InvitedWire(
                id = "u1",
                name = "Sam",
                joinedAt = "2026-11-01T10:00:00Z",
                deadline = "2026-12-31T10:00:00Z",
                status = "paid",
                youGot = 40,
            ).toPerson()
        assertEquals(InviteStatus.PAID, p.status)
        assertEquals(40, p.youGot)
        assertEquals(Instant.parse("2026-12-31T10:00:00Z"), p.deadline)
        assertEquals(Instant.parse("2026-11-01T10:00:00Z"), p.joinedAt)
        assertEquals(null, InvitedWire(deadline = "").toPerson().deadline)
    }

    @Test
    fun everyLineIsShortAndPlain() {
        for (status in InviteStatus.entries) {
            for (deadline in listOf(null, now.plusSeconds(59 * 86_400L), now.minusSeconds(86_400L))) {
                val text = line(person(status, deadline, youGot = 100))
                assertFalse(text, text.contains(0x2014.toChar()))
                assertFalse(text, text.contains(0xB7.toChar()))
                assertTrue("$text (${text.length})", text.length <= 45)
            }
        }
    }
}
