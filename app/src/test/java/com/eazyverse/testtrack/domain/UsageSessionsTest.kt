package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.domain.UsageSessions.Event
import com.eazyverse.testtrack.domain.UsageSessions.Kind.PAUSED
import com.eazyverse.testtrack.domain.UsageSessions.Kind.RESUMED
import com.eazyverse.testtrack.domain.UsageSessions.Kind.SCREEN_OFF
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Every event ordering a phone has been seen (or is known) to produce, with the time it should
 * come to. Seconds throughout, for reading; the function works in milliseconds.
 */
class UsageSessionsTest {
    private val app = "com.example.app"
    private val other = "com.other"

    private fun on(
        at: Int,
        activity: String = "Main",
        pkg: String = app,
    ) = Event(RESUMED, pkg, activity, at * 1000L)

    private fun off(
        at: Int,
        activity: String = "Main",
        pkg: String = app,
    ) = Event(PAUSED, pkg, activity, at * 1000L)

    private fun dark(at: Int) = Event(SCREEN_OFF, "android", "", at * 1000L)

    private fun seconds(
        events: List<Event>,
        since: Int = 0,
        now: Int = 1000,
    ) = UsageSessions.foregroundMs(events, app, since * 1000L, now * 1000L) / 1000

    @Test
    fun a_plain_visit_counts_from_open_to_close() {
        assertEquals(30, seconds(listOf(on(10), off(40))))
    }

    @Test
    fun a_visit_still_open_runs_to_now() {
        assertEquals(35, seconds(listOf(on(10)), now = 45))
    }

    @Test
    fun splash_to_main_in_order_counts_the_whole_visit() {
        val events = listOf(on(10, "Splash"), off(12, "Splash"), on(12, "Main"), off(50, "Main"))
        assertEquals(40, seconds(events))
    }

    @Test
    fun splash_to_main_with_main_resumed_first_counts_the_whole_visit() {
        // The ordering that used to lose everything after the splash: main resumes, then the
        // splash pauses, and the old pairing closed the visit there.
        val events = listOf(on(10, "Splash"), on(12, "Main"), off(13, "Splash"), off(50, "Main"))
        assertEquals(40, seconds(events))
    }

    @Test
    fun splash_to_main_still_open_counts_to_now() {
        val events = listOf(on(10, "Splash"), on(12, "Main"), off(13, "Splash"))
        assertEquals(35, seconds(events, now = 45))
    }

    @Test
    fun a_visit_already_open_when_the_window_starts_counts_from_the_window() {
        assertEquals(30, seconds(listOf(on(5), off(50)), since = 20))
    }

    @Test
    fun time_before_the_window_never_counts() {
        assertEquals(0, seconds(listOf(on(5), off(15)), since = 20))
    }

    @Test
    fun the_screen_going_off_ends_the_visit() {
        assertEquals(20, seconds(listOf(on(10), dark(30), off(300))))
    }

    @Test
    fun coming_back_after_the_screen_was_off_counts_again() {
        assertEquals(30, seconds(listOf(on(10), dark(30), on(100), off(110))))
    }

    @Test
    fun several_visits_add_up() {
        assertEquals(25, seconds(listOf(on(10), off(20), on(30), off(45))))
    }

    @Test
    fun other_apps_do_not_count() {
        assertEquals(10, seconds(listOf(on(10, pkg = other), off(90, pkg = other), on(100), off(110))))
    }

    @Test
    fun a_pause_with_no_open_before_it_counts_nothing() {
        // A lone pause from a visit that started long before anything was read.
        assertEquals(0, seconds(listOf(off(40))))
    }

    @Test
    fun events_arriving_out_of_order_are_sorted_first() {
        assertEquals(30, seconds(listOf(off(40), on(10))))
    }

    @Test
    fun a_window_that_has_not_started_is_zero() {
        assertEquals(0, seconds(listOf(on(10), off(40)), since = 50, now = 40))
    }

    /** Days as blocks of 100 seconds, so a test can say which day a sitting started on. */
    private fun days(events: List<Event>) = UsageSessions.daysUsed(events, app, 0L, 1_000_000L, dayOf = { it / 100_000L }, minMs = 15_000L)

    @Test
    fun days_are_counted_from_the_sittings_that_started_on_them() {
        // A sitting on day 0 and one on day 3; the days between had nothing.
        assertEquals(2, days(listOf(on(10), off(60), on(310), off(350))))
    }

    @Test
    fun a_glance_does_not_make_a_day() {
        // Ten seconds on day 2 is under the fifteen a sitting needs.
        assertEquals(1, days(listOf(on(10), off(60), on(210), off(220))))
    }

    @Test
    fun several_sittings_on_one_day_are_one_day() {
        assertEquals(1, days(listOf(on(10), off(40), on(50), off(90))))
    }

    @Test
    fun the_first_use_is_the_first_sitting_long_enough_to_count_a_day() {
        val events = listOf(on(10), off(15), on(100), off(130), on(200), off(260))
        assertEquals(100_000L, UsageSessions.firstUse(events, app, 0L, 1_000_000L))
        assertEquals(null, UsageSessions.firstUse(listOf(on(10), off(15)), app, 0L, 1_000_000L))
    }

    private val browser = "com.android.chrome"

    private fun withBrowser(
        events: List<Event>,
        now: Int = 1000,
    ) = UsageSessions.foregroundMs(events, app, 0, now * 1000L, setOf(browser)) / 1000

    @Test
    fun a_browser_the_app_hands_over_to_counts_as_the_app() {
        // A web app: its own screen for a moment, then the browser's Custom Tab in front.
        val events = listOf(on(10), off(11), on(12, "CustomTab", browser), off(40, "CustomTab", browser))
        assertEquals(30, withBrowser(events))
    }

    @Test
    fun a_browser_resumed_before_the_app_pauses_counts_too() {
        val events = listOf(on(10), on(11, "CustomTab", browser), off(11), off(40, "CustomTab", browser))
        assertEquals(30, withBrowser(events))
    }

    @Test
    fun a_browser_opened_long_after_the_app_counts_nothing() {
        val events = listOf(on(10), off(20), on(60, "Main", browser), off(90, "Main", browser))
        assertEquals(10, withBrowser(events))
    }

    @Test
    fun a_browser_reached_through_another_app_counts_nothing() {
        val events = listOf(on(10), off(20), on(20, "Home", other), off(21, "Home", other), on(21, "Main", browser))
        assertEquals(10, withBrowser(events, now = 60))
    }

    @Test
    fun without_the_browser_list_a_hand_over_ends_the_visit() {
        val events = listOf(on(10), off(11), on(12, "CustomTab", browser), off(40, "CustomTab", browser))
        assertEquals(1, seconds(events))
    }

    @Test
    fun in_front_is_true_only_while_the_app_or_its_browser_is_on_screen() {
        val now = 50_000L
        val front = { events: List<Event> -> UsageSessions.inFront(events, app, 0, now, setOf(browser)) }
        assertEquals(true, front(listOf(on(10))))
        assertEquals(true, front(listOf(on(10), off(11), on(12, "CustomTab", browser))))
        assertEquals(false, front(listOf(on(10), off(30), on(30, "Main", "com.eazyverse.testtrack"))))
        assertEquals(false, front(listOf(on(10), off(30))))
        assertEquals(false, front(listOf(on(10), dark(20))))
    }

    @Test
    fun a_permission_prompt_opened_from_the_app_keeps_its_time_running() {
        val prompt = "com.google.android.permissioncontroller"
        val events = listOf(on(10), off(20), on(21, "Grant", prompt), off(25, "Grant", prompt), on(25), off(40))
        val helpers = setOf(browser, prompt)
        assertEquals(30, UsageSessions.foregroundMs(events, app, 0, 1_000_000L, helpers) / 1000)
        val front = { list: List<Event> -> UsageSessions.inFront(list, app, 0, 50_000L, helpers) }
        assertEquals(true, front(events.take(3)))
        assertEquals(true, front(events.take(5)))
    }
}
