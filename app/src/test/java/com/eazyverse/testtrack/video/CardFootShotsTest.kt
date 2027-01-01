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
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewLobbyRow
import com.eazyverse.testtrack.ui.CrewMember
import com.eazyverse.testtrack.ui.CrewVolunteer
import com.eazyverse.testtrack.ui.SetupCard
import com.eazyverse.testtrack.ui.VolunteerSpotRow
import com.eazyverse.testtrack.ui.VolunteerSpotRowLoading
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.SpotState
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
 * The last lines of a crew's cards on phones they fit and phones they do not. tix-above.png and run-foot.png
 * of docs/design/card-and-settings are these side by side.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*FootShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], application = Application::class)
abstract class CardFootShots(
    private val file: String,
    private val cards: @Composable () -> Unit,
) {
    private val words = EnglishWords()

    /** Big text is for the test named for it. */
    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) =
                RuntimeEnvironment.setFontScale(if (description.methodName.startsWith("big")) 1.5f else 1f)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        ApiSession.load(compose.activity)
        SampleIcons.putOnPhone(compose.activity)
    }

    @Test
    @Config(qualifiers = "w411dp-h940dp-port-320dpi")
    fun wide() = shot("411")

    @Test
    @Config(qualifiers = "w360dp-h940dp-port-320dpi")
    fun usual() = shot("360")

    @Test
    @Config(qualifiers = "w320dp-h940dp-port-320dpi")
    fun narrow() = shot("320")

    @Test
    @Config(qualifiers = "w411dp-h940dp-port-320dpi")
    fun big() = shot("411-big")

    @Test
    @Config(qualifiers = "ar-ldrtl-w360dp-h940dp-port-320dpi")
    fun arabic() = shot("arabic", translated = true)

    @Test
    @Config(qualifiers = "fr-w360dp-h940dp-port-320dpi")
    fun french() = shot("french", translated = true)

    private fun shot(
        name: String,
        translated: Boolean = false,
    ) {
        if (translated) Words.source = AppWords(compose.activity)
        val frame = Frame(compose)
        frame.show(idle = false) {
            SampleIcons.answerCoil()
            TestTrackTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            cards()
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
        captureScreenRoboImage(File(folder, "$file-$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

private val spot = Apps.spot.copy(icons = Apps.spot.icons.take(8))

/** Open to take, its loader, with no button, the reader's own, and a setup. */
class VolunteerFootShotsTest :
    CardFootShots("tix", {
        VolunteerSpotRow(spot, {}, {})
        VolunteerSpotRowLoading(8)
        VolunteerSpotRow(spot.copy(name = "Crew 62"), {}, {}, canTake = false)
        VolunteerSpotRow(spot.copy(name = "Crew 63", state = SpotState.VOLUNTEERING), {}, {})
        SetupCard(Setup.open, null, spot.icons) {}
    })

private val member = CrewMember("m", "Ann", "Steps Daily", openedMineToday = true)
private val run =
    Apps.running.copy(strip = Apps.running.strip.take(8), members = List(14) { member.copy(id = "m$it", openedMineToday = it < 12) })
private val volunteering =
    run.copy(
        id = "crew-61",
        name = "Crew 61",
        seats = emptyList(),
        members = emptyList(),
        apps = emptyList(),
        volunteer = CrewVolunteer("v", tixEarned = 120),
    )

/** Work left, done, a volunteer's run, and a seat in the lobby. */
class RunFootShotsTest :
    CardFootShots("run", {
        CrewListRow(run) {}
        CrewListRow(run.copy(name = "Crew 64", apps = emptyList())) {}
        CrewListRow(volunteering) {}
        CrewLobbyRow(Apps.lobby.copy(seats = Apps.lobby.seats.takeLast(8))) {}
    })
