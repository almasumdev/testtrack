package com.eazyverse.testtrack.video

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewRunUpdates
import com.eazyverse.testtrack.ui.DockPhase
import com.eazyverse.testtrack.ui.DockUi
import com.eazyverse.testtrack.ui.FeedbackDockActions
import com.eazyverse.testtrack.ui.FeedbackDockContent
import com.eazyverse.testtrack.ui.FeedbackResult
import com.eazyverse.testtrack.ui.FeedbackResults
import com.eazyverse.testtrack.ui.FeedbackRunBody
import com.eazyverse.testtrack.ui.FeedbackStand
import com.eazyverse.testtrack.ui.FeedbackSteps
import com.eazyverse.testtrack.ui.VisitDockContent
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.FeedbackDockPhase
import com.eazyverse.testtrack.viewmodel.FeedbackDockState
import com.eazyverse.testtrack.viewmodel.FeedbackSaved
import com.eazyverse.testtrack.viewmodel.FeedbackStop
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
 * Private feedback in one run: the control over Google Play in each state and its card, the Run
 * page's row, the steps, and the page after the run, done and cut short. See docs/design/feedback-run.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*FeedbackRun*ShotsTest"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-320dpi", application = Application::class)
abstract class FeedbackRunShots(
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

    private val stops =
        Apps.running.apps.mapIndexed { i, app ->
            FeedbackStop(
                app.id,
                "crew-63",
                app.label,
                app.packageName,
                Apps.running.seats
                    .getOrNull(i)
                    ?.icon,
            )
        }

    /** Play's page with feedback on it, as the camera takes it. */
    private val picture: Uri by lazy {
        val shot = Bitmap.createBitmap(540, 1170, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(shot)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(android.graphics.Color.WHITE)

        fun bar(
            color: Long,
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
        ) {
            paint.color = color.toInt()
            canvas.drawRoundRect(left, top, right, bottom, 14f, 14f, paint)
        }
        bar(0xFFFF7A66, 40f, 90f, 150f, 200f)
        bar(0xFF1F1F1F, 180f, 105f, 420f, 135f)
        bar(0xFF01875F, 180f, 160f, 330f, 182f)
        bar(0xFF01875F, 40f, 250f, 500f, 310f)
        listOf(500f, 460f, 480f, 250f).forEachIndexed { i, end -> bar(0xFFC9CED3, 40f, 380f + i * 50, end, 402f + i * 50) }
        val file = File(compose.activity.cacheDir, "play.png")
        file.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Uri.fromFile(file)
    }

    private fun dock(
        i: Int,
        edit: FeedbackDockState.() -> FeedbackDockState = { this },
    ) = FeedbackDockState(stops[i], i + 1, 15, FeedbackDockPhase.READY).edit()

    // ------------------------------------------------------------------ the pictures

    /** Every state of the control, on a side and lying flat, its card, and the testing control beside it. */
    @Test
    @Config(qualifiers = "+w800dp-h1240dp")
    fun control() {
        val saved = FeedbackSaved(stops[0].label, picture)
        val opening = dock(0) { copy(phase = FeedbackDockPhase.OPENING) }
        val last = dock(13) { copy(number = 15) }
        val next = dock(1) { copy(saved = saved) }
        val none = dock(3) { copy(saved = saved, noPicture = true) }
        val again = dock(0) { copy(saved = saved, again = true) }
        val away = dock(4) { copy(saved = saved, phase = FeedbackDockPhase.AWAY) }
        val one = dock(5) { copy(number = 1, total = 1) }
        val box = one.copy(stop = stops[5].copy(noBox = true))
        shot("control") {
            Column(Modifier.fillMaxSize().background(Tt.colors.glass2)) {
                Row {
                    listOf(opening, dock(2), next, none, again, away, one, last).forEach { Closed(it) }
                    Visit(DockPhase.RUNNING, paused = false)
                    Visit(DockPhase.AWAY, paused = true)
                }
                FlowRow {
                    listOf(dock(2), next, none, away).forEach { Closed(it, upright = false) }
                    Visit(DockPhase.RUNNING, paused = true, upright = false)
                }
                FlowRow {
                    listOf(dock(2), next, none).forEach { Opened(it) }
                    listOf(again, away, box).forEach { Opened(it) }
                    listOf(next, away).forEach { Opened(it, upright = false) }
                }
            }
        }
    }

    @Composable
    private fun Closed(
        state: FeedbackDockState,
        upright: Boolean = true,
    ) = FeedbackDockContent(state, upright, open = false, actions = FeedbackDockActions())

    @Composable
    private fun Opened(
        state: FeedbackDockState,
        upright: Boolean = true,
    ) = FeedbackDockContent(state, upright, open = true, actions = FeedbackDockActions())

    @Composable
    private fun Visit(
        phase: DockPhase,
        paused: Boolean,
        upright: Boolean = true,
    ) = VisitDockContent(
        DockUi("Habit Garden", 11, 15, 12, paused, counted = false, signIn = emptyList(), upright = upright, open = false, phase = phase),
        onToggleOpen = {},
        onPlayPause = {},
        onCopy = {},
        onDrag = {},
        onDragEnd = {},
    )

    @Test
    @Config(qualifiers = "+h520dp")
    fun row() =
        shot("row") {
            val owed =
                Apps.running.copy(
                    apps =
                        Apps.running.apps
                            .take(9)
                            .map { it.copy(done = false, reported = false) },
                )
            val old = owed.apps[0].copy(versionCode = 2, updateRequired = true)
            val actions =
                CrewActions({}, {}, {}, {}, {}, {}, localVersion = { 1L }, feedbackStops = { crew ->
                    crew.apps.map { FeedbackStop(it.id, crew.id, it.label, it.packageName, null) }
                })
            Column(Modifier.padding(vertical = 4.dp)) {
                listOf(
                    owed,
                    owed.copy(apps = owed.apps.mapIndexed { i, app -> app.copy(feedbackLate = i < 3) }),
                    owed.copy(apps = listOf(old.copy(feedbackLate = true))),
                ).forEach { CrewRunUpdates(listOf(it), it.apps, actions) {} }
            }
        }

    @Test fun steps() = shot("steps") { FeedbackSteps(single = false, onStart = {}, onDismiss = {}) }

    private fun end(
        name: String,
        cut: Boolean,
        stand: (Int) -> FeedbackStand,
    ) = shot(name) {
        val all =
            stops.mapIndexed { i, stop ->
                val it = stand(i)
                FeedbackResult(stop, it, picture.takeIf { _ -> it == FeedbackStand.SENT || it == FeedbackStand.GOING })
            }
        FeedbackRunBody(FeedbackResults(all, cut), {}, {}, {}, {}, {})
    }

    @Test fun endDone() = end("end-done", cut = false) { FeedbackStand.SENT }

    @Test fun endCut() = end("end-cut", cut = true) { if (it < 6) FeedbackStand.SENT else FeedbackStand.LEFT }

    @Test fun endTodo() =
        end("end-todo", cut = false) {
            when (it) {
                1, 5 -> FeedbackStand.FAILED
                7 -> FeedbackStand.NOT_INSTALLED
                12, 13 -> FeedbackStand.GOING
                else -> FeedbackStand.SENT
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
        captureScreenRoboImage(File(folder, "$name-$look.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

class FeedbackRunLightShotsTest : FeedbackRunShots("light")

class FeedbackRunDarkShotsTest : FeedbackRunShots("dark", dark = true)

class FeedbackRunLargeTextShotsTest : FeedbackRunShots("large", scale = 2f)

@Config(qualifiers = "ar-ldrtl-w360dp-h800dp-port-320dpi")
class FeedbackRunArabicShotsTest : FeedbackRunShots("arabic", translated = true)
