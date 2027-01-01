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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewLobbyRow
import com.eazyverse.testtrack.ui.CrewLobbyRowLoading
import com.eazyverse.testtrack.ui.CrewLobbyTab
import com.eazyverse.testtrack.ui.CrewOpenCardLoading
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRunRowLoading
import com.eazyverse.testtrack.ui.CrewRunTab
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.SetupCard
import com.eazyverse.testtrack.ui.VolunteerJoinSheet
import com.eazyverse.testtrack.ui.VolunteerSection
import com.eazyverse.testtrack.ui.VolunteerSpotRow
import com.eazyverse.testtrack.ui.VolunteerSpotRowLoading
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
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
import com.eazyverse.testtrack.video.AppListSamples as Apps
import com.eazyverse.testtrack.video.VolunteerSetupSamples as Setup

/**
 * The strip of app icons on every card that has one, from three apps to sixteen, on one page, and the whole
 * tabs they stand in. The
 * strip pictures of docs/design/card-and-settings come from here.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*CrewStrip*ShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h3580dp-port-320dpi", application = Application::class)
abstract class CrewStripShots(
    private val file: String,
    private val dark: Boolean = false,
    private val translated: Boolean = false,
    private val scale: Float = 1f,
) {
    private val words = EnglishWords()

    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) = RuntimeEnvironment.setFontScale(scale)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        ApiSession.load(compose.activity)
        if (translated) Words.source = AppWords(compose.activity)
        SampleIcons.putOnPhone(compose.activity)
    }

    /** Play pictures with a white one in third place, which is the kind an edge is for. */
    private val icons =
        Apps.spot.icons
            .toMutableList()
            .apply { add(2, "https://icons.testtrack.invalid/white.png") }

    @Test
    fun strips() {
        val few = Setup.setup.copy(apps = Setup.setup.apps.take(6))
        val lobby = Apps.lobby.copy(seats = Apps.lobby.seats.takeLast(4), filled = 4, taken = 4)
        val run =
            Apps.running.copy(
                strip =
                    Apps.running.apps
                        .drop(3)
                        .take(6),
            )
        shot(file) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SetupCard(Setup.open, Setup.view(9), emptyList()) {}
                SetupCard(Setup.open.copy(installed = 2, total = 6), Setup.view(2, few), emptyList()) {}
                (16 downTo 6).plus(3).forEach { apps ->
                    VolunteerSpotRow(Apps.spot.copy(crewId = "crew-$apps", name = "$apps apps", icons = icons.take(apps)), {}, {})
                }
                CrewLobbyRow(lobby) {}
                CrewListRow(run) {}
                CrewListRow(Apps.runningNew) {}
            }
        }
    }

    // ------------------------------------------------------------------ the tabs

    private val mine =
        listOf(
            Apps.runningNew,
            Apps.running,
            Apps.runningNew.copy(id = "crew-58", name = "Crew 58", day = 12, strip = Apps.running.apps.take(11)),
            Apps.lobby,
            lobby(9),
            lobby(4),
        )

    private fun lobby(taken: Int) =
        Apps.lobby.copy(id = "crew-7$taken", name = "Crew 7$taken", seats = Apps.lobby.seats.takeLast(taken), filled = taken, taken = taken)

    protected fun tab(
        name: String,
        phase: CrewPhase,
    ) {
        val vm = CrewViewModel().apply { preview(mine, open = Apps.filling.copy(name = "Crew 68"), tab = phase) }
        val offers = listOf(15, 14, 11).map { Apps.spot.copy(crewId = "crew-$it", name = "Crew $it", icons = icons.take(it)) }
        shot(name) {
            TabShell(MainTab.GROUPS) {
                when (phase) {
                    CrewPhase.RUN -> CrewRunTab(vm, {}, Apps.actions, {}, {})
                    CrewPhase.LOBBY -> CrewLobbyTab(vm, {}, Apps.actions, {}, {})
                    else ->
                        CrewOpenTab(
                            vm,
                            Apps.actions,
                            CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true)),
                            VolunteerSection(offers),
                        )
                }
            }
        }
    }

    protected fun joinSheet(name: String) =
        shot(name) {
            VolunteerJoinSheet(Apps.spot.copy(name = "Crew 61", icons = icons.take(15)), busy = false, onJoin = {}, onDismiss = {})
        }

    /** Each loader over the card it turns into: the two are as tall as each other. */
    protected fun loaders(name: String) =
        shot(name) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CrewLobbyRowLoading(16)
                CrewLobbyRow(lobby(9)) {}
                CrewRunRowLoading()
                CrewListRow(Apps.runningNew) {}
                VolunteerSpotRowLoading(14)
                VolunteerSpotRow(Apps.spot.copy(icons = icons.take(14)), {}, {})
                CrewOpenCardLoading()
            }
        }

    private fun shot(
        name: String,
        page: @Composable () -> Unit,
    ) {
        val frame = Frame(compose)
        frame.show(idle = false) {
            SampleIcons.answerCoil()
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { page() }
                }
            }
        }
        // Installed icons are read on a real background thread, so real time passes too.
        repeat(4) {
            Thread.sleep(80)
            frame.settle(400, idle = false)
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

class CrewStripLightShotsTest : CrewStripShots("strip-two-lines") {
    @Test
    @Config(qualifiers = "+h1250dp")
    fun run() = tab("lines-run", CrewPhase.RUN)

    @Test
    @Config(qualifiers = "+h1000dp")
    fun lobby() = tab("lines-lobby", CrewPhase.LOBBY)

    @Test
    @Config(qualifiers = "+h1500dp")
    fun open() = tab("lines-open", CrewPhase.OPEN)

    @Test
    @Config(qualifiers = "+h915dp")
    fun join() = joinSheet("lines-join")

    @Test
    @Config(qualifiers = "+h1780dp")
    fun loading() = loaders("lines-loading")
}

class CrewStripDarkShotsTest : CrewStripShots("strip-two-lines-dark", dark = true)

@Config(qualifiers = "ar-ldrtl-w411dp-h3580dp-port-320dpi")
class CrewStripArabicShotsTest : CrewStripShots("strip-two-lines-arabic", translated = true)

@Config(qualifiers = "w320dp-h3350dp-port-320dpi")
class CrewStripNarrowShotsTest : CrewStripShots("strip-two-lines-320")

/** A small phone with big text. */
@Config(qualifiers = "w360dp-h3990dp-port-320dpi")
class CrewStripBigTextShotsTest : CrewStripShots("strip-two-lines-360-big", scale = 1.5f)
