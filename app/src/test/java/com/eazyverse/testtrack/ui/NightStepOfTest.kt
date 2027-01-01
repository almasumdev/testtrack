package com.eazyverse.testtrack.ui

import android.app.Application
import android.net.Uri
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.AskLook
import com.eazyverse.testtrack.domain.NightMain
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.FeedbackStop
import com.eazyverse.testtrack.viewmodel.FeedbackUpload
import com.eazyverse.testtrack.viewmodel.UploadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Tonight's step read from real crews and a phone, and what the app's own tile and sheet then offer. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2000dp-port-mdpi", application = Application::class)
class NightStepOfTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private val did = mutableListOf<String>()

    private fun app(
        id: String,
        day: Int,
        due: Int = 7,
    ) = CrewApp(id, "App $id", "com.example.$id", "Owner", day = day, feedbackDueDay = due, feedbackLate = due in 1..<day)

    private fun crew(
        day: Int,
        vararg ids: String,
        id: String = "c1",
        due: Int = 7,
        edit: CrewApp.() -> CrewApp = { this },
    ): Crew {
        val apps = ids.map { app(it, day, due).edit() }
        val seats = apps.map { CrewSeat(it.id, it.label, it.owner, it.packageName) }
        return Crew(id, "Crew $id", CrewPhase.RUN, apps = apps, strip = apps, seats = seats, day = day)
    }

    private fun actions(
        missing: Set<String> = emptySet(),
        sideloaded: Set<String> = emptySet(),
        uploads: Map<String, UploadState> = emptyMap(),
        sending: Set<String> = emptySet(),
        stuck: String? = null,
    ): CrewActions {
        fun id(pkg: String) = pkg.removePrefix("com.example.")
        return CrewActions(
            onOpen = { did += "open ${it.id}" },
            onOpenAll = { did += "all" },
            onInstall = { did += "install ${it.id}" },
            onReport = {},
            onLeave = {},
            onTakeSeat = {},
            isInstalled = { id(it) !in missing },
            sideloaded = { id(it) in sideloaded },
            localVersion = { 1L },
            sendingPicture = { it.id in sending },
            picturesStuck = stuck,
            feedbackUpload = { id -> uploads[id]?.let { FeedbackUpload(Uri.EMPTY, id, it, null, id) } },
            onFeedback = { did += "write ${it.id}" },
            onRetryFeedback = { did += "retry ${it.id}" },
            feedbackStops = { crew ->
                crew.strip
                    .filter { !it.feedbackSent && !it.reported && id(it.packageName) !in missing + sideloaded }
                    .filter { uploads[it.id].let { up -> up == null || up == UploadState.FAILED } }
                    .map { FeedbackStop(it.id, crew.id, it.label, it.packageName, null) }
            },
            onFeedbackRun = { stops -> did += "run ${stops.joinToString(" ") { it.seatId + if (it.noBox) " no box" else "" }}" },
        )
    }

    @Test
    fun `the Run tab and the crew's page decide the same for one crew`() {
        listOf(3, 6, 7, 8).forEach { day ->
            val crew = crew(day, "a", "b")
            assertEquals(nightOf(listOf(crew), actions()).step, nightOf(listOf(crew.tonight), actions()).step)
        }
    }

    @Test
    fun `night 7 runs the tests, night 8 writes the feedback, and a sent one runs again`() {
        assertEquals(NightMain.RUN, nightOf(listOf(crew(7, "a", "b")), actions()).step.main)
        val eighth = nightOf(listOf(crew(8, "a", "b")), actions())
        assertEquals(NightMain.FEEDBACK, eighth.step.main)
        assertEquals(listOf("a", "b"), eighth.stops.map { it.seatId })
        val going = nightOf(listOf(crew(8, "a", "b")), actions(uploads = mapOf("a" to UploadState.SENT, "b" to UploadState.SENDING)))
        assertEquals(NightMain.SENDING_FEEDBACK, going.step.main)
        assertEquals(2, going.step.ids.size)
        val back = nightOf(listOf(crew(8, "a", "b") { copy(feedbackSent = true, feedbackLate = false) }), actions())
        assertEquals(NightMain.RUN, back.step.main)
        assertNull(back.step.ask)
    }

    @Test
    fun `a feedback picture that did not go is asked for again`() {
        val night = nightOf(listOf(crew(8, "a")), actions(uploads = mapOf("a" to UploadState.FAILED)))
        assertEquals(NightMain.FEEDBACK, night.step.main)
        assertEquals(1, night.step.ask!!.count)
    }

    @Test
    fun `missing, not from Play, old and unsent apps each name their step`() {
        fun main(
            crew: Crew,
            actions: CrewActions,
        ) = nightOf(listOf(crew), actions).step.main
        assertEquals(NightMain.INSTALL, main(crew(3, "a", "b"), actions(missing = setOf("b"))))
        assertEquals(NightMain.PLAY_COPY, main(crew(3, "a"), actions(sideloaded = setOf("a"))))
        assertEquals(NightMain.UPDATE, main(crew(3, "a") { copy(versionCode = 2, updateRequired = true) }, actions()))
        assertEquals(NightMain.PICTURES, main(crew(3, "a") { copy(pictureDue = true) }, actions()))
        assertEquals(NightMain.SENDING, main(crew(3, "a") { copy(feedbackSent = true) }, actions(sending = setOf("a"))))
        assertEquals(NightMain.SEND_AGAIN, main(crew(3, "a"), actions(sending = setOf("a"), stuck = "Offline")))
    }

    @Test
    fun `what runs is exactly what the round opens`() {
        val crews =
            listOf(
                crew(8, "late", "ready") { if (id == "ready") copy(feedbackSent = true, feedbackLate = false) else this },
                crew(3, "gone", "held", id = "c2"),
                crew(3, "b", "done", "picture", id = "c3") { copy(done = id == "done", pictureDue = id == "picture") },
            )
        val phone = actions(missing = setOf("gone"))
        val step = nightOf(crews, phone).step
        assertEquals(listOf("ready", "b", "picture"), step.ids)
        assertEquals(openAllRoundOf(crews, { phone.copyOf(it) }).map { it.id }, step.ids)
    }

    @Test
    fun `two crews ask together, the one due first at the front`() {
        val night = nightOf(listOf(crew(2, "far1", "far2"), crew(8, "near1", "near2", id = "c2")), actions())
        assertEquals(listOf("near1", "near2", "far1", "far2"), night.stops.map { it.seatId })
        assertEquals(4, night.step.ask!!.count)
        assertEquals(AskLook.LATE, night.step.ask!!.look)
        assertEquals("Crew c2", night.askCrew)
        assertEquals(NightMain.RUN, night.step.main)
    }

    @Test
    fun `a volunteer, a finished run and an app taken out are never asked`() {
        val volunteer = crew(8, "a", due = 0).copy(volunteer = CrewVolunteer("v"))
        assertNull(nightOf(listOf(volunteer), actions()).step.ask)
        assertNull(nightOf(listOf(crew(15, "a")), actions()).step.ask)
        val mine = CrewSeat("me", "Mine", "You", mine = true, state = SeatState.REMOVED)
        val out = crew(8, "a").run { copy(seats = seats + mine) }
        assertNull(nightOf(listOf(out), actions()).step.ask)
    }

    // ------------------------------------------------------------------ the tile and the sheet

    private fun tile(
        app: CrewApp,
        actions: CrewActions,
    ) = crewRunAppState(app, CrewSeat(app.id, app.label, app.owner, app.packageName), CrewRunAppKind.REQUIRED, actions)

    @Test
    fun `a late tile says where its feedback is`() {
        val late = app("a", 8)
        val going = tile(late, actions(uploads = mapOf("a" to UploadState.SENDING)))
        assertEquals("Sending your feedback", going.text)
        assertNull(going.action)
        val failed = tile(late, actions(uploads = mapOf("a" to UploadState.FAILED)))
        assertEquals("Retry", failed.action)
        assertEquals("It is saved on this phone.", failed.note)
        assertEquals("Install", tile(late, actions(missing = setOf("a"))).action)
    }

    private fun sheet(
        app: CrewApp,
        actions: CrewActions = actions(),
        volunteer: Boolean = false,
    ) = compose.setContent {
        TestTrackTheme {
            val seat = CrewSeat(app.id, app.label, app.owner, app.packageName)
            CrewRowSheet(RowSheet(seat, SheetKind.TONIGHT, app), "Crew 64", actions, volunteer = volunteer, crewId = "c1") {}
        }
    }

    @Test
    fun `the sheet of a late app writes feedback and never opens it`() {
        sheet(app("a", 8))
        compose.onNodeWithText("Open App a").assertDoesNotExist()
        compose.onNode(hasText("Write feedback") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf("write a"), did)
    }

    @Test
    fun `no feedback box starts the same run with that said`() {
        sheet(app("a", 3))
        compose.onNodeWithText("Open App a").assertExists()
        compose.onNode(hasText("No feedback box on Play") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf("run a no box"), did)
    }

    @Test
    fun `no box is not offered once it is sent, on its way, for a volunteer or with no app here`() {
        assertTrue(feedbackGoing(app("a", 8), actions(uploads = mapOf("a" to UploadState.SENDING))))
        sheet(app("a", 8), actions(uploads = mapOf("a" to UploadState.SENDING)))
        compose.onNodeWithText("No feedback box on Play").assertDoesNotExist()
        compose.onNodeWithText("Sending your feedback").assertIsNotEnabled()
    }

    @Test
    fun `no box is a member's`() {
        sheet(app("a", 3, due = 0), volunteer = true)
        compose.onNodeWithText("No feedback box on Play").assertDoesNotExist()
    }

    @Test
    fun `no box waits for the install`() {
        sheet(app("a", 8), actions(missing = setOf("a")))
        compose.onNodeWithText("No feedback box on Play").assertDoesNotExist()
        compose.onNodeWithText("Write feedback").assertDoesNotExist()
    }
}
