package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.net.CrewList
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A volunteer reports an app only when the server says they may; a member always does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2000dp-port-mdpi", application = Application::class)
class CrewVolunteerReportTest {
    private val words = EnglishWords()
    @get:Rule
    val compose = createComposeRule()

    private val json = Json { ignoreUnknownKeys = true }

    private fun seat(
        id: String,
        reported: Boolean = false,
    ) = "{\"id\":\"$id\",\"crew_id\":\"c1\",\"app_name\":\"App $id\",\"package_name\":\"com.example.$id\"," +
        "\"owner_name\":\"Owner $id\",\"state\":\"confirmed\",\"mine\":false,\"reported\":$reported," +
        "\"first_night\":1,\"created_at\":\"2026-11-01T00:00:00+00:00\"}"

    private fun crewJson(
        extra: String,
        reported: Boolean,
    ) = "{\"id\":\"c1\",\"number\":58,\"name\":\"Crew 58\",\"state\":\"full\",\"filled\":15,\"taken\":15," +
        "\"seats\":15,\"day\":6,\"created_at\":\"2026-11-01T00:00:00+00:00\"," +
        "\"members\":[${seat("a")},${seat("gone", reported)}]$extra}"

    private fun volunteering(
        canReport: Boolean?,
        reported: Boolean = false,
    ): Crew {
        val field = if (canReport == null) "" else ",\"can_report\":$canReport"
        val spot = ",\"volunteer\":{\"id\":\"v1\",\"state\":\"active\",\"day\":6,\"first_night\":5}"
        return json
            .decodeFromString<CrewList>("{\"volunteering\":[${crewJson(spot + field, reported)}]}")
            .volunteering
            .single()
            .toVolunteerCrew()
    }

    private fun member(extra: String = ""): Crew =
        json
            .decodeFromString<CrewList>("{\"mine\":[${crewJson(extra, false)}]}")
            .mine
            .single()
            .toCrew()

    /** Only app "a" is on this phone. */
    private val onlyA = CrewActions({}, {}, {}, {}, {}, {}, isInstalled = { it == "com.example.a" })

    private fun copy(pkg: String) = HereCopy(pkg == "com.example.a")

    private fun show(
        crew: Crew,
        actions: CrewActions = onlyA,
    ) = compose.setContent { TestTrackTheme { CrewRunPhase(crew, actions) } }

    private fun reportButtons(count: Int) = compose.onAllNodesWithText("Report").assertCountEquals(count)

    private fun says(words: String) = compose.onNodeWithText(words, substring = true).assertExists()

    @Test
    fun `an answer without the field, or with false, leaves a volunteer unable to report`() {
        val older = json.decodeFromString<CrewList>("{\"mine\":[${crewJson("", false)}]}")
        assertNull(older.mine[0].canReport)
        assertFalse(volunteering(null).canReport)
        assertFalse(volunteering(false).canReport)
        assertTrue(volunteering(true).canReport)
    }

    @Test
    fun `a member can report whatever the field says`() {
        assertTrue(member().canReport)
        assertTrue(member(",\"can_report\":false").canReport)
    }

    @Test
    fun `an app a volunteer reported tonight stops locking Open all and is not left tonight`() {
        val before = volunteering(true)
        assertEquals(listOf("gone"), openAllBlockers(before, ::copy).map { it.id })
        assertTrue(openAllIn(before, ::copy).isEmpty())
        assertEquals(2, before.owed)

        val after = volunteering(true, reported = true)
        assertTrue(openAllBlockers(after, ::copy).isEmpty())
        assertEquals(listOf("a"), openAllIn(after, ::copy).map { it.id })
        assertEquals(listOf("a"), openAllRoundOf(listOf(after), ::copy).map { it.id })
        assertEquals(1, after.owed)
        assertEquals(listOf("a"), tonightIn(listOf(after)).map { it.id })
    }

    @Test
    fun `a volunteer who may report sees Report and the line that offers it`() {
        show(volunteering(true))
        reportButtons(2)
        says("Can't install it? Report it.")
    }

    @Test
    fun `a volunteer who may not report sees today's page`() {
        show(volunteering(null))
        reportButtons(0)
        says("Other apps still open one at a time.")
        compose.onNodeWithText("Play feedback", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a reported app can be withdrawn and is left out of the volunteer's count`() {
        // Both apps on the phone: a reported one that is not here offers Install first, as for a member.
        show(volunteering(true, reported = true), CrewActions({}, {}, {}, {}, {}, {}))
        compose.onNodeWithText("Withdraw").assertExists()
        says("1 left tonight")
        says("Finish all 1 by midnight")
    }

    @Test
    fun `without can_report a reported app offers no Withdraw`() {
        val app = volunteering(false, reported = true).apps.single { it.id == "gone" }
        val seat = CrewSeat(app.id, app.label, app.owner, app.packageName)
        val here = CrewActions({}, {}, {}, {}, {}, {})
        assertNull(crewRunAppState(app, seat, CrewRunAppKind.REQUIRED, here, canReport = false).action)
        assertEquals("Withdraw", crewRunAppState(app, seat, CrewRunAppKind.REQUIRED, here).action)
    }

    private fun sheet(
        canReport: Boolean = true,
        volunteer: Boolean = false,
        reported: Boolean = false,
    ) {
        val seat = CrewSeat("a", "App a", "Owner a", "com.example.a", reported = reported)
        compose.setContent {
            TestTrackTheme {
                CrewRowSheet(RowSheet(seat, SheetKind.TONIGHT), "Crew 58", onlyA, canReport = canReport, volunteer = volunteer) {}
            }
        }
    }

    @Test
    fun `the row sheet offers Report when allowed`() {
        sheet(canReport = true)
        compose.onNodeWithText("Report a problem").assertExists()
    }

    @Test
    fun `the row sheet offers no Report when not allowed`() {
        sheet(canReport = false)
        compose.onNodeWithText("Sign-in for testers").assertExists()
        compose.onNodeWithText("Report a problem").assertDoesNotExist()
    }

    @Test
    fun `the row sheet tells a volunteer a report lets off this app`() {
        sheet(volunteer = true)
        says("It won't open or the sign-in fails. You don't have to open it tonight.")
        compose.onNodeWithText("against you", substring = true).assertDoesNotExist()
    }

    @Test
    fun `the row sheet says the same to a volunteer who has reported`() {
        sheet(volunteer = true, reported = true)
        says("Its owner has what you wrote. You don't have to open it tonight.")
    }

    @Test
    fun `the row sheet keeps a member's words`() {
        sheet()
        says("It won't open or the sign-in fails. Tonight stops counting against you.")
    }

    @Test
    fun `the row sheet keeps a member's words after a report`() {
        sheet(reported = true)
        says("Its owner has what you wrote. Tonight doesn't count against you.")
    }

    private fun dialog(volunteer: Boolean) {
        val seat = CrewSeat("a", "App a", "Owner a", "com.example.a")
        compose.setContent {
            TestTrackTheme {
                CrewReportDialog(seat, onReport = {}, onDismiss = {}, running = true, volunteer = volunteer)
            }
        }
    }

    @Test
    fun `a volunteer is told what more than three reports cost`() {
        dialog(volunteer = true)
        says(
            "Owner sees what you write, not your name. You don't have to open it tonight, " +
                "but open at least one app or you're out. Reporting more than 3 apps in one night pays no tix.",
        )
        compose.onNodeWithText("count against you", substring = true).assertDoesNotExist()
    }

    @Test
    fun `a member never sees the volunteer's note`() {
        dialog(volunteer = false)
        says("Owner sees what you write, not your name. If you can't open it, tonight won't count against you.")
        compose.onNodeWithText("pays no tix", substring = true).assertDoesNotExist()
    }
}
