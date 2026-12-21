package com.eazyverse.testtrack.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CrewMissingInstallsTest {
    private fun seat(id: String) = CrewSeat(id, "App $id", "Kenji", "com.example.$id", state = SeatState.CONFIRMED)

    private val lobby = listOf(seat("play"), seat("side"), seat("play2"), seat("gone"))

    private fun missingOf(seats: List<CrewSeat>) =
        lobbyMissing(seats, isInstalled = { it != "com.example.gone" }, sideloaded = { it == "com.example.side" })

    @Test
    fun `the lobby counts what is not here and what is here from somewhere else`() {
        assertEquals(listOf("side", "gone"), missingOf(lobby).map { it.id })
    }

    @Test
    fun `the lobby's list starts with what is still to install and keeps the crew's order`() {
        assertEquals(listOf("side", "gone", "play", "play2"), missingFirst(lobby, missingOf(lobby)).map { it.id })
        assertEquals(listOf("play", "play2"), missingFirst(listOf(seat("play"), seat("play2")), emptyList()).map { it.id })
    }

    /** A reported app is on the list but not in the count, and it stays below what is. */
    @Test
    fun `a reported app is not counted and never leads the list`() {
        val seats = listOf(seat("gone2").copy(reported = true), seat("gone"))
        val missing = lobbyMissing(seats, isInstalled = { false })
        assertEquals(listOf("gone"), missing.map { it.id })
        assertEquals(listOf("gone", "gone2"), missingFirst(seats, missing).map { it.id })
    }

    @Test
    fun `a run's card lists only what is not on the phone`() {
        val crew = Crew("c1", "Crew 1", CrewPhase.RUN, seats = listOf(seat("side"), seat("gone")), day = 4)
        val owed = crew.seats.map { CrewApp(it.id, it.appName, it.packageName, it.owner, day = 4) }
        assertEquals(listOf("gone"), runMissing(crew, owed) { it != "com.example.gone" }.map { it.id })
    }
}
