package com.eazyverse.testtrack.ui

import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Test

class CrewRunAppEntriesTest {
    private val ready = CrewApp("ready", "Ready", "demo.ready", "Tester")
    private val done = ready.copy(id = "done", done = true)
    private val optional = ready.copy(id = "optional")
    private val left = ready.copy(id = "left", packageName = "demo.left")

    @Test
    fun what_still_needs_opening_comes_before_what_is_done() {
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(done, ready))
        assertEquals(listOf("ready", "done"), crewRunAppEntries(crew) { true }.map { it.app.id })
    }

    @Test
    fun each_seat_appears_once_and_retains_its_obligation() {
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(ready, done), optional = listOf(ready, optional), left = listOf(left))
        val entries = crewRunAppEntries(crew) { true }
        assertEquals(listOf("ready", "optional", "done", "left"), entries.map { it.app.id })
        assertEquals(
            listOf(CrewRunAppKind.REQUIRED, CrewRunAppKind.OPTIONAL, CrewRunAppKind.REQUIRED, CrewRunAppKind.LEFT),
            entries.map {
                it.kind
            },
        )
    }

    @Test
    fun an_uninstalled_app_that_left_disappears_but_a_required_app_stays() {
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(ready), left = listOf(left))
        assertEquals(listOf("ready"), crewRunAppEntries(crew) { false }.map { it.app.id })
    }

    @Test
    fun leaving_an_uninstall_prompt_keeps_the_row_until_the_package_is_removed() {
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(ready), left = listOf(left))
        val installed = mutableSetOf(left.packageName)

        fun visibleIds() = crewRunAppEntries(crew) { it in installed }.map { it.app.id }

        assertEquals(listOf("ready", "left"), visibleIds())
        // Returning from a cancelled Android prompt leaves installation unchanged.
        assertEquals(listOf("ready", "left"), visibleIds())
        installed.remove(left.packageName)
        assertEquals(listOf("ready"), visibleIds())
    }

    private fun shown(
        kept: KeptOrder,
        crew: Crew,
    ) = crewRunAppEntries(crew) { true }.inOrder(runOrder(kept, crew)) { it.app.id }.map { it.app.id }

    @Test
    fun completed_apps_keep_their_place_in_the_same_list() {
        val second = ready.copy(id = "second")
        val kept = KeptOrder()
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(done, ready, second), day = 3)
        assertEquals(listOf("ready", "second", "done"), shown(kept, crew))
        // Opened while the page is up: it stays where it was.
        val opened = crew.copy(apps = listOf(done, ready.copy(done = true), second))
        assertEquals(listOf("ready", "second", "done"), shown(kept, opened))
        // The same page brought back after Android dropped the app.
        val saved = with(KeptOrder.Saver) { SaverScope { true }.save(kept) }
        assertEquals(listOf("ready", "second", "done"), shown(requireNotNull(KeptOrder.Saver.restore(requireNotNull(saved))), opened))
        // The page entered anew.
        assertEquals(listOf("second", "done", "ready"), shown(KeptOrder(), opened))
    }

    @Test
    fun a_new_night_or_an_app_that_joins_or_leaves_sorts_the_list_again() {
        val second = ready.copy(id = "second")
        val kept = KeptOrder()
        val crew = Crew("c", "Crew", CrewPhase.RUN, apps = listOf(ready, second), day = 3)
        shown(kept, crew)
        val opened = crew.copy(apps = listOf(ready.copy(done = true), second))
        assertEquals(listOf("ready", "second"), shown(kept, opened))
        assertEquals(listOf("second", "ready"), shown(kept, opened.copy(day = 4)))
        assertEquals(listOf("second", "optional", "ready"), shown(kept, opened.copy(day = 4, optional = listOf(optional))))
        val gone = opened.copy(day = 4, apps = listOf(second), left = listOf(ready))
        assertEquals(listOf("second", "ready"), shown(kept, gone))
    }
}
