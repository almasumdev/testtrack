package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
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
import com.eazyverse.testtrack.ui.signInNotes
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.RequestNoteViewModel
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

    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) {
                if (description.methodName.endsWith("BigText")) RuntimeEnvironment.setFontScale(1.3f)
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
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
    fun editSheetBigText() = onCrewPage("03-small-big-text")

    @Test fun editSheetDark() = onCrewPage("04-dark", dark = true)

    /** Changed three times already today. */
    @Test fun noneLeft() = onCrewPage("08-none-left", crew = crew(signIn, CrewPhase.RUN, left = 0))

    @Test fun requestPage() = onRequestPage("06-request-page", open = false)

    @Test fun requestSheet() = onRequestPage("07-request-sheet")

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
    ) {
        val vm = CrewViewModel().apply { preview(listOf(crew), tab = CrewPhase.RUN, installed = setOf("com.example.dailytasks")) }
        val frame = show(dark) { CrewPage(vm = vm, id = crew.id, onBack = {}, onSignIn = {}) }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Test sign-in"))
        frame.settle(800, idle = false)
        if (open) {
            compose.onNode(hasText("Edit") and hasClickAction()).performClick()
            frame.settle(1_200, idle = false)
        }
        capture(name)
    }

    private fun onRequestPage(
        name: String,
        open: Boolean = true,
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
                ask = "Sign in with test@example.com and tasks-demo-1. Is adding a task quick enough?",
                askChangesLeft = 2,
                reviews = listOf(RequestReview("v1", "approved", "Sofia", written = "Adding a task is quick. The list is easy to read.")),
            )
        val notes = RequestNoteViewModel()
        val frame =
            show(dark = false) {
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
