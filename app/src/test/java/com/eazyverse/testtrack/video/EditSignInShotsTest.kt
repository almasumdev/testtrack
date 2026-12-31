package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppCrewStatus
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppPage
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewMember
import com.eazyverse.testtrack.ui.CrewPage
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.RequestCheck
import com.eazyverse.testtrack.ui.RequestNoteSheet
import com.eazyverse.testtrack.ui.SeatSignInSheet
import com.eazyverse.testtrack.ui.SeatState
import com.eazyverse.testtrack.ui.signInNotes
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.RequestNoteViewModel
import com.eazyverse.testtrack.viewmodel.SeatSignInEdit
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The owner's Test sign-in on the crew's page and on the app's own, and the sheet it opens, with
 * sample data. Written to the folder in UI_SHOTS_OUT; skipped without it. See [GroupMoveShotsTest].
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class EditSignInShotsTest {
    private val words = EnglishWords()

    /** The language of a picture whose name ends in it, such as cardRussian; null for English. */
    private var language: String? = null

    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) {
                val name = description.methodName
                language =
                    when {
                        name.endsWith("Russian") -> "ru"
                        name.endsWith("Arabic") -> "ar"
                        else -> null
                    }
                language?.let { RuntimeEnvironment.setQualifiers("+$it-w360dp-h800dp") }
                if (name.endsWith("BigText") || language != null) RuntimeEnvironment.setFontScale(1.3f)
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        if (language != null) Words.source = AppWords(compose.activity)
        ApiSession.load(compose.activity)
    }

    private val names = listOf("Sofia", "Kenji", "Nadia", "Daniel", "Zara", "Lucas", "Grace", "Emma", "Arjun", "Hana", "Tom", "Priya")

    private fun crew(
        notes: String,
        phase: CrewPhase,
        left: Int = 2,
    ): Crew {
        val mine =
            CrewSeat(
                "mine",
                "Daily Tasks",
                "Sam",
                "com.example.dailytasks",
                ICON,
                notes = notes,
                mine = true,
                downsLeft = 2,
                signInChangesLeft = left,
            )
        val others = names.mapIndexed { i, name -> CrewSeat("s$i", "Sample App ${i + 1}", name, "com.example.sample$i") }
        val apps = others.map { CrewApp(it.id, it.appName, it.packageName, it.owner, "Crew 63", day = 6, done = true) }
        return Crew(
            id = "crew-63",
            name = "Crew 63",
            phase = phase,
            filling = phase == CrewPhase.LOBBY,
            taken = 13,
            filled = 13,
            seats = others + mine,
            members = names.mapIndexed { i, name -> CrewMember("s$i", name, "Sample App ${i + 1}", day = 6, openedMineToday = i < 8) },
            apps = if (phase == CrewPhase.RUN) apps else emptyList(),
            day = if (phase == CrewPhase.RUN) 6 else 0,
        )
    }

    private val signIn = signInNotes("test@example.com", "tasks-demo-1", "Tap Skip on the phone number screen.")
    private val running = crew(signIn, CrewPhase.RUN)

    @Test fun crewPage() = onCrewPage("01-crew-page", open = false)

    @Test fun editSheet() = onCrewPage("02-edit-sheet")

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun editSheetBigText() = onSheet("03-small-big-text", error = "You can change the test sign-in 3 times a day. Try again tomorrow.")

    @Test fun editSheetDark() = onCrewPage("04-dark", dark = true)

    /** Changed three times already today. */
    @Test fun noneLeft() = onCrewPage("08-none-left", crew = crew(signIn, CrewPhase.RUN, left = 0), open = false)

    @Test fun addSheet() = onSheet("09-add-sheet", crew = crew("", CrewPhase.RUN))

    @Test fun cardRussian() = onCrewPage("10-russian-card", open = false)

    @Test fun sheetRussian() = onSheet("11-russian-sheet")

    @Test fun cardArabic() = onCrewPage("12-arabic-card", open = false)

    @Test fun sheetArabic() = onSheet("13-arabic-sheet")

    @Test fun crewPageDark() = onCrewPage("15-dark-card", dark = true, open = false)

    @Test fun requestPage() = onRequestPage("06-request-page", open = false)

    @Test fun requestSheet() = onRequestPage("07-request-sheet")

    @Test fun requestEmpty() = onRequestPage("14-request-empty", open = false, ask = "")

    @Test fun requestPageDark() = onRequestPage("16-dark-request", open = false, dark = true)

    /** What the crew sees after a tap on the notification of a change. */
    @Test fun tappedNote() = onCrewPage("17-tapped-note", crew = theirs(), open = false, openSeat = "s2")

    private fun theirs() =
        running.copy(
            seats = running.seats.map { if (it.id == "s2") it.copy(notes = signIn, state = SeatState.CONFIRMED) else it },
            apps = running.apps.map { if (it.id == "s2") it.copy(done = false) else it },
        )

    /** My apps, for an app put in without a sign-in. */
    @Test fun appPage() {
        val crews = CrewViewModel().apply { preview(listOf(crew("", CrewPhase.LOBBY)), tab = CrewPhase.LOBBY) }
        val app =
            AppEntry(
                "dailytasks",
                "com.example.dailytasks",
                "Daily Tasks",
                ICON,
                verifiedBy = "play",
                crew = AppCrewStatus(state = "waiting", crewId = "crew-63", crewName = "Crew 63"),
            )
        val apps =
            AppsViewModel().apply {
                setState("apps", listOf(app))
                setState("loading", false)
            }
        show(dark = false) {
            AppPage(apps, app.id, {}, {}, {}, {}, crews = crews, requests = emptyList(), requestsLoading = false)
        }
        capture("05-my-apps")
    }

    private fun onCrewPage(
        name: String,
        dark: Boolean = false,
        crew: Crew = running,
        /** Edit is tapped, as the owner would. */
        open: Boolean = true,
        openSeat: String? = null,
    ) {
        val installed = setOf("com.example.dailytasks", "com.example.sample2")
        val vm = CrewViewModel().apply { preview(listOf(crew), tab = CrewPhase.RUN, installed = installed) }
        val frame = show(dark) { CrewPage(vm = vm, id = crew.id, onBack = {}, onSignIn = {}, openSeat = openSeat) }
        if (openSeat == null) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(tr(R.string.seat_signin_edit_title)))
            frame.settle(800, idle = false)
        }
        if (open) {
            compose.onNode(hasText(tr(R.string.seat_signin_edit_change)) and hasClickAction()).performClick()
            frame.settle(1_200, idle = false)
        }
        capture(name)
    }

    /** The sheet alone over an empty page, with why a save failed. */
    private fun onSheet(
        name: String,
        crew: Crew = running,
        error: String? = null,
    ) {
        val edit = SeatSignInEdit(crew.seats.first { it.mine })
        if (error != null) {
            edit.type(edit.draft.copy(password = "tasks-demo-2"))
            edit.error = error
        }
        val frame = show(dark = false) { SeatSignInSheet(edit, busy = false, told = true, onSave = {}, onDismiss = {}) }
        // A test has no touch mode, so the first field takes the focus and scrolls the notice away.
        val scrolls = SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)
        val form = compose.onNode(scrolls and hasAnyDescendant(hasText(tr(R.string.common_edit_told), substring = true)))
        // As far as it went and no further: the rest of a longer scroll would drag the sheet away.
        val scrolled = form.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        if (scrolled > 0f) form.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -scrolled) }
        frame.settle(800, idle = false)
        capture(name)
    }

    private fun onRequestPage(
        name: String,
        open: Boolean = true,
        dark: Boolean = false,
        ask: String = "Sign in with test@example.com and tasks-demo-1. Is adding a task quick enough?",
    ) {
        val request =
            Request(
                "r1",
                "Daily Tasks",
                "com.example.dailytasks",
                isLive = false,
                reward = 20,
                bought = 3,
                done = 1,
                open = 1,
                refundable = 20,
                icon = ICON,
                ask = ask,
                askChangesLeft = 2,
                reviews = listOf(RequestReview("v1", "approved", "Sofia", written = "Adding a task is quick. The list is easy to read.")),
            )
        val notes = RequestNoteViewModel()
        val frame =
            show(dark) {
                RequestCheck(request, onEditNote = { notes.open(request) })
                notes.edit?.let { RequestNoteSheet(it, busy = false, onSave = {}, onDismiss = {}) }
            }
        if (open) {
            compose.onNode(hasText("Edit") and hasClickAction()).performClick()
            frame.settle(1_200, idle = false)
        }
        capture(name)
    }

    private fun show(
        dark: Boolean,
        page: @Composable () -> Unit,
    ): Frame {
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.exchangeBackground(), color = MaterialTheme.colorScheme.background) { Inset { page() } }
            }
        }
        frame.settle(1_200, idle = false)
        return frame
    }

    private fun capture(name: String) {
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private companion object {
        const val ICON = "https://icons.testtrack.invalid/icon_tasks.png"
    }
}
