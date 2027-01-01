package com.eazyverse.testtrack.video

import com.eazyverse.testtrack.domain.FIRST_GROUP
import com.eazyverse.testtrack.domain.GroupCheck
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.ui.CrewMember
import com.eazyverse.testtrack.ui.CrewVolunteer
import com.eazyverse.testtrack.viewmodel.AppNights
import com.eazyverse.testtrack.viewmodel.MemberNight
import com.eazyverse.testtrack.viewmodel.MemberNights
import com.eazyverse.testtrack.viewmodel.OpenSetup
import com.eazyverse.testtrack.viewmodel.SpotState
import java.time.Duration
import java.time.Instant
import com.eazyverse.testtrack.video.AppListSamples as Apps

/** One crew's volunteer setup at every point it can reach, for [VolunteerSetupShots]. */
internal object VolunteerSetupSamples {
    val now: Instant = Instant.now()

    private fun hours(h: Double): Instant = now + Duration.ofSeconds((h * 3600).toLong())

    private val seats = Apps.running.seats.filter { !it.mine }

    val setup =
        VolunteerSetup(
            id = "setup-1",
            crewId = "crew-65",
            crewName = "Crew 65",
            state = SetupState.OPEN,
            endsAt = hours(2.24),
            left = Duration.ofMinutes(134),
            groupCheck = GroupCheck.OK,
            groups = listOf(FIRST_GROUP),
            day = 6,
            firstNight = 6,
            firstOwedBefore = hours(5.0),
            tixNight = 20,
            tixTotal = 180,
            apps = seats.map { SetupApp(it.id, it.appName, it.packageName, it.icon) },
        )

    /** [setup] with its first [installed] apps on the phone and counted. */
    fun view(
        installed: Int,
        of: VolunteerSetup = setup,
    ): SetupView {
        val apps = of.apps.mapIndexed { i, app -> if (i < installed) app.copy(installed = true) else app }
        return SetupView(
            of.copy(apps = apps),
            phone = apps.take(installed).associate { it.packageName to PhoneCopy.FROM_PLAY },
            answers = 1,
        )
    }

    fun VolunteerSetup.app(
        at: Int,
        change: SetupApp.() -> SetupApp,
    ) = copy(apps = apps.mapIndexed { i, app -> if (i == at) app.change() else app })

    fun over(
        state: SetupState,
        end: String = "",
        installed: Int = 9,
        retryIn: Double? = null,
        all: Boolean = false,
    ): SetupView {
        val done = setup.copy(state = state, end = end, retryAt = retryIn?.let(::hours), retryAll = all)
        return view(installed, done).let { if (installed == 0) it.copy(phone = emptyMap()) else it }
    }

    val spot =
        Apps.spot.copy(
            crewId = "crew-65",
            name = "Crew 65",
            day = 6,
            firstNight = 6,
            free = 1,
            tix = 180,
            firstOptional = false,
            firstOwedBefore = hours(9.0),
            apps = 14,
            setupUntil = hours(3.0),
        )
    val spots =
        listOf(
            spot,
            spot.copy(crewId = "crew-63", name = "Crew 63", day = 9, firstNight = 9, free = 2, tix = 120),
            spot.copy(crewId = "crew-61", name = "Crew 61", day = 4, firstNight = 4, state = SpotState.WAIT, openAt = hours(20.0)),
        )
    val waiting = spots.map { it.copy(state = SpotState.OPEN) }
    val dependsSpot = spot.copy(firstOwedBefore = hours(1.5))
    val optionalSpot = spot.copy(firstOptional = true, firstOwedBefore = null)
    val lateSpot = optionalSpot.copy(setupUntil = hours(11.0))
    val tomorrowSpot = spot.copy(day = 0, firstNight = 1, firstOwedBefore = null, tix = 280)
    val open = OpenSetup("setup-1", "crew-65", "Crew 65", 9, 14, hours(2.24), Duration.ofMinutes(134), false)

    /** A volunteer's own crew on their first night, which is theirs to skip. */
    val optionalCrew =
        Apps.running.run {
            val fresh = apps.map { it.copy(done = false, reported = false) }
            copy(
                id = "crew-65",
                name = "Crew 65",
                seats = seats.filter { !it.mine },
                apps = emptyList(),
                optional = fresh,
                strip = fresh,
                firstNight = 6,
                volunteer = CrewVolunteer("v1", canReport = true, optionalNight = true),
            )
        }

    /** A crew with somebody setting up, and a volunteer whose first night is tonight. */
    val testersCrew =
        Apps.running.copy(
            settingUp = 1,
            volunteers =
                listOf(
                    CrewMember("v1", "Sam Taylor", "", day = 6, owedToday = 14, volunteer = true, firstNight = 6, firstOptional = false),
                ),
        )

    private fun nights(
        id: String,
        name: String,
        from: Int = 1,
        volunteer: Boolean = false,
    ) = MemberNights(
        id,
        name,
        day = 6,
        out = false,
        nights = (from..5).map { MemberNight(it, "2027-01-0${it}T20:00:00Z", 24_000, "", byHand = false, counts = true) },
        firstNight = from,
        volunteer = volunteer,
    )

    val nights =
        AppNights(
            "Focus Flow",
            14,
            listOf(
                nights("m1", "Nadia Karim"),
                nights("m2", "Owen Price"),
                nights("v1", "Sam Taylor", from = 6, volunteer = true),
                nights("v2", "Ines Duarte", from = 3, volunteer = true),
            ),
        )
}
