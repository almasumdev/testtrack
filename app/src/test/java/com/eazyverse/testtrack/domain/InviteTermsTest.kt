package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.net.InviteInfo
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InviteTermsTest {
    private val words = EnglishWords()

    private val row = inviteRow(rewardNew = 50, startDays = 60)

    @Test
    fun rowSaysYouBothGetTixWhenTheirFirstCrewFinishes() {
        assertEquals("You both get 50 tix", row.line)
    }

    @Test
    fun termsAreTheThreeLines() {
        assertEquals(
            listOf(
                "Share your link with a developer who is new to TestTrack.",
                "They sign up on a new phone and join their first crew within 60 days.",
                "When that crew finishes with their app still in it, you both get 50 tix.",
            ),
            row.terms,
        )
    }

    @Test
    fun numbersComeFromTheServer() {
        val r = inviteRow(rewardNew = 30, startDays = 45)
        assertTrue(r.line.contains("30 tix"))
        assertTrue(r.terms[1].contains("within 45 days"))
        assertTrue(r.terms[2].contains("you both get 30 tix"))
    }

    @Test
    fun nothingMentionsALimit() {
        val text = (row.terms + row.line).joinToString("\n").lowercase()
        assertFalse(text.contains("limit"))
        assertFalse(text.contains("at most"))
        assertFalse(text.contains("30 days"))
    }

    @Test
    fun copyHasNoDashesOrDots() {
        for (text in row.terms + row.line) {
            assertFalse(text.contains(0x2014.toChar()))
            assertFalse(text.contains(0xB7.toChar()))
        }
    }

    @Test
    fun oldServerFieldsAreIgnoredAndNewOnesDefault() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString<InviteInfo>("""{"code":"ABCD2345","reward_new":50,"monthly_cap":5,"paid_recent":2,"cap_days":30}""")
        assertEquals(50, old.rewardNew)
        assertEquals(14, old.crewDays)
        assertEquals(0, old.earned)
        val now = json.decodeFromString<InviteInfo>("""{"crew_days":14,"in_crew":2,"earned":100,"invited":4}""")
        assertEquals(2, now.inCrew)
        assertEquals(100, now.earned)
    }
}
