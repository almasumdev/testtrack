package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.domain.NotifyAsk.Answer
import com.eazyverse.testtrack.domain.NotifyAsk.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning notifications on asks inside the app, and only goes to the phone's settings when it has to. */
class NotifyAskTest {
    private fun tap(
        on: Boolean = false,
        sdk: Int = 34,
        permission: Boolean = false,
    ) = NotifyAsk.onTap(on, sdk, permission)

    /** A refusal after the dialog was up for a while; each test changes what differs. */
    private val no =
        Answer(granted = false, rationaleBefore = false, rationaleAfter = false, refusedBefore = false, tookMs = 2_500)

    @Test
    fun the_first_tap_asks() {
        assertEquals(Step.ASK, tap())
        assertEquals(Step.ASK, tap(sdk = 33))
        assertTrue(NotifyAsk.canAsk(34, permission = false, refusedBefore = false, rationale = false))
    }

    @Test
    fun refused_once_stays_here_and_the_next_tap_asks_again() {
        val once = no.copy(rationaleAfter = true)
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(once))
        assertTrue(NotifyAsk.refused(once))
        // However fast the refusal was, there was a dialog.
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(once.copy(tookMs = 100)))
        assertTrue(NotifyAsk.canAsk(34, permission = false, refusedBefore = true, rationale = true))
    }

    @Test
    fun the_last_refusal_stays_here_and_only_the_tap_after_it_opens_settings() {
        val last = no.copy(rationaleBefore = true, refusedBefore = true)
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(last))
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(last.copy(tookMs = 100)))
        assertTrue(NotifyAsk.refused(last))
        assertFalse(NotifyAsk.canAsk(34, permission = false, refusedBefore = true, rationale = false))

        val after = no.copy(refusedBefore = true, tookMs = 100)
        assertEquals(Step.SETTINGS, NotifyAsk.onAnswer(after))
        // A slow phone changes nothing once a refusal is on record.
        assertEquals(Step.SETTINGS, NotifyAsk.onAnswer(after.copy(tookMs = 2_500)))
    }

    @Test
    fun turned_off_for_good_in_the_phones_settings_is_told_by_the_speed() {
        val silent = no.copy(tookMs = 150)
        assertEquals(Step.SETTINGS, NotifyAsk.onAnswer(silent))
        assertTrue(NotifyAsk.refused(silent))
    }

    @Test
    fun closing_the_dialog_is_not_a_refusal() {
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(no))
        assertFalse(NotifyAsk.refused(no))
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(no.copy(tookMs = NotifyAsk.NO_DIALOG_MS)))
        // Closed on the second ask, the hint stays as it was.
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(no.copy(rationaleBefore = true, rationaleAfter = true, refusedBefore = true)))
    }

    @Test
    fun granted_stays_here_and_forgets_refusals() {
        val yes = no.copy(granted = true, rationaleBefore = true, refusedBefore = true, tookMs = 100)
        assertEquals(Step.NOTHING, NotifyAsk.onAnswer(yes))
        assertFalse(NotifyAsk.refused(yes))
    }

    @Test
    fun on_opens_settings_where_it_can_be_turned_off() = assertEquals(Step.SETTINGS, tap(on = true, permission = true))

    @Test
    fun switched_off_with_the_permission_held_opens_settings() {
        assertEquals(Step.SETTINGS, tap(permission = true))
        assertFalse(NotifyAsk.canAsk(34, permission = true, refusedBefore = false, rationale = false))
    }

    @Test
    fun android_12_has_no_dialog() {
        assertEquals(Step.SETTINGS, tap(sdk = 32))
        assertFalse(NotifyAsk.canAsk(32, permission = false, refusedBefore = false, rationale = false))
    }
}
