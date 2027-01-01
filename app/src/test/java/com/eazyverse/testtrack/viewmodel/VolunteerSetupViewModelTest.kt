package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.eazyverse.testtrack.domain.CantStart
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.SetupStep
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** What a volunteer setup does between the phone and the server, with both played by [FakeSetupPort]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VolunteerSetupViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val port = FakeSetupPort()
    private val saved = SavedStateHandle()
    private val vm = VolunteerSetupViewModel(saved, port)

    /** A snack is the whole app's: one left up would stand in the next test's sheet. */
    @After fun clean() = Snacks.clear()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun opened() {
        vm.open(context, "s")
        idle()
    }

    @Test fun openingReadsItThenSaysWhatIsOnThePhone() {
        port.here = listOf("a")
        opened()
        assertEquals(listOf(listOf("a")), port.checks)
        assertEquals(1, vm.setup?.apps?.count { it.installed })
        assertFalse(vm.checking)
    }

    @Test fun theLastInstallConfirmsByItselfAndStopsLooking() {
        opened()
        port.here = listOf("a", "b")
        vm.returned(context)
        idle()
        assertEquals(SetupState.JOINED, vm.setup?.state)
        assertEquals(listOf("s"), port.ended)
        vm.look(context)
        idle()
        assertEquals("nothing is asked once it is over", 2, port.checks.size)
    }

    @Test fun comingBackFromPlayWithoutTheAppMarksItAsTried() {
        opened()
        vm.goingToPlay(app("a"))
        vm.returned(context)
        idle()
        assertTrue(rows().single { it.app.seatId == "a" }.tried)
        assertFalse(rows().single { it.app.seatId == "b" }.tried)
    }

    @Test fun whatWasTriedOutlivesTheProcess() {
        opened()
        vm.goingToPlay(app("a"))
        vm.returned(context)
        idle()
        val again = VolunteerSetupViewModel(SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) }), port)
        again.open(context, "s")
        idle()
        assertTrue(
            again
                .view { PhoneCopy.NONE }!!
                .rows
                .single { it.app.seatId == "a" }
                .tried,
        )
    }

    @Test fun aLookAskedForDuringAnotherFollowsIt() {
        opened()
        port.hold = CompletableDeferred()
        vm.look(context)
        idle()
        vm.look(context)
        vm.look(context)
        idle()
        assertEquals(2, port.checks.size)
        port.hold?.complete(Unit)
        port.hold = null
        idle()
        assertEquals(3, port.checks.size)
    }

    @Test fun offlineKeepsTheListAndClearsOnTheNextAnswer() {
        opened()
        port.fail = IOException("no network")
        vm.look(context)
        idle()
        assertTrue(vm.offline)
        assertEquals(2, rows().size)
        port.fail = null
        vm.look(context)
        idle()
        assertFalse(vm.offline)
    }

    @Test fun startedOnAnotherPhoneItIsReadOnlyUntilItIsBroughtHere() {
        port.fail = ApiError(409, "conflict", "", mapOf("reason" to "other_phone"))
        opened()
        assertEquals(SetupStep.ContinueHere, vm.view { PhoneCopy.NONE }?.step)
        vm.look(context)
        idle()
        assertEquals(1, port.checks.size)
        port.fail = null
        vm.continueHere(context)
        idle()
        assertFalse(vm.otherPhone)
        assertEquals(listOf("c"), port.starts)
        assertEquals(2, port.checks.size)
    }

    @Test fun aRefusedStartSaysWhyAndStartsNothing() {
        port.fail = ApiError(409, "conflict", "", mapOf("reason" to "wait", "scope" to "crew", "until" to "2027-01-05T08:00:00Z"))
        vm.start(context, "c", "Crew 65") { error("started") }
        idle()
        assertEquals(CantStart.WAIT_CREW, vm.refusal?.why)
        assertNull(vm.starting)
        assertNull(vm.setup)
    }

    @Test fun anotherSetupIsReadFresh() {
        opened()
        vm.goingToPlay(app("a"))
        vm.returned(context)
        idle()
        port.id = "s2"
        vm.open(context, "s2")
        idle()
        assertEquals("s2", vm.setup?.id)
        assertFalse(rows().any { it.tried })
    }

    @Test fun anUnknownSetupIsGoneAndAFailedReadIsNot() {
        port.readFail = ApiError(404, "not_found", "")
        opened()
        assertEquals("s", vm.goneId)
        port.readFail = IOException()
        vm.open(context, "s")
        idle()
        assertTrue(vm.failed)
        assertNull(vm.goneId)
    }

    @Test fun givingItBackEndsIt() {
        opened()
        var done = false
        vm.giveBack(context) { done = true }
        idle()
        assertTrue(done)
        assertEquals(SetupState.GIVEN_BACK, vm.setup?.state)
    }

    @Test fun theFourthReportEndsItAndNothingIsAskedAfterIt() {
        opened()
        port.reported = "unfit"
        var done = 0
        vm.report(context, app("a"), "no_page", "") { done++ }
        idle()
        assertEquals(SetupState.UNFIT, vm.setup?.state)
        assertEquals(1, done)
        assertEquals(listOf("s"), port.ended)
        assertEquals(1, port.checks.size)
        assertFalse(vm.reporting)
    }

    @Test fun aReportOfAnAppThatHasLeftClosesItsSheetAndLooksAgain() {
        opened()
        port.reportFail = ApiError(409, "conflict", "", mapOf("reason" to "app_gone"))
        var done = 0
        vm.report(context, app("a"), "no_page", "") { done++ }
        idle()
        assertEquals(1, done)
        assertEquals(SetupState.OPEN, vm.setup?.state)
        assertEquals(2, port.checks.size)
    }

    @Test fun aLookAnsweredLateChangesNothingAfterANewerAnswer() {
        opened()
        port.hold = CompletableDeferred()
        vm.look(context)
        idle()
        vm.giveBack(context) {}
        idle()
        assertEquals(SetupState.GIVEN_BACK, vm.setup?.state)
        port.hold?.complete(Unit)
        idle()
        assertEquals("the open answer came late", SetupState.GIVEN_BACK, vm.setup?.state)
        assertFalse(vm.checking)
    }

    @Test fun aLookRefusedLateDoesNotTakeTheSetupBackToTheOtherPhone() {
        opened()
        val held = CompletableDeferred<Unit>()
        port.hold = held
        vm.look(context)
        idle()
        port.hold = null
        vm.start(context, "c", "Crew 65") {}
        idle()
        port.fail = ApiError(409, "conflict", "", mapOf("reason" to "other_phone"))
        held.complete(Unit)
        idle()
        assertFalse(vm.otherPhone)
    }

    @Test fun aSetupFoundOpenIsWatchedOnceAndAStartAlways() {
        opened()
        vm.look(context)
        idle()
        assertEquals("a start whose answer was lost is found like this", listOf("s"), port.watched)
        vm.start(context, "c", "Crew 65") {}
        idle()
        assertEquals(listOf("s", "s"), port.watched)
    }

    @Test fun oneTheServerNoLongerHasIsNotLeftOpen() {
        opened()
        port.fail = ApiError(404, "not_found", "")
        vm.look(context)
        idle()
        assertNull(vm.setup)
        assertEquals("s", vm.goneId)
        assertEquals(listOf("s"), port.ended)
        port.fail = null
        vm.open(context, "s")
        idle()
        port.readFail = ApiError(404, "not_found", "")
        vm.reread(context)
        idle()
        assertNull(vm.setup)
        assertEquals("s", vm.goneId)
    }

    @Test fun aRefusalIsSaidOnlyForALookThePersonAskedFor() {
        opened()
        Snacks.clear()
        port.fail = ApiError(429, "rate_limited", "Too many tries")
        vm.look(context)
        idle()
        assertNull(snack())
        vm.look(context, asked = true)
        idle()
        assertEquals("Too many tries", snack())
    }

    @Test fun anotherPhonesSetupIsReadAgainWhenItsPageOpens() {
        port.fail = ApiError(409, "conflict", "", mapOf("reason" to "other_phone"))
        opened()
        port.state = "expired"
        vm.open(context, "s")
        idle()
        assertEquals(SetupState.EXPIRED, vm.setup?.state)
    }

    private fun app(seat: String) = SetupApp(seat, seat, "pkg.$seat")

    private fun rows() = vm.view { PhoneCopy.NONE }!!.rows

    private fun snack() = Snacks.showing?.text
}
