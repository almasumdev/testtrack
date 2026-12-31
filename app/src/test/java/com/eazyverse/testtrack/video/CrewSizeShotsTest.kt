package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewLobbyRow
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPage
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.CrewSeatScreen
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.VolunteerSection
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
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
 * A crew of sixteen filling beside a run of fifteen, with sample data: the Crew tab, Take a seat
 * and the lobby. Written to the folder in UI_SHOTS_OUT; skipped without it.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*CrewSizeShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class CrewSizeShotsTest {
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

    // ------------------------------------------------------------------ the samples

    private fun icon(name: String) = "https://icons.testtrack.invalid/$name.png"

    private val art = listOf("recipes", "steps", "tasks", "lingo", "weather", "habit", "lift")

    private val names =
        listOf(
            "Pocket Recipes",
            "Steps Daily",
            "Tiny Tasks",
            "Lingo Cards",
            "Pixel Weather",
            "Habit Garden",
            "Lift Log",
            "Sleep Sounds",
            "Plant Pal",
            "Fuel Log",
            "Budget Buddy",
            "Quiet Timer",
            "Bird Notes",
            "Chess Clock",
            "Tide Table",
        )

    private fun iconOf(i: Int) = icon("icon_${art[i % art.size]}")

    /** The reader's app and [others] more. */
    private fun seats(others: Int) =
        List(others) { CrewSeat("seat-$it", names[it], "Owner $it", packageName = "com.example.app$it", icon = iconOf(it)) } +
            CrewSeat("seat-mine", "Focus Flow", "You", packageName = "com.example.focusflow", icon = icon("icon_focus"), mine = true)

    private val filling =
        Crew(
            id = "crew-65",
            name = "Crew 65",
            phase = CrewPhase.OPEN,
            filling = true,
            size = 16,
            taken = 11,
            filled = 10,
            icons = List(11, ::iconOf),
        )

    private val lobby =
        filling.copy(id = "crew-64", name = "Crew 64", phase = CrewPhase.LOBBY, taken = 13, filled = 13, seats = seats(12))

    /** The lobby once its last seat is taken, a few hours before midnight. */
    private val full = lobby.copy(filling = false, taken = 16, filled = 16, seats = seats(15), startsIn = 33_240_000L)

    private val running =
        Crew(id = "crew-63", name = "Crew 63", phase = CrewPhase.RUN, size = 15, taken = 15, filled = 15, seats = seats(14), day = 6)
            .run {
                val apps = List(14) { CrewApp("seat-$it", names[it], "com.example.app$it", "Owner $it", name, done = it < 5) }
                copy(apps = apps, strip = apps)
            }

    private val runningNew =
        List(15) { CrewApp("seat-$it", names[it], "com.example.app$it", "Owner $it", "Crew 60", done = it < 9) }.let {
            running.copy(id = "crew-60", name = "Crew 60", size = 16, taken = 16, filled = 16, seats = seats(15), apps = it, strip = it)
        }

    private val app = AppEntry("water", "com.example.water", "Water Log", icon("icon_steps"), verifiedBy = "play", canCrew = true)

    private val nothing = CrewActions({}, {}, {}, {}, {}, {})

    private fun crews(
        tab: CrewPhase,
        waiting: Crew = lobby,
    ) = CrewViewModel().apply { preview(listOf(running, waiting), open = filling, tab = tab) }

    // ------------------------------------------------------------------ the pictures

    @Test fun crewTab() = openTab("01-crew-tab")

    @Test fun crewTabDark() = openTab("07-crew-tab-dark", dark = true)

    @Test
    @Config(qualifiers = "ar-ldrtl-w411dp-h891dp-port-420dpi")
    fun crewTabArabic() {
        Words.source = AppWords(compose.activity)
        openTab("08-crew-tab-arabic")
    }

    @Test fun fullLobbyPage() =
        shot("09-full-crew") { Inset { CrewPage(vm = crews(CrewPhase.LOBBY, full), id = full.id, onBack = {}, onSignIn = {}) } }

    // Tall enough for the whole page, so nothing is scrolled under the bar.
    @Test
    @Config(qualifiers = "w411dp-h960dp-port-420dpi")
    fun takeASeat() = seat("02-take-a-seat", end = false)

    @Test fun lobbyPage() = shot("03-lobby") { Inset { CrewPage(vm = crews(CrewPhase.LOBBY), id = lobby.id, onBack = {}, onSignIn = {}) } }

    @Test
    @Config(qualifiers = "w360dp-h900dp-port-xxhdpi")
    fun tilesBigText() =
        shot("04-tiles-360") {
            TabShell(MainTab.GROUPS) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CrewLobbyRow(lobby) {}
                    CrewLobbyRow(lobby.copy(name = "Crew 62", size = 15)) {}
                    CrewListRow(running) {}
                    CrewListRow(runningNew) {}
                }
            }
        }

    @Test
    @Config(qualifiers = "w360dp-h720dp-port-xxhdpi")
    fun openBigText() = openTab("05-open-360")

    @Test
    @Config(qualifiers = "w360dp-h720dp-port-xxhdpi")
    fun seatBigText() = seat("06-seat-360")

    private fun openTab(
        name: String,
        dark: Boolean = false,
    ) {
        val run = VolunteerSpot("crew-61", "Crew 61", 4, 14, 2, List(15, ::iconOf), firstNight = 5, tix = 200, state = SpotState.OPEN)
        val vm = CrewViewModel().apply { preview(emptyList(), open = filling, tab = CrewPhase.OPEN) }
        shot(name, dark = dark) {
            TabShell(MainTab.GROUPS) {
                CrewOpenTab(
                    vm,
                    nothing,
                    CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true)),
                    VolunteerSection(listOf(run)),
                )
            }
        }
    }

    /** Take a seat; [end] scrolls to where it says what the seat asks for. */
    private fun seat(
        name: String,
        end: Boolean = true,
    ) {
        val apps =
            AppsViewModel().apply {
                setState("apps", listOf(app))
                setState("loading", false)
            }
        shot(name, end = end) {
            Inset { CrewSeatScreen(crews(CrewPhase.OPEN), apps, app.id, onBack = {}, onDone = {}, onOpenCircle = {}, onOpenCrew = {}) }
        }
    }

    // ------------------------------------------------------------------ drawing them

    private fun shot(
        name: String,
        end: Boolean = false,
        dark: Boolean = false,
        page: @Composable () -> Unit,
    ) {
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { page() }
                }
            }
        }
        frame.settle(1_200, idle = false)
        if (end) {
            repeat(4) {
                compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
                frame.settle(800, idle = false)
            }
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}
