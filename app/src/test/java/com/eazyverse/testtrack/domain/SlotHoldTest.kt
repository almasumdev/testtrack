package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Where a slot's hour has got to, from the server's words and its clock. */
class SlotHoldTest {
    private val now = Instant.parse("2026-12-22T10:00:00Z")

    private fun hold(
        state: String?,
        installBy: String? = null,
        canRestart: String? = null,
        restartAt: String? = null,
        onPhone: Boolean = false,
        ahead: Duration = Duration.ZERO,
    ) = slotHoldOf(state, installBy, canRestart, restartAt, onPhone, now, ahead)

    @Test
    fun an_older_server_says_nothing() {
        assertEquals(SlotHold.None, hold(null))
        assertEquals(SlotHold.None, hold("something_new", installBy = "2026-12-22T11:00:00Z"))
        assertEquals(SlotHold.None, hold("held"))
    }

    @Test
    fun a_running_hold_says_until_when() {
        assertEquals(SlotHold.Held(Instant.parse("2026-12-22T11:00:00Z")), hold("held", installBy = "2026-12-22T11:00:00+00:00"))
    }

    @Test
    fun the_hour_being_up_reads_as_over_while_the_server_is_still_in_its_grace() {
        assertEquals(SlotHold.Over, hold("held", installBy = "2026-12-22T10:00:00Z"))
        assertEquals(SlotHold.Over, hold("held", installBy = "2026-12-22T09:45:00Z"))
    }

    @Test
    fun the_servers_clock_is_what_counts_and_times_come_back_on_the_phones() {
        // The phone is ten minutes slow: the server is already at 10:10.
        val slow = Duration.ofMinutes(10)
        assertEquals(SlotHold.Over, hold("held", installBy = "2026-12-22T10:05:00Z", ahead = slow))
        assertEquals(
            SlotHold.Held(Instant.parse("2026-12-22T10:50:00Z")),
            hold("held", installBy = "2026-12-22T11:00:00Z", ahead = slow),
        )
        // Ten minutes fast: 9:55 by the server has not come yet.
        assertEquals(
            SlotHold.Held(Instant.parse("2026-12-22T10:05:00Z")),
            hold("held", installBy = "2026-12-22T09:55:00Z", ahead = slow.negated()),
        )
    }

    @Test
    fun an_ended_hold_is_started_again_full_or_waiting() {
        assertEquals(SlotHold.Over, hold("ended", canRestart = "ok"))
        assertEquals(SlotHold.Over, hold("ended"))
        assertEquals(SlotHold.NoSlots, hold("ended", canRestart = "full"))
        assertEquals(
            SlotHold.WaitUntil(Instant.parse("2026-12-23T09:00:00Z")),
            hold("ended", canRestart = "wait", restartAt = "2026-12-23T09:00:00Z"),
        )
        assertEquals(SlotHold.WaitUntil(null), hold("ended", canRestart = "wait"))
        assertEquals(SlotHold.Over, hold("ended", canRestart = "wait", restartAt = "2026-12-22T09:59:00Z"))
    }

    @Test
    fun an_app_already_on_the_phone_does_not_wait_but_still_needs_a_slot() {
        assertEquals(SlotHold.Over, hold("ended", canRestart = "wait", restartAt = "2026-12-23T09:00:00Z", onPhone = true))
        assertEquals(SlotHold.NoSlots, hold("ended", canRestart = "full", onPhone = true))
    }
}
