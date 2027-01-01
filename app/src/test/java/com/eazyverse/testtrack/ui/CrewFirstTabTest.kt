package com.eazyverse.testtrack.ui

import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.net.CrewList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Crews opens on Open once an app open, and slides to Run only when tonight has an app owed in a running crew. */
class CrewFirstTabTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun seat(
        id: String,
        mine: Boolean = false,
        extra: String = "",
    ) = "{\"id\":\"$id\",\"crew_id\":\"c\",\"app_name\":\"App $id\",\"package_name\":\"com.example.$id\"," +
        "\"owner_name\":\"Owner $id\",\"state\":\"confirmed\",\"mine\":$mine," +
        "\"created_at\":\"2026-11-01T00:00:00+00:00\"$extra}"

    private fun crew(
        id: String,
        state: String,
        day: Int = 0,
        extra: String = "",
        members: List<String> = emptyList(),
    ) = "{\"id\":\"$id\",\"number\":1,\"name\":\"Crew $id\",\"state\":\"$state\",\"filled\":15,\"taken\":15," +
        "\"seats\":15,\"day\":$day,\"created_at\":\"2026-11-01T00:00:00+00:00\",\"members\":[${members.joinToString(",")}]$extra}"

    private fun slides(list: String) = slidesToRun(crewsOf(json.decodeFromString<CrewList>(list)))

    @Test
    fun `no crews stays on Open`() {
        assertFalse(slides("{}"))
    }

    @Test
    fun `a running crew with an app owed tonight slides to Run`() {
        val running = crew("c", "full", day = 3, members = listOf(seat("me", mine = true), seat("a")))
        assertTrue(slides("{\"mine\":[${crew("a", "done", day = 14)},${crew("b", "filling")},$running]}"))
    }

    @Test
    fun `a running crew with tonight done stays on Open`() {
        val done = crew("c", "full", day = 3, members = listOf(seat("me", mine = true), seat("a", extra = ",\"opened_today\":true")))
        assertFalse(slides("{\"mine\":[$done]}"))
    }

    @Test
    fun `a crew filling or finished stays on Open`() {
        assertFalse(slides("{\"mine\":[${crew("a", "done", day = 14)},${crew("b", "filling")}]}"))
        assertFalse(slides("{\"mine\":[${crew("a", "done", day = 14)}]}"))
    }

    @Test
    fun `a volunteer crew with an app owed tonight slides to Run`() {
        val spot = ",\"volunteer\":{\"id\":\"s1\",\"state\":\"active\",\"first_night\":2}"
        val going = crew("v", "full", day = 3, extra = spot, members = listOf(seat("a")))
        assertTrue(slides("{\"mine\":[${crew("a", "done", day = 14)}],\"volunteering\":[$going]}"))
    }

    @Test
    fun `a volunteer before their first night owes nothing yet and stays on Open`() {
        val spot = ",\"first_night\":5,\"volunteer\":{\"id\":\"s1\",\"state\":\"active\",\"first_night\":5}"
        val waiting = crew("v", "full", day = 2, extra = spot, members = listOf(seat("a")))
        assertFalse(slides("{\"volunteering\":[$waiting]}"))
    }

    @Test
    fun `a volunteer spot the reader left does not slide to Run`() {
        val left = crew("v", "full", day = 6, extra = ",\"volunteer\":{\"id\":\"s1\",\"state\":\"left\"}", members = listOf(seat("a")))
        assertFalse(slides("{\"volunteering\":[$left]}"))
    }

    private fun owed() =
        crewsOf(
            json.decodeFromString<CrewList>(
                "{\"mine\":[${crew("c", "full", day = 3, members = listOf(seat("me", mine = true), seat("a")))}]}",
            ),
        )

    private fun withScope(block: (CoroutineScope) -> Unit) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            block(scope)
        } finally {
            scope.cancel()
        }
    }

    private fun withTabs(block: (CrewTabState) -> Unit) =
        withScope { scope -> block(CrewTabState(scope).also { it.arrive("visit", appOpen = 1) }) }

    /** Off the tab and in again, as a new visit of the app open numbered [appOpen]. */
    private fun CrewTabState.visitAgain(
        visit: String,
        appOpen: Int = 1,
    ) {
        leave()
        arrive(visit, appOpen)
    }

    @Test
    fun `kept crews that owe tonight slide to Run before the server answers`() =
        withTabs { tabs ->
            tabs.seeded(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.RUN, tabs.tab)
        }

    @Test
    fun `kept crews that owe nothing leave the slide to the fresh answer`() =
        withTabs { tabs ->
            tabs.seeded(emptyList())
            assertEquals(CrewPhase.OPEN, tabs.tab)
            tabs.answered(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.RUN, tabs.tab)
        }

    @Test
    fun `a second visit of the same open keeps Record and does not slide`() =
        withTabs { tabs ->
            tabs.show(CrewPhase.RECORD)
            tabs.visitAgain("second")
            assertEquals(CrewPhase.RECORD, tabs.tab)
            assertFalse(tabs.byHand)
            tabs.seeded(owed())
            tabs.answered(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.RECORD, tabs.tab)
        }

    @Test
    fun `a slide left before it came is not tried again`() =
        withTabs { tabs ->
            tabs.answered(owed())
            tabs.visitAgain("second")
            tabs.answered(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.OPEN, tabs.tab)
        }

    @Test
    fun `a new app open starts on Open again and slides`() =
        withTabs { tabs ->
            tabs.show(CrewPhase.RECORD)
            tabs.visitAgain("second", appOpen = 2)
            assertEquals(CrewPhase.OPEN, tabs.tab)
            tabs.answered(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.RUN, tabs.tab)
        }

    @Test
    fun `a new app open while the tab is on screen leaves it until the next visit`() =
        withTabs { tabs ->
            tabs.show(CrewPhase.RECORD)
            // The same visit drawn again, as after a rotation.
            tabs.arrive("visit", appOpen = 2)
            assertEquals(CrewPhase.RECORD, tabs.tab)
            tabs.visitAgain("second", appOpen = 2)
            assertEquals(CrewPhase.OPEN, tabs.tab)
        }

    @Test
    fun `a tab asked for on the first visit uses the choice up`() =
        withScope { scope ->
            val tabs = CrewTabState(scope)
            tabs.show(CrewPhase.LOBBY)
            tabs.arrive("visit", appOpen = 1)
            tabs.answered(owed())
            Thread.sleep(900)
            assertEquals(CrewPhase.LOBBY, tabs.tab)
            tabs.show(CrewPhase.RECORD)
            tabs.visitAgain("second")
            assertEquals(CrewPhase.RECORD, tabs.tab)
        }

    @Test
    fun `a process restore within the same open keeps the tab`() =
        withScope { scope ->
            val saved = SavedStateHandle()
            CrewTabState(scope, saved).apply {
                arrive("visit", appOpen = 1)
                show(CrewPhase.RECORD)
            }
            val restored = CrewTabState(scope, saved)
            assertTrue(restored.known)
            restored.arrive("visit", appOpen = 1)
            assertEquals(CrewPhase.RECORD, restored.tab)
            restored.visitAgain("second")
            assertEquals(CrewPhase.RECORD, restored.tab)
        }
}
