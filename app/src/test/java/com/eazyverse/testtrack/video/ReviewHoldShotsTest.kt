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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.ui.FeedRequestCard
import com.eazyverse.testtrack.ui.Gutter
import com.eazyverse.testtrack.ui.HoldCapDialog
import com.eazyverse.testtrack.ui.HowToCards
import com.eazyverse.testtrack.ui.HowToPlace
import com.eazyverse.testtrack.ui.InstallReportDialog
import com.eazyverse.testtrack.ui.ReviewBody
import com.eazyverse.testtrack.ui.ReviewJob
import com.eazyverse.testtrack.ui.previewOf
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.HoldCap
import com.eazyverse.testtrack.viewmodel.WaitingToInstall
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.TimeZone

private const val NORMAL = "w360dp-h800dp-port-xhdpi"
private const val SMALL = "w320dp-h1100dp-port-xhdpi"

/**
 * The hour's hold on a review slot, in each place it can stand, and the two moments it changes by
 * itself. Pictures are written to the folder in UI_SHOTS_OUT; all of it is skipped without that.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*ReviewHoldShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = NORMAL, application = Application::class)
class ReviewHoldShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    private val frame by lazy { Frame(compose) }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        ShadowSettings.set24HourTimeFormat(true)
        // Ten in the morning on this phone, whenever it is drawn: "today" and "tomorrow" stay put.
        val ahead = LocalTime.of(10, 0).toSecondOfDay() - LocalTime.now(ZoneOffset.UTC).toSecondOfDay()
        TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofTotalSeconds(ahead / 60 * 60)))
    }

    @After
    fun ownZone() = TimeZone.setDefault(zoneBefore)

    private val zoneBefore = TimeZone.getDefault()

    private val post = CircleSamples.weather.copy(fullNow = false)
    private val preview = ReviewJob(post, previewOf(post))

    private val claimed =
        CircleSamples.habitReview("claimed").copy(
            id = "review-weather",
            postId = post.id,
            isLive = true,
            neededMs = 180_000,
            timing = 2,
            step2NeededMs = 180_000,
            createdAt = Instant.now().toString(),
            installReportsLeft = 2,
        )

    /** The next [hour]:[minute] on this phone's clock, so a picture always reads the same. */
    private fun at(
        hour: Int,
        minute: Int = 0,
    ): Instant {
        val zone = ZoneId.systemDefault()
        val today = ZonedDateTime.now(zone).with(LocalTime.of(hour, minute))
        return (if (today.toInstant().isAfter(Instant.now())) today else today.plusDays(1)).toInstant()
    }

    // Read once the phone is on its own time of day.
    private val held by lazy { claimed.copy(slotHold = "held", installBy = at(11).toString()) }
    private val over = claimed.copy(slotHold = "ended", canRestart = "ok", installBy = Instant.now().minusSeconds(120).toString())
    private val installed = claimed.copy(state = "installed")

    private fun job(review: ApiReview) = ReviewJob(post, review, requiresPlayInstall = review.state == "claimed")

    // ------------------------------------------------------------------ the pictures

    @Test fun start() = page("start", preview, act = ::agree)

    @Test fun startOnPhone() = page("start-on-phone", preview.copy(onPhone = true), act = ::agree)

    private fun agree() {
        frame.scrollTo(compose.onNode(isToggleable()))
        compose.onNode(isToggleable()).performClick()
    }

    @Test fun held() = page("held", job(held))

    @Test fun heldDark() = page("held-dark", job(held), dark = true)

    @Test
    @Config(qualifiers = SMALL, fontScale = 2f)
    fun heldBig() = page("held-big", job(held))

    @Test fun installed() = page("installed", job(installed))

    @Test fun installedAtOnce() = page("installed-at-once", job(installed).copy(onPhone = true))

    @Test fun hourUp() = page("hour-up", job(over))

    @Test
    @Config(qualifiers = SMALL, fontScale = 2f)
    fun hourUpBig() = page("hour-up-big", job(over))

    @Test fun noSlots() = page("no-slots", job(over.copy(canRestart = "full")))

    @Test fun waitUntil() = page("wait", job(over.copy(canRestart = "wait")))

    @Test fun waitToday() = page("wait-today", job(over.copy(canRestart = "wait", restartAt = at(16, 40).toString())))

    @Test fun waitTomorrow() = page("wait-tomorrow", job(over.copy(canRestart = "wait", restartAt = at(9, 20).toString())))

    @Test fun waitingForDeveloper() =
        page("waiting-developer", job(held.copy(installBlockedAt = Instant.now().toString(), installReportedAt = Instant.now().toString())))

    @Test fun requestClosed() = page("request-closed", job(claimed.copy(state = "abandoned", endedReason = "request_deleted")))

    @Test fun wrongCopy() = shot("wrong-copy") { Review(job(held), sideloaded = true) }

    @Test fun cantInstall() =
        shot(
            "cant-install",
            act = {
                // The list ignores a tap in the phone's first moments, taking it for the one that closed it.
                ShadowSystemClock.advanceBy(Duration.ofSeconds(1))
                compose.onNodeWithText("Choose one").performClick()
                frame.settle(500, idle = false)
                compose.onNodeWithText("Not available for my phone").performClick()
            },
        ) {
            Review(job(held))
            InstallReportDialog(post.appName, onSend = { _, _ -> }, onDismiss = {}, slotHeld = true)
        }

    @Test fun full() = page("full", fullPreview)

    @Test fun fullDark() = page("full-dark", fullPreview, dark = true)

    @Test fun fixed() =
        page("fixed", job(over.copy(installBy = at(9).minusSeconds(172_800).toString(), installReportedAt = Instant.now().toString())))

    @Test fun feed() =
        shot("feed-full") {
            Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedRequestCard(post.copy(fullNow = true)) {}
                FeedRequestCard(CircleSamples.lift) {}
                FeedRequestCard(CircleSamples.habit) {}
            }
        }

    @Test fun twoWaiting() = cap("two-waiting")

    @Test
    @Config(qualifiers = SMALL, fontScale = 2f)
    fun twoWaitingBig() = cap("two-waiting-big")

    private fun cap(name: String) =
        shot(name) {
            Review(preview)
            HoldCapDialog(
                HoldCap(
                    "You have 2 apps waiting to be installed. Install one first, then start another.",
                    listOf(
                        WaitingToInstall(CircleSamples.lift, at(10, 40)),
                        WaitingToInstall(CircleSamples.habit, at(10, 52)),
                    ),
                ),
                onOpen = {},
                onClose = {},
            )
        }

    // ------------------------------------------------------------------ what changes by itself

    @Test
    fun a_held_slot_turns_into_hour_is_up_when_the_hour_ends() {
        val ends = Instant.now().plusSeconds(3)
        show { Review(job(claimed.copy(slotHold = "held", installBy = ends.toString()))) }
        compose.onNodeWithText("Slot held for you").assertExists()
        Thread.sleep(3_200)
        frame.settle(3_000, idle = false)
        compose.onNodeWithText("Your hour is up").assertExists()
        compose.onNodeWithText("Start again").assertExists()
        compose.onNodeWithText("Slot held for you").assertDoesNotExist()
    }

    @Test
    fun a_full_request_turns_into_start_when_a_slot_opens() {
        var shown by mutableStateOf(fullPreview)
        show { Review(shown) }
        compose.onNodeWithText("Find another app").assertExists()
        shown = preview
        frame.settle(1_000, idle = false)
        compose.onNodeWithText("Before you start").assertExists()
        compose.onNodeWithText("Read and agree to start").assertExists()
        compose.onNodeWithText("Find another app").assertDoesNotExist()
    }

    // ------------------------------------------------------------------ drawing

    private val fullPreview = post.copy(fullNow = true).let { ReviewJob(it, previewOf(it)) }

    @Composable
    private fun Review(
        job: ReviewJob,
        sideloaded: Boolean = false,
    ) = ReviewBody(
        post = job.post,
        job = job,
        sideloaded = sideloaded,
        onClose = {},
        onLeave = {},
        onSend = { _, _ -> },
        onGiveUp = {},
        onReport = {},
        onDrop = {},
    )

    private fun page(
        name: String,
        job: ReviewJob,
        dark: Boolean = false,
        act: () -> Unit = {},
    ) = shot(name, dark, act) { Review(job) }

    private fun show(
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        // The how-to video's tile is a card of its own, closed for good by its X.
        HowToCards.closeSpot(compose.activity, HowToPlace.REVIEW_SCREEN)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { Inset(content) }
                }
            }
        }
    }

    private fun shot(
        name: String,
        dark: Boolean = false,
        act: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        show(dark, content)
        act()
        frame.settle(800, idle = false)
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}
