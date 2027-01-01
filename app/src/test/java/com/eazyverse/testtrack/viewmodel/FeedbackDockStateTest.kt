package com.eazyverse.testtrack.viewmodel

import android.app.Application
import android.net.Uri
import androidx.core.content.edit
import com.eazyverse.testtrack.data.FeedbackStore
import com.eazyverse.testtrack.domain.DockEdge
import com.eazyverse.testtrack.domain.DockSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What the feedback control shows from one app to the next: the last picture stays until the next one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FeedbackDockStateTest {
    private fun stop(name: String) = FeedbackStop(name, "crew", name, "com.example.$name", null)

    private val first = Uri.parse("file:///one.jpg")
    private val onTwo =
        FeedbackDockState(stop("one"), 1, 3, FeedbackDockPhase.READY)
            .taking()
            .outOfSight()
            .took(first)
            .opening(stop("two"), 2, again = false)

    @Test
    fun the_last_picture_stays_until_the_next_one_is_taken() {
        val one = FeedbackSaved("one", first)
        assertEquals(one, onTwo.saved)
        assertEquals(one, onTwo.copy(phase = FeedbackDockPhase.READY).saved)
        assertEquals(one, onTwo.away().saved)
        assertEquals(one, onTwo.opening(stop("two"), 2, again = false).saved)
        // A try that gives no picture keeps it too.
        val missed = onTwo.taking().outOfSight().missed()
        assertTrue(missed.noPicture)
        assertEquals(one, missed.saved)
        val second = Uri.parse("file:///two.jpg")
        val taken = onTwo.taking().outOfSight().took(second)
        assertEquals(FeedbackSaved("two", second), taken.saved)
    }

    @Test
    fun taking_it_again_keeps_the_first_picture_to_show() {
        val again = onTwo.opening(stop("one"), 1, again = true)
        assertTrue(again.again)
        assertEquals(first, again.saved?.picture)
        // Kept after all: back on the second app, and it can still be taken again.
        val back = again.opening(stop("two"), 2, again = false)
        assertEquals(onTwo, back)
    }

    @Test
    fun no_picture_is_said_until_the_next_try() {
        val missed = onTwo.taking().missed()
        assertTrue(missed.taking().noPicture)
        assertFalse(missed.taking().outOfSight().noPicture)
        assertFalse(missed.away().noPicture)
    }

    @Test
    fun the_control_starts_in_the_bottom_corner_and_forgets_the_wide_bars_place() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("feedback_pictures", 0)
        prefs.edit(commit = true) {
            putString("edge", "TOP")
            putFloat("along", 0.5f)
        }
        assertEquals(DockSpot(DockEdge.RIGHT, 1f), FeedbackStore.spot(context, rightToLeft = false))
        assertEquals(DockSpot(DockEdge.LEFT, 1f), FeedbackStore.spot(context, rightToLeft = true))
        FeedbackStore.keepSpot(context, DockSpot(DockEdge.BOTTOM, 0.25f))
        assertEquals(DockSpot(DockEdge.BOTTOM, 0.25f), FeedbackStore.spot(context, rightToLeft = true))
        assertFalse(prefs.contains("edge"))
    }
}
