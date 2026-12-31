package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.ApiCrew
import com.eazyverse.testtrack.net.CrewList
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A crew of sixteen beside one of fifteen, which is how it is until the older runs finish: each
 * crew says its own number, and nothing said about one is worked out from the other's.
 */
class CrewSizeTest {
    private val words = EnglishWords()
    private val json = Json { ignoreUnknownKeys = true }

    private fun wire(
        id: String,
        state: String,
        filled: Int,
        seats: Int?,
    ) = """{"id":"$id","number":7,"name":"Crew $id","state":"$state","filled":$filled,"taken":$filled,""" +
        (seats?.let { "\"seats\":$it," } ?: "") +
        """"day":${if (state == "full") 3 else 0},"created_at":"2027-01-01T00:00:00+00:00"}"""

    private fun crew(
        id: String,
        state: String,
        filled: Int,
        seats: Int?,
    ) = json.decodeFromString<ApiCrew>(wire(id, state, filled, seats)).toCrew()

    private val older = crew("63", "full", 15, 15)
    private val newer = crew("65", "filling", 11, 16)

    @Test
    fun `each crew keeps the size the server gives it`() {
        val both = crewsOf(json.decodeFromString<CrewList>("""{"mine":[${wire("63", "full", 15, 15)},${wire("65", "filling", 11, 16)}]}"""))
        assertEquals(mapOf("63" to 15, "65" to 16), both.associate { it.id to it.size })
        assertEquals(listOf(14, 15), listOf(older, newer).map { it.others })
    }

    @Test
    fun `a crew kept from before the size was sent is fifteen`() {
        assertEquals(15, crew("60", "full", 15, null).size)
        assertEquals(15, crew("60", "full", 15, 0).size)
        assertEquals(15, Crew("c", "Crew", CrewPhase.RUN).size)
    }

    @Test
    fun `the seats left and the standing line are out of its own size`() {
        assertEquals("5 of 16 seats left", seatsLeftText(newer.size - newer.taken, newer.size))
        assertEquals("Filling, 11 of 16", newer.standing)
        assertEquals("Filling, 11 of 15", crew("64", "filling", 11, 15).standing)
        assertEquals("5 seats left", newer.copy(phase = CrewPhase.OPEN).standing)
        assertEquals("1 seat left", crew("64", "filling", 14, 15).copy(phase = CrewPhase.OPEN).standing)
    }

    @Test
    fun `the lobby draws a place for each of its seats`() {
        assertEquals(16, crewLobbyPlaces(newer).size)
        assertEquals(5, crewLobbyPlaces(newer).count { it.state == null })
        assertEquals(15, crewLobbyPlaces(older).size)
        assertEquals(0, crewLobbyPlaces(older).count { it.state == null })
    }

    @Test
    fun `a seat goes into the crew that is filling, or a new one of sixteen`() {
        assertEquals(16, nextSize(newer))
        assertEquals(15, nextSize(crew("64", "filling", 11, 15)))
        assertEquals(16, nextSize(null))
        assertEquals(15, CrewRules.NIGHTLY)
    }

    @Test
    fun `apps a night adds up the crews' own sizes`() {
        val started = crew("66", "full", 16, 16)
        assertEquals(29, appsANight(2, listOf(older, started)))
        // Still filling owes nothing yet, and a crew the phone has not read counts as an older one.
        assertEquals(14, appsANight(1, listOf(older, newer)))
        assertEquals(29, appsANight(2, listOf(started)))
        assertEquals(0, appsANight(0, listOf(newer)))
    }

    @Test
    fun `only a run that still asks for a night adds to a new seat's`() {
        val started = crew("66", "full", 16, 16)
        val over = older.copy(day = older.runDays + 1)
        val left = older.copy(volunteer = CrewVolunteer("spot", state = "left"))
        assertEquals(listOf(older, started), askingIn(listOf(older, started, newer, over, left)))
        val nightly = trn(R.plurals.seat_price_nightly, older.others + newer.others)
        assertEquals("With your running crew, that is [b]29[/b] apps a night.", trn(R.plurals.seat_price_with_runs, 1, nightly))
        assertEquals("With your running crews, that is [b]29[/b] apps a night.", trn(R.plurals.seat_price_with_runs, 2, nightly))
    }
}
