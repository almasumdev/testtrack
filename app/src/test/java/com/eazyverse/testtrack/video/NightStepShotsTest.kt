package com.eazyverse.testtrack.video

import android.app.Application
import android.net.Uri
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
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewMember
import com.eazyverse.testtrack.ui.CrewRowSheet
import com.eazyverse.testtrack.ui.CrewRunAppTile
import com.eazyverse.testtrack.ui.CrewRunPhase
import com.eazyverse.testtrack.ui.CrewRunSummary
import com.eazyverse.testtrack.ui.CrewRunUpdates
import com.eazyverse.testtrack.ui.RowSheet
import com.eazyverse.testtrack.ui.RunHero
import com.eazyverse.testtrack.ui.SheetKind
import com.eazyverse.testtrack.ui.doneTonightIn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.ui.tonightIn
import com.eazyverse.testtrack.viewmodel.FeedbackStop
import com.eazyverse.testtrack.viewmodel.FeedbackUpload
import com.eazyverse.testtrack.viewmodel.UploadState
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

/**
 * The card about tonight with the feedback a crew owes at its foot, night by night, on the Run tab and
 * on a crew's page, and each other reason the tests can't run. See docs/design/feedback-needed.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*NightStep*ShotsTest"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-320dpi", application = Application::class)
abstract class NightStepShots(
    private val look: String,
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

    // ------------------------------------------------------------------ the samples

    /** A night of Crew 64. The first [owing] of its 14 apps still owe feedback; [done] says which are opened. */
    protected fun night(
        day: Int,
        owing: Int = 14,
        missedYesterday: Boolean = false,
        edit: CrewApp.(Int) -> CrewApp = { this },
        done: (Int) -> Boolean = { false },
    ): Crew {
        val apps =
            Apps.running.apps.mapIndexed { i, app ->
                app
                    .copy(
                        day = day,
                        done = done(i),
                        reported = false,
                        feedbackDueDay = 7,
                        feedbackSent = i >= owing,
                        feedbackLate = i < owing && day > 7,
                    ).edit(i)
            }
        val missed = if (missedYesterday) 1 else 0
        return Apps.running.copy(
            id = "crew-64",
            name = "Crew 64",
            day = day,
            apps = apps,
            strip = apps,
            members = listOf(CrewMember("me", "You", "Focus Flow", mine = true, missed = missed, missedYesterday = missedYesterday)),
        )
    }

    protected fun phone(
        missing: Int = 0,
        uploads: UploadState? = null,
        sideloaded: Boolean = false,
        sending: Boolean = false,
        stuck: String? = null,
    ): CrewActions {
        fun here(pkg: String) = (0 until missing).none { Apps.pkg(13 - it) == pkg }
        return CrewActions(
            {},
            {},
            {},
            {},
            {},
            {},
            isInstalled = ::here,
            sideloaded = { sideloaded },
            localVersion = { 1L },
            sendingPicture = { sending && !it.done },
            picturesStuck = stuck,
            feedbackUpload = { id -> uploads?.let { FeedbackUpload(Uri.EMPTY, id, it, null, id) } },
            feedbackStops = { crew ->
                val idle = !sideloaded && (uploads == null || uploads == UploadState.FAILED)
                crew.strip
                    .filter { idle && !it.feedbackSent && here(it.packageName) }
                    .map { app -> FeedbackStop(app.id, crew.id, app.label, app.packageName, crew.seats.first { it.id == app.id }.icon) }
            },
        )
    }

    @Composable
    protected fun RunCard(
        crew: Crew,
        actions: CrewActions = phone(),
    ) = CrewRunSummary(listOf(crew), tonightIn(listOf(crew)), doneTonightIn(listOf(crew)), actions)

    @Composable
    protected fun Cards(content: @Composable () -> Unit) =
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

    /** The Run tab from its card down, on the first late night. */
    @Composable
    protected fun RunTab() {
        val crew = night(8, owing = 9) { it > 8 }
        Column(Modifier.padding(top = 12.dp)) {
            Box(Modifier.padding(horizontal = 16.dp)) { RunCard(crew) }
            CrewRunUpdates(listOf(crew), tonightIn(listOf(crew)), phone()) {}
            Box(Modifier.padding(16.dp)) { CrewListRow(crew) {} }
        }
    }

    protected fun shot(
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
        captureScreenRoboImage(File(folder, "$name-$look.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    /** Both pages on the first late night, and the tile of one late app. */
    protected fun late() =
        shot("late") {
            Column {
                RunTab()
                Cards {
                    val crew = night(8, owing = 9) { it > 8 }
                    RunHero(crew, phone())
                    CrewRunAppTile(crew.apps[3], crew.seats[3], phone(), {})
                }
            }
        }
}

class NightStepLightShotsTest : NightStepShots("light") {
    @Test
    @Config(qualifiers = "+h1700dp")
    fun nights() =
        shot("nights") {
            Cards {
                RunCard(night(2))
                RunCard(night(3) { true })
                RunCard(night(6, owing = 9))
                RunCard(night(7, owing = 1) { true })
            }
        }

    @Test
    @Config(qualifiers = "+h1700dp")
    fun lateNights() =
        shot("late-nights") {
            Cards {
                RunCard(night(8, owing = 9))
                RunCard(night(8, owing = 9) { it > 8 }, phone(uploads = UploadState.SENDING))
                // Two crews: the far one's tests run, the near one's feedback is late.
                val near = night(8, owing = 9) { it > 8 }
                val others = night(3).apps.map { it.copy(id = "b${it.id}") }
                val far = night(3).copy(id = "crew-65", name = "Crew 65", apps = others, strip = emptyList())
                CrewRunSummary(listOf(near, far), tonightIn(listOf(near, far)), 5, phone())
            }
        }

    @Test fun runTab() = shot("run-tab") { RunTab() }

    @Test
    fun crewPage() = shot("crew-page") { CrewRunPhase(night(8, owing = 9) { it > 8 }, phone()) }

    @Test
    @Config(qualifiers = "+h1700dp")
    fun crewCards() =
        shot("crew-cards") {
            Cards {
                RunHero(night(3), phone())
                RunHero(night(3) { true }, phone())
                RunHero(night(7, owing = 9) { true }, phone())
                RunHero(night(8, owing = 9, missedYesterday = true) { it > 8 }, phone())
            }
        }

    @Test
    @Config(qualifiers = "+h2300dp")
    fun reasons() =
        shot("reasons") {
            val old = night(9, owing = 0, edit = { i -> copy(versionCode = if (i < 3) 2 else null, updateRequired = i < 3) }) { it > 2 }
            val two = { i: Int -> i > 1 }
            Cards {
                RunCard(night(3, owing = 0), phone(missing = 2))
                RunCard(night(8, owing = 14) { it in 0..2 }, phone(missing = 2))
                RunCard(old)
                RunCard(night(9, owing = 0) { it > 0 }, phone(sideloaded = true))
                RunCard(night(9, owing = 0, edit = { copy(pictureDue = !this.done) }, done = two))
                RunCard(night(9, owing = 0, done = two), phone(sending = true))
                RunCard(night(9, owing = 0, done = two), phone(sending = true, stuck = "Offline"))
                RunCard(night(9, owing = 0) { true })
            }
        }

    @Test
    @Config(qualifiers = "+h1300dp")
    fun tiles() =
        shot("tiles") {
            val late = night(8)
            Cards {
                listOf(night(3), night(6), night(7) { true }, late).forEach { crew ->
                    CrewRunAppTile(crew.apps[0], crew.seats[0], phone(), {})
                }
                CrewRunAppTile(late.apps[13], late.seats[13], phone(missing = 1), {})
                CrewRunAppTile(late.apps[1].copy(versionCode = 2, updateRequired = true), late.seats[1], phone(), {})
                CrewRunAppTile(late.apps[2], late.seats[2], phone(uploads = UploadState.SENDING), {})
                CrewRunAppTile(late.apps[4], late.seats[4], phone(uploads = UploadState.FAILED), {})
            }
        }

    @Test
    fun sheet() =
        shot("sheet") {
            val late = night(8)
            CrewRowSheet(RowSheet(late.seats[0], SheetKind.TONIGHT, late.apps[0]), "Crew 64", phone(), crewId = "crew-64") {}
        }
}

class NightStepDarkShotsTest : NightStepShots("dark", dark = true) {
    @Test
    @Config(qualifiers = "+h1300dp")
    fun lateDark() = late()
}

class NightStepLargeTextShotsTest : NightStepShots("large", scale = 2f) {
    @Test
    @Config(qualifiers = "+h2300dp")
    fun lateLarge() =
        shot("late") {
            Column {
                RunTab()
                Cards {
                    val quiet = night(2)
                    RunHero(quiet, phone())
                    CrewRunAppTile(night(8).apps[3], quiet.seats[3], phone(), {})
                }
            }
        }
}

@Config(qualifiers = "ar-ldrtl-w360dp-h800dp-port-320dpi")
class NightStepArabicShotsTest : NightStepShots("arabic", translated = true) {
    @Test
    @Config(qualifiers = "+h1300dp")
    fun lateArabic() = late()
}
