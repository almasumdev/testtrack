package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.os.Looper
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiVolunteerSpots
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VolunteerListTest {
    private fun spot(
        id: String,
        state: SpotState = SpotState.OPEN,
    ) = VolunteerSpot(id, "Crew $id", 3, 14, 1, emptyList(), 4, 11, state)

    @Test fun terminalRefusalsEndTheJoin() {
        listOf("not_running", "not_started", "too_late", "has_seat", "already_here", "already_volunteering", "no_room").forEach {
            assertTrue(it, ApiError(409, "conflict", "", mapOf("reason" to it)).endsJoin)
        }
        assertTrue(ApiError(403, "same_phone", "").endsJoin)
        assertTrue(ApiError(404, "not_found", "").endsJoin)
        assertFalse(ApiError(429, "rate_limited", "").endsJoin)
        assertFalse(ApiError(500, "unknown", "").endsJoin)
    }

    @Test fun thePickedCrewStaysOnlyWhileOpenOrBeingJoined() {
        val picked = spot("a")
        assertEquals(picked, keptPick(picked, listOf(spot("a")), null))
        assertNull(keptPick(picked, listOf(spot("a", SpotState.VOLUNTEERING)), null))
        assertNull(keptPick(picked, listOf(spot("b")), null))
        assertNull(keptPick(picked, emptyList(), "b"))
        assertEquals(picked, keptPick(picked, emptyList(), "a"))
    }

    @Test fun aCancelledOlderReadSaysNothing() {
        val answers = mutableListOf<CompletableDeferred<ApiVolunteerSpots>>()
        val vm = VolunteerViewModel { CompletableDeferred<ApiVolunteerSpots>().also(answers::add).await() }
        val main = shadowOf(Looper.getMainLooper())
        vm.load()
        main.idle()
        vm.load()
        main.idle()
        assertTrue(vm.loading)
        assertFalse(vm.failed)
        assertNull(vm.spots)
        answers.last().complete(ApiVolunteerSpots())
        main.idle()
        assertFalse(vm.loading)
        assertNotNull(vm.spots)
    }
}
