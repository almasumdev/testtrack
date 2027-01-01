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
import com.eazyverse.testtrack.net.ApiSetupApp
import com.eazyverse.testtrack.net.ApiVolunteerSetup
import com.eazyverse.testtrack.net.SetupInstallIn
import kotlinx.coroutines.CompletableDeferred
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

/** What a volunteer setup does between the phone and the server, with both played by [FakePort]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VolunteerSetupViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val port = FakePort()
    private val saved = SavedStateHandle()
    private val vm = VolunteerSetupViewModel(saved, port)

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
        assertTrue(vm.gone)
        port.readFail = IOException()
        vm.open(context, "s")
        idle()
        assertTrue(vm.failed)
        assertFalse(vm.gone)
    }

    @Test fun givingItBackEndsIt() {
        opened()
        var done = false
        vm.giveBack(context) { done = true }
        idle()
        assertTrue(done)
        assertEquals(SetupState.GIVEN_BACK, vm.setup?.state)
    }

    private fun app(seat: String) = SetupApp(seat, seat, "pkg.$seat")

    private fun rows() = vm.view { PhoneCopy.NONE }!!.rows

    /** A server with one setup of two apps, and the phone it is set up on. */
    private class FakePort : SetupPort {
        var id = "s"
        var here = emptyList<String>()
        var fail: Exception? = null
        var readFail: Exception? = null
        var hold: CompletableDeferred<Unit>? = null
        val checks = mutableListOf<List<String>>()
        val starts = mutableListOf<String>()
        val ended = mutableListOf<String>()

        private fun answer(
            state: String = "open",
            installed: List<String> = emptyList(),
        ) = ApiVolunteerSetup(
            id,
            "c",
            crewName = "Crew 65",
            state = state,
            apps = listOf("a", "b").map { ApiSetupApp(it, it, "pkg.$it", installed = it in installed) },
        )

        override fun phoneId(context: Context) = "phone"

        override suspend fun start(
            context: Context,
            crewId: String,
            phoneId: String,
        ): ApiVolunteerSetup {
            fail?.let { throw it }
            starts += crewId
            return answer()
        }

        override suspend fun current() = answer()

        override suspend fun read(id: String): ApiVolunteerSetup {
            readFail?.let { throw it }
            return answer()
        }

        override suspend fun installs(
            context: Context,
            apps: List<SetupApp>,
        ) = here.map { SetupInstallIn(it, "com.android.vending") }

        override suspend fun check(
            id: String,
            phoneId: String,
            installs: List<SetupInstallIn>,
        ): ApiVolunteerSetup {
            checks += installs.map { it.seatId }
            hold?.await()
            fail?.let { throw it }
            return answer(if (installs.size == 2) "joined" else "open", installs.map { it.seatId })
        }

        override suspend fun cantInstall(
            id: String,
            phoneId: String,
            seatId: String,
            reason: String,
            note: String,
        ) = answer()

        override suspend fun giveBack(id: String) = answer("given_back")

        override fun over(
            context: Context,
            id: String,
        ) {
            ended += id
        }
    }
}
