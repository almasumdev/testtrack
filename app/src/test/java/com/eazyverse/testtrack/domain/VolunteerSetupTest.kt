package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class VolunteerSetupTest {
    private val now = Instant.parse("2027-01-04T12:00:00Z")

    private fun app(
        n: Int,
        installed: Boolean = false,
        reported: Boolean = false,
        added: Boolean = false,
    ) = SetupApp("s$n", "App $n", "p$n", installed = installed, reported = reported, added = added)

    private fun setup(
        vararg apps: SetupApp,
        group: GroupCheck = GroupCheck.OK,
        paused: Boolean = false,
        state: SetupState = SetupState.OPEN,
        end: String = "",
    ) = VolunteerSetup("v", "c", "Crew 65", state, end = end, paused = paused, groupCheck = group, apps = apps.toList())

    private fun first(
        night: Int = 6,
        day: Int = 6,
        optional: Boolean = false,
        owedBefore: Instant? = null,
        doneBy: Instant? = now + Duration.ofHours(3),
    ) = FirstNight.of(night, day, optional, owedBefore, doneBy, now)

    @Test fun tonightCountsWhenEvenTheLastMinuteIsEarlyEnough() {
        assertEquals(FirstNight.Counts, first(owedBefore = now + Duration.ofHours(5)))
        assertEquals(FirstNight.Counts, first())
    }

    @Test fun tonightDependsWhenTheLineFallsInsideTheThreeHours() {
        val line = now + Duration.ofHours(1)
        assertEquals(FirstNight.CountsUntil(line), first(owedBefore = line))
    }

    @Test fun tonightIsOptionalOnceTheLineIsPassedWithoutWaitingForTheServer() {
        assertEquals(FirstNight.Optional, first(owedBefore = now - Duration.ofMinutes(1)))
        assertEquals(FirstNight.Optional, first(optional = true))
    }

    @Test fun aRunNotBegunStartsTomorrow() = assertEquals(FirstNight.Tomorrow, first(night = 1, day = 0))

    @Test fun rowsPutWhatIsLeftFirstThenReportedThenIn() {
        val view =
            SetupView(
                setup(app(1, installed = true), app(2, reported = true), app(3), app(4)),
                phone = mapOf("p1" to PhoneCopy.FROM_PLAY, "p4" to PhoneCopy.SIDELOADED),
                answers = 1,
            )
        assertEquals(listOf("s3", "s4", "s2", "s1"), view.rows.map { it.app.seatId })
        assertEquals(1, view.installed)
        assertEquals(1, view.reported)
        assertEquals(2, view.toGo)
    }

    @Test fun anInstalledAppKeepsItsPlaceAndTheNextOneIsTheFirstNotIn() {
        val view = SetupView(setup(app(1), app(2), app(3)), mapOf("p1" to PhoneCopy.FROM_PLAY), order = listOf("s1", "s2", "s3"))
        assertEquals(listOf("s1", "s2", "s3"), view.rows.map { it.app.seatId })
        assertEquals(SetupStep.Install(app(2)), view.step)
    }

    @Test fun theGroupComesBeforeAnyInstall() {
        val view = SetupView(setup(app(1), group = GroupCheck.MISSING))
        assertEquals(SetupStep.JoinGroup, view.step)
        assertTrue(view.appsLocked)
    }

    @Test fun aNewGroupWithEveryAppInIsJoinedFirst() {
        val done = setup(app(1, installed = true), group = GroupCheck.MISSING)
        val view = SetupView(done, mapOf("p1" to PhoneCopy.FROM_PLAY), answers = 1)
        assertEquals(0, view.toGo)
        assertEquals(SetupStep.JoinGroup, view.step)
        assertEquals(SetupNote.TO_GO, view.note)
    }

    @Test fun nextIsTheFirstAppAndACopyFromElsewhereIsRemoved() {
        assertEquals(SetupStep.Install(app(1)), SetupView(setup(app(1), app(2))).step)
        val side = SetupView(setup(app(1)), phone = mapOf("p1" to PhoneCopy.SIDELOADED))
        assertEquals(SetupStep.Remove(app(1)), side.step)
    }

    @Test fun anInstallCountsAtOnceUntilTheServerWasAskedAndDidNotCountIt() {
        val phone = mapOf("p1" to PhoneCopy.FROM_PLAY)
        val asking = SetupView(setup(app(1)), phone, checking = true)
        assertEquals(1, asking.installed)
        assertEquals(SetupNote.FINISHING, asking.note)
        assertEquals(SetupStep.Checking, asking.step)
        val asked = SetupView(setup(app(1)), phone, answers = 1)
        assertEquals(SetupRowState.NOT_COUNTED, asked.rows.single().state)
        assertEquals(SetupNote.NOT_COUNTED, asked.note)
        assertEquals(SetupStep.CheckAgain, asked.step)
        assertTrue(asked.waitsOnServer)
    }

    @Test fun anAppUninstalledAgainIsToInstallAgain() {
        assertEquals(SetupStep.Install(app(1, installed = true)), SetupView(setup(app(1, installed = true))).step)
    }

    @Test fun aReportedAppThatInstallsAfterAllIsIn() {
        val view = SetupView(setup(app(1, reported = true, installed = true)), mapOf("p1" to PhoneCopy.FROM_PLAY), answers = 1)
        assertEquals(SetupRowState.IN, view.rows.single().state)
    }

    @Test fun offlineAndGoogleAwayAskToTryAgainAndLookByThemselves() {
        val offline = SetupView(setup(app(1)), offline = true)
        assertEquals(SetupStep.TryAgain to SetupNote.OFFLINE, offline.step to offline.note)
        val unread = setup(app(1), group = GroupCheck.UNREACHABLE, paused = true)
        val away = SetupView(unread.copy(missingGroups = listOf("g1")))
        assertEquals(SetupStep.TryAgain to SetupNote.GOOGLE_AWAY, away.step to away.note)
        assertTrue(offline.waitsOnServer && away.waitsOnServer)
        assertFalse(away.appsLocked)
        assertEquals(SetupStep.Install(app(1)), SetupView(unread).step)
    }

    @Test fun anotherPhonesSetupIsOnlyRead() {
        val view = SetupView(setup(app(1)), otherPhone = true, offline = true)
        assertEquals(SetupStep.ContinueHere, view.step)
        assertFalse(view.waitsOnServer)
    }

    @Test fun aLateAppIsSaidUntilItIsIn() {
        assertEquals(SetupNote.ADDED, SetupView(setup(app(1), app(2, added = true))).note)
        val phone = mapOf("p2" to PhoneCopy.FROM_PLAY)
        assertEquals(SetupNote.TO_GO, SetupView(setup(app(1), app(2, added = true)), phone).note)
    }

    @Test fun everyEndHasItsKindAndANewOneTheGeneralKind() {
        fun over(
            state: SetupState,
            end: String = "",
        ) = SetupOver.of(setup(state = state, end = end))
        assertEquals(SetupOver.TIME_OUT, over(SetupState.EXPIRED))
        assertEquals(SetupOver.UNFIT, over(SetupState.UNFIT))
        assertEquals(SetupOver.GAVE_BACK, over(SetupState.GIVEN_BACK))
        assertEquals(SetupOver.SPOT_CLOSED, over(SetupState.RELEASED, "place_closed"))
        assertEquals(SetupOver.TOO_LATE, over(SetupState.RELEASED, "too_late"))
        assertEquals(SetupOver.GOOGLE_AWAY, over(SetupState.RELEASED, "google_down"))
        assertEquals(SetupOver.SERVER_LATE, over(SetupState.RELEASED, "server_gap"))
        assertEquals(SetupOver.RELEASED, over(SetupState.RELEASED, "account"))
        assertEquals(SetupOver.RELEASED, over(SetupState.of("something_new")))
    }

    @Test fun refusalsAreToldApart() {
        assertEquals(CantStart.SAME_PHONE, CantStart.of("same_phone", "volunteer.same_phone", emptyMap()))
        assertEquals(CantStart.PHONE_BUSY, CantStart.of("same_phone", "volunteer.setup_phone", emptyMap()))
        assertEquals(CantStart.WAIT_ALL, CantStart.of("conflict", "", mapOf("reason" to "wait", "scope" to "all")))
        assertEquals(CantStart.WAIT_CREW, CantStart.of("conflict", "", mapOf("reason" to "wait", "scope" to "crew")))
        assertEquals(CantStart.SETTING_UP, CantStart.of("conflict", "", mapOf("reason" to "already_setting_up")))
        assertNull(CantStart.of("internal", "", emptyMap()))
    }
}
