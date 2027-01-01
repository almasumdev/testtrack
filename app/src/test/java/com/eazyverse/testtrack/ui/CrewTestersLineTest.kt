package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.viewmodel.AppNights
import com.eazyverse.testtrack.viewmodel.MemberNights
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a volunteer's tile says around their first night, by a server with the first-day rule and by one from before it. */
class CrewTestersLineTest {
    private val words = EnglishWords()

    private fun line(
        day: Int,
        owed: Int,
        optional: Boolean?,
    ): String {
        val crew =
            Crew(
                "c",
                "Crew 65",
                CrewPhase.RUN,
                volunteers =
                    listOf(
                        CrewMember("v", "Sam", "", day = day, owedToday = owed, volunteer = true, firstNight = 6, firstOptional = optional),
                    ),
            )
        val nights = MemberNights("v", "Sam", day = day, out = false, nights = emptyList(), firstNight = 6, volunteer = true)
        return testersOf(AppNights("Demo", 14, listOf(nights)), crew).single().line
    }

    @Test fun aServerThatSaysNothingGetsTheWordsItAlwaysHad() {
        assertEquals("Not tonight yet", line(day = 6, owed = 14, optional = null))
        assertEquals("nothing owed yet is not a first night off", "Not tonight yet", line(day = 6, owed = 0, optional = null))
        assertEquals("Not joined yet", line(day = 5, owed = 0, optional = null))
    }

    @Test fun aFirstNightOnTheDayTheyJoinedSaysWhetherItCounts() {
        assertEquals("Starts tonight", line(day = 6, owed = 14, optional = false))
        assertEquals("Starts tomorrow night", line(day = 6, owed = 0, optional = true))
    }
}
