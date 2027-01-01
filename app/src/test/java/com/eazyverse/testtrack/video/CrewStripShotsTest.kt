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
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewLobbyRow
import com.eazyverse.testtrack.ui.SetupCard
import com.eazyverse.testtrack.ui.VolunteerSpotRow
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import com.eazyverse.testtrack.video.AppListSamples as Apps
import com.eazyverse.testtrack.video.VolunteerSetupSamples as Setup

/**
 * The strip of app icons on every card that has one, from three apps to sixteen, on one page. The
 * strip pictures of docs/design/card-and-settings come from here.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*CrewStrip*ShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h1730dp-port-320dpi", application = Application::class)
abstract class CrewStripShots(
    private val file: String,
    private val dark: Boolean = false,
    private val translated: Boolean = false,
) {
    private val words = EnglishWords()

    @get:Rule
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
    private val icons = Apps.spot.icons.toMutableList().apply { add(2, "https://icons.testtrack.invalid/white.png") }

    @Test
    fun strips() {
        val few = Setup.setup.copy(apps = Setup.setup.apps.take(6))
        val lobby = Apps.lobby.copy(seats = Apps.lobby.seats.takeLast(4), filled = 4, taken = 4)
        val run = Apps.running.copy(strip = Apps.running.apps.drop(3).take(6))
        val frame = Frame(compose)
        frame.show(idle = false) {
            SampleIcons.answerCoil()
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SetupCard(Setup.open, Setup.view(9), emptyList()) {}
                            SetupCard(Setup.open.copy(installed = 2, total = 6), Setup.view(2, few), emptyList()) {}
                            listOf(3, 6, 8, 12, 15, 16).forEach { apps ->
                                VolunteerSpotRow(Apps.spot.copy(crewId = "crew-$apps", icons = icons.take(apps)), {}, {})
                            }
                            CrewLobbyRow(lobby) {}
                            CrewListRow(run) {}
                        }
                    }
                }
            }
        }
        // Installed icons are read on a real background thread, so real time passes too.
        repeat(4) {
            Thread.sleep(80)
            frame.settle(400, idle = false)
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$file.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

class CrewStripLightShotsTest : CrewStripShots("strip-after")

class CrewStripDarkShotsTest : CrewStripShots("strip-after-dark", dark = true)

@Config(qualifiers = "ar-ldrtl-w411dp-h1730dp-port-320dpi")
class CrewStripArabicShotsTest : CrewStripShots("strip-after-arabic", translated = true)

@Config(qualifiers = "w320dp-h1730dp-port-320dpi")
class CrewStripNarrowShotsTest : CrewStripShots("strip-after-320")
