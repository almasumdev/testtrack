package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.net.InvitedWire
import com.eazyverse.testtrack.viewmodel.toPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class InvitedPeopleTest {
    private val words = EnglishWords()

    private val now = Instant.parse("2026-12-01T12:00:00Z")
    private val utc = ZoneOffset.UTC

    private fun person(
        status: InviteStatus,
        deadline: Instant? = now.plusSeconds(10 * 86_400L),
        youGot: Int = 50,
        crewDay: Int? = null,
    ) = InvitedPerson("1", "Sam", "", now, deadline, status, youGot, 50, crewDay)

    private fun line(p: InvitedPerson) = invitedLine(p, now, utc, startDays = 60)

    @Test
    fun waitingShowsDaysLeft() {
        assertEquals("Waiting for a crew, 10 days left", line(person(InviteStatus.WAITING)))
    }

    @Test
    fun oneDayIsSingular() {
        val p = person(InviteStatus.WAITING, deadline = now.plusSeconds(86_400L))
        assertEquals("Waiting for a crew, 1 day left", line(p))
    }

    @Test
    fun theDeadlineDayIsTheLastDay() {
        val today = person(InviteStatus.WAITING, deadline = now.plusSeconds(3_600L))
        assertEquals("Waiting for a crew, last day", line(today))
        val late = person(InviteStatus.WAITING, deadline = now.minusSeconds(5_000L))
        assertEquals("Waiting for a crew, last day", line(late))
        assertEquals(0, daysLeft(now.minusSeconds(999_999L), now, utc))
    }

    @Test
    fun daysAreCountedByTheCalendar() {
        assertEquals(1, daysLeft(Instant.parse("2026-12-02T00:30:00Z"), now, utc))
        assertEquals(2, daysLeft(Instant.parse("2026-12-03T23:00:00Z"), now, utc))
    }

    @Test
    fun missingDeadlineShowsNoDays() {
        assertEquals("Waiting for a crew", line(person(InviteStatus.WAITING, deadline = null)))
    }

    @Test
    fun inCrewShowsTheDay() {
        assertEquals("In a crew, day 4 of 14", line(person(InviteStatus.IN_CREW, crewDay = 4)))
        assertEquals("In a crew", line(person(InviteStatus.IN_CREW)))
    }

    @Test
    fun paidSaysWhatYouGot() {
        assertEquals("Paid. You got 50 tix", line(person(InviteStatus.PAID)))
    }

    @Test
    fun themOnlyAndNotFinished() {
        assertEquals("Only they got tix", line(person(InviteStatus.THEM_ONLY)))
        assertEquals("Crew didn't finish", line(person(InviteStatus.NOT_FINISHED)))
    }

    @Test
    fun expiredNamesTheDaysToStart() {
        assertEquals("Expired. No crew in 60 days", line(person(InviteStatus.EXPIRED)))
        assertEquals("Expired. No crew in 30 days", invitedLine(person(InviteStatus.EXPIRED), now, utc, startDays = 30))
    }

    @Test
    fun theRestHavePlainLines() {
        assertEquals("Didn't count. No tix were paid", line(person(InviteStatus.NOT_COUNTED)))
        assertEquals("Left TestTrack", line(person(InviteStatus.GONE)))
        assertEquals("Joined from your link", line(person(InviteStatus.OTHER)))
    }

    @Test
    fun serverWordsMapAndUnknownIsOther() {
        assertEquals(InviteStatus.WAITING, inviteStatusOf("waiting"))
        assertEquals(InviteStatus.IN_CREW, inviteStatusOf("in_crew"))
        assertEquals(InviteStatus.PAID, inviteStatusOf("paid"))
        assertEquals(InviteStatus.THEM_ONLY, inviteStatusOf("them_only"))
        assertEquals(InviteStatus.NOT_FINISHED, inviteStatusOf("not_finished"))
        assertEquals(InviteStatus.EXPIRED, inviteStatusOf("expired"))
        assertEquals(InviteStatus.NOT_COUNTED, inviteStatusOf("not_counted"))
        assertEquals(InviteStatus.GONE, inviteStatusOf("gone"))
        assertEquals(InviteStatus.OTHER, inviteStatusOf("limit"))
        assertEquals(InviteStatus.OTHER, inviteStatusOf("something_new"))
        assertEquals(InviteStatus.OTHER, inviteStatusOf(""))
    }

    @Test
    fun stateWordIsMarkedInTheLine() {
        fun word(p: InvitedPerson) = invitedMarked(p, now, utc).substringAfter("[b]").substringBefore("[/b]")

        assertEquals("Paid", word(person(InviteStatus.PAID)))
        assertEquals("Waiting for a crew", word(person(InviteStatus.WAITING)))
        assertEquals("Left TestTrack".length, word(person(InviteStatus.GONE)).length)
    }

    @Test
    fun wireMapsToPerson() {
        val p =
            InvitedWire(
                id = "u1",
                name = "Sam",
                joinedAt = "2026-11-01T10:00:00Z",
                deadline = "2026-12-31T10:00:00Z",
                status = "in_crew",
                crewDay = 3,
                crewDays = 14,
                youGot = 40,
            ).toPerson()
        assertEquals(InviteStatus.IN_CREW, p.status)
        assertEquals(3, p.crewDay)
        assertEquals(14, p.crewDays)
        assertEquals(40, p.youGot)
        assertEquals(Instant.parse("2026-12-31T10:00:00Z"), p.deadline)
        assertEquals(Instant.parse("2026-11-01T10:00:00Z"), p.joinedAt)
        assertEquals(null, InvitedWire(deadline = "").toPerson().deadline)
        assertEquals(null, InvitedWire().toPerson().crewDay)
    }

    @Test
    fun everyLineIsShortAndPlain() {
        for (status in InviteStatus.entries) {
            for (deadline in listOf(null, now.plusSeconds(59 * 86_400L), now.minusSeconds(86_400L))) {
                val text = line(person(status, deadline, youGot = 100, crewDay = 14))
                assertFalse(text, text.contains(0x2014.toChar()))
                assertFalse(text, text.contains(0xB7.toChar()))
                assertTrue("$text (${text.length})", text.length <= 45)
            }
        }
    }
}
