package com.eazyverse.testtrack.video

import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRecord
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.CrewTester
import com.eazyverse.testtrack.ui.MyReview
import com.eazyverse.testtrack.ui.RecordApp
import com.eazyverse.testtrack.ui.SeatState
import com.eazyverse.testtrack.ui.UninstallRunState
import com.eazyverse.testtrack.ui.UninstallStep
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTest
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot

/** The sample apps every list in [AppListsShots] draws: the same ones, so two lists can be held side by side. */
internal object AppListSamples {
    const val NOW = 1_794_000_000_000L
    const val LONG = "Neighbourhood Recycling and Bin Day Reminder"

    private val names =
        listOf(
            "Pocket Recipes",
            "Steps Daily",
            "Tiny Tasks",
            LONG,
            "Pixel Weather",
            "Habit Garden",
            "Lift Log",
            "Sleep Sounds",
            "Plant Pal",
            "Fuel Log",
            "Budget Buddy",
            "Quiet Timer",
            "Bird Notes",
            "Chess Clock",
            "Tide Table",
        )

    private fun art(name: String) = "https://icons.testtrack.invalid/$name.png"

    private val pictures =
        listOf(
            art("icon_recipes"),
            art("icon_steps"),
            art("circle_actual_com_eazyverse_bluefy"),
            art("round"),
            art("icon_weather"),
            "",
            art("circle_actual_com_arisoftware_gaan"),
            art("icon_lift"),
            art("loose"),
            art("circle_actual_com_markuljdev_bakarun"),
            art("icon_lingo"),
            art("circle_actual_com_shahadat_astramatch"),
            "",
            art("icon_tasks"),
            art("circle_actual_app_cherish_people"),
        )

    fun pkg(i: Int) = "com.example.sample$i"

    private fun seat(i: Int) = CrewSeat("seat-$i", names[i], "Owner $i", packageName = pkg(i), icon = pictures[i])

    private val own =
        CrewSeat("seat-mine", "Focus Flow", "You", packageName = "com.example.focusflow", icon = art("icon_focus"), mine = true)

    private fun seats(others: Int) = List(others, ::seat) + own

    /** What the page's own rows ask the phone. */
    val actions =
        CrewActions(
            {},
            {},
            {},
            {},
            {},
            {},
            isInstalled = { it !in setOf(pkg(0), pkg(3)) },
            sideloaded = { it == pkg(2) },
        )

    val filling =
        Crew(
            id = "crew-65",
            name = "Crew 65",
            phase = CrewPhase.OPEN,
            filling = true,
            size = 16,
            taken = 11,
            filled = 10,
            icons = List(11) { pictures[it] },
        )

    val lobby = filling.copy(id = "crew-64", name = "Crew 64", phase = CrewPhase.LOBBY, taken = 14, filled = 13, seats = seats(12))

    /** A page with a row of each kind, in the crew's order. */
    val lobbyPage =
        lobby.copy(
            taken = 9,
            filled = 8,
            seats =
                listOf(
                    seat(1),
                    seat(0).copy(notes = "test / 1234"),
                    seat(4).copy(reported = true),
                    seat(3),
                    seat(5).copy(state = SeatState.CHECKING),
                    seat(2),
                    seat(7),
                    seat(8),
                    own,
                ),
        )

    private fun app(i: Int) = CrewApp("seat-$i", names[i], pkg(i), "Owner $i", "Crew 63", feedbackDueDay = 9)

    val running =
        Crew(id = "crew-63", name = "Crew 63", phase = CrewPhase.RUN, size = 15, taken = 15, filled = 15, seats = seats(14), day = 6).run {
            val apps = List(14) { app(it).copy(done = it < 5, reported = it == 8) }
            copy(apps = apps, strip = apps)
        }

    val runningNew =
        List(15) { app(it).copy(done = it < 9, out = it == 14) }.let {
            running.copy(id = "crew-60", name = "Crew 60", size = 16, taken = 16, filled = 16, seats = seats(15), apps = it, strip = it)
        }

    val runPage =
        running.copy(
            apps =
                listOf(
                    app(1).copy(done = true, feedbackSent = true),
                    app(0),
                    app(3),
                    app(5),
                    app(4).copy(reported = true),
                    app(6).copy(done = true),
                ),
            optional = listOf(app(7)),
            left = listOf(app(8)),
            seats = seats(9),
        )

    val spot =
        VolunteerSpot("crew-61", "Crew 61", 4, 14, 2, pictures, firstNight = 5, tix = 200, state = SpotState.OPEN)

    private fun private(
        i: Int,
        state: PrivateState = PrivateState.ACCEPTED,
    ) = PrivateTest(
        "p-$i",
        "seat-$i",
        "crew-63",
        state,
        names[i],
        pkg(i),
        pictures[i],
        ownerName = "Owner $i",
        crewName = "Crew 63",
        day = 6,
        firstNight = 2,
    )

    val privateInvite = private(9, PrivateState.INVITED)
    val privateTests = listOf(private(1).copy(openedToday = true), private(0), private(6), private(8, PrivateState.ENDED))

    val finished = Crew("crew-50", "Crew 50", CrewPhase.RECORD)
    val uninstalled = setOf(pkg(1), pkg(6))
    val record =
        CrewRecord(
            crewId = "crew-50",
            crewNumber = 50,
            crewName = "Crew 50",
            startedAt = "2026-11-01T00:00:00Z",
            endedAt = "2026-11-15T00:00:00Z",
            memberNights = 14,
            appName = "Focus Flow",
            packageName = "com.example.focusflow",
            appIcon = art("icon_focus"),
            testersEveryDay = 13,
            counted = true,
            prodAccess = true,
            crewApps = List(7) { RecordApp(names[it], pkg(it), pictures[it], left = false) },
        )
    val uninstalling =
        UninstallRunState(
            "crew-50",
            order = listOf(pkg(1), pkg(0), pkg(3), pkg(2), pkg(4), pkg(5)),
            removed = setOf(pkg(1)),
            kept = setOf(pkg(3)),
            current = pkg(0),
            step = UninstallStep.ASKING,
        )

    val mine =
        listOf(
            AppEntry("a0", pkg(10), names[10], pictures[10], live = true, verifiedBy = "play", canCrew = true, canFeedback = true),
            AppEntry("a1", pkg(3), LONG, pictures[3], verifiedBy = "play", canCrew = true),
            AppEntry("a2", pkg(1), names[1], pictures[1], verifiedBy = "play"),
            AppEntry("a3", pkg(12), names[12], ""),
        )

    val reviews =
        listOf("installed", "submitted", "approved", "rejected").mapIndexed { i, state ->
            MyReview(
                "r$i",
                "post$i",
                names[i + 3],
                state,
                20 + i,
                if (state ==
                    "rejected"
                ) {
                    "The screenshot is of another app."
                } else {
                    ""
                },
                pkg(i + 3),
                icon = pictures[i + 3],
            )
        }

    val member =
        CrewTester(
            "u1",
            "Nadia Karim",
            appName = LONG,
            packageName = pkg(3),
            icon = pictures[3],
            day = 6,
            days = 5,
            line = "Opened every app tonight",
            openedTonight = true,
        )

    val SIZES = listOf(88, 52, 44, 28, 20)

    /** One of each kind of picture: package, name, address. */
    val kinds =
        listOf(1, 5, 2, 3, 0, 8, 12, 4, 7).map { Triple(pkg(it), names[it], pictures[it]) }
}
