package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.net.ApiCrew
import com.eazyverse.testtrack.net.ApiSeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A crew's Open all is locked while an owed app was never installed and nothing excuses it. */
class OpenAllBlockersTest {
    private fun app(
        id: String,
        done: Boolean = false,
        reported: Boolean = false,
        skips: Int = 0,
        own: Boolean = false,
        pictureDue: Boolean = false,
    ) = CrewApp(
        id = id,
        label = "App $id",
        packageName = "com.example.$id",
        owner = "Kenji",
        done = done,
        reported = reported,
        skips = skips,
        own = own,
        pictureDue = pictureDue,
        day = 3,
    )

    private fun crew(
        apps: List<CrewApp>,
        id: String = "c1",
        optional: List<CrewApp> = emptyList(),
        volunteer: CrewVolunteer? = null,
    ) = Crew(id, "Crew $id", CrewPhase.RUN, apps = apps, optional = optional, volunteer = volunteer, day = 3)

    private fun copy(
        vararg installed: String,
    ): (String) -> HereCopy = { pkg -> HereCopy(pkg.removePrefix("com.example.") in installed) }

    private fun blockers(
        crew: Crew,
        vararg installed: String,
    ) = openAllBlockers(crew, copy(*installed)).map { it.id }

    @Test
    fun `an owed app that is not here locks the crew`() {
        val crew = crew(listOf(app("a"), app("gone")))
        assertEquals(listOf("gone"), blockers(crew, "a"))
        assertTrue(openAllIn(crew, copy("a")).isEmpty())
        assertTrue(openAllRoundOf(listOf(crew), copy("a")).isEmpty())
    }

    @Test
    fun `reported, skippable, opened and own apps never lock it`() {
        val apps =
            listOf(
                app("a"),
                app("reported", reported = true),
                app("skippable", skips = 1),
                app("done", done = true),
                app("picture", pictureDue = true),
                app("mine", own = true),
            )
        assertTrue(blockers(crew(apps), "a").isEmpty())
        assertEquals(listOf("a"), openAllIn(crew(apps), copy("a")).map { it.id })
    }

    @Test
    fun `an app opened tonight with its picture still sending never locks it`() {
        assertTrue(openAllBlockers(crew(listOf(app("a"))), copy(), sendingTonight = { true }).isEmpty())
    }

    @Test
    fun `an optional app never locks it`() {
        assertTrue(blockers(crew(listOf(app("a")), optional = listOf(app("extra"))), "a").isEmpty())
    }

    @Test
    fun `an app off tonight or taken out never locks it`() {
        fun seat(
            id: String,
            state: String = "confirmed",
        ) = ApiSeat(
            id = id,
            crewId = "c1",
            appName = "App $id",
            packageName = "com.example.$id",
            ownerName = "Kenji",
            state = state,
            mine = id == "me",
            createdAt = "2026-09-20T00:00:00+00:00",
        )
        val members = listOf(seat("me"), seat("a"), seat("off").copy(offTonight = true), seat("out", state = "removed"))
        val crew =
            ApiCrew(
                id = "c1",
                number = 7,
                name = "Crew 07",
                state = "full",
                filled = 3,
                taken = 3,
                seats = 15,
                runDays = 14,
                day = 5,
                startsInMs = 0,
                mySeatId = "me",
                createdAt = "2026-09-20T00:00:00+00:00",
                members = members,
            ).toCrew()
        assertTrue(blockers(crew, "a").isEmpty())
    }

    @Test
    fun `a volunteer is under the same rule`() {
        val crew = crew(listOf(app("a"), app("gone")), volunteer = CrewVolunteer("v1"))
        assertEquals(listOf("gone"), blockers(crew, "a"))
        assertTrue(openAllRoundOf(listOf(crew), copy("a")).isEmpty())
    }

    @Test
    fun `a locked crew is left out and the others still run`() {
        val locked = crew(listOf(app("a"), app("gone")), id = "c1")
        val open = crew(listOf(app("b")), id = "c2")
        assertEquals(listOf("b"), openAllRoundOf(listOf(locked, open), copy("a", "b")).map { it.id })
    }

    @Test
    fun `installing the last one unlocks it`() {
        val crew = crew(listOf(app("a"), app("late")))
        assertEquals(listOf("late"), blockers(crew, "a"))
        assertTrue(blockers(crew, "a", "late").isEmpty())
        assertEquals(listOf("a", "late"), openAllRoundOf(listOf(crew), copy("a", "late")).map { it.id })
    }
}
