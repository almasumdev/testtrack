package com.eazyverse.testtrack.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CrewMissingInstallsTest {
    private fun seat(id: String) = CrewSeat(id, "App $id", "Kenji", "com.example.$id", state = SeatState.CONFIRMED)

    @Test
    fun `the lobby lists what is not here and what is here from somewhere else`() {
        val seats = listOf(seat("play"), seat("side"), seat("gone"))
        val missing =
            lobbyMissing(seats, isInstalled = { it != "com.example.gone" }, sideloaded = { it == "com.example.side" })
        assertEquals(listOf("side", "gone"), missing.map { it.id })
    }

    @Test
    fun `a run's card lists only what is not on the phone`() {
        val crew = Crew("c1", "Crew 1", CrewPhase.RUN, seats = listOf(seat("side"), seat("gone")), day = 4)
        val owed = crew.seats.map { CrewApp(it.id, it.appName, it.packageName, it.owner, day = 4) }
        assertEquals(listOf("gone"), runMissing(crew, owed) { it != "com.example.gone" }.map { it.id })
    }
}
