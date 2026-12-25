package com.eazyverse.testtrack.video

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.ui.FeedTab
import com.eazyverse.testtrack.ui.ReviewBody
import com.eazyverse.testtrack.ui.ReviewCheck
import com.eazyverse.testtrack.ui.ReviewJob
import com.eazyverse.testtrack.ui.settledCheck
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * A refused review from both sides, and To check without cases, from the app's own composables with
 * sample data. Written to refused/ in the folder named by UI_SHOTS_OUT, and skipped without it.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*RefusedReviewShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = Phone.QUALIFIERS, application = Application::class)
class RefusedReviewShotsTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")

    private val frame by lazy {
        System.setProperty("videoFrames.out", requireNotNull(out))
        Frame(compose, "refused")
    }

    private val post = CircleSamples.habit
    private val now: Instant = Instant.now()

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)

    @Test
    fun s1_to_check_without_cases() {
        compose.activity
            .getSharedPreferences("feedback_notify", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("asked", true)
            .commit()
        val feed = feedWith(compose.activity, CircleSamples.feed)
        feed.setState("waiting", listOf(CircleSamples.weatherCheck(now.toEpochMilli())))
        feed.setState("answered", true)
        feed.show(FeedTab.WAITING)
        frame.show { Ground { CircleShell(feed) } }
        frame.write("toCheck")
    }

    private fun reviewer(
        name: String,
        dark: Boolean,
        reply: String = "",
    ) {
        val refusedAt = now.minusSeconds(1_800)
        val review =
            CircleSamples.habitReview("disputed", usedMs = 300_000).copy(
                proofRef = "",
                written = "The watering reminder is lovely. The streak page is hard to find.",
                reason = "No review on Google Play",
                submittedAt = refusedAt.minusSeconds(7_200).toString(),
                decidedAt = refusedAt.toString(),
                answerUntil = if (reply.isBlank()) refusedAt.plusSeconds(24 * 3600).toString() else null,
                reply = reply,
                repliedAt = if (reply.isBlank()) null else now.minusSeconds(300).toString(),
            )
        frame.show {
            Themed(dark) {
                ReviewBody(
                    post = post,
                    job = ReviewJob(post, review),
                    sideloaded = false,
                    usageAccess = true,
                    onClose = {},
                    onLeave = {},
                    onSend = { _, _ -> },
                )
            }
        }
        frame.settle(700)
        frame.write(name)
    }

    @Test
    fun s2_time_left() = reviewer("timeLeft", dark = false)

    @Test
    fun s3_team_deciding() = reviewer("teamDeciding", dark = true, reply = "It is there now. Google took an hour to show it.")

    @Test
    fun s4_owner() {
        val refused =
            RequestReview(
                id = "r1",
                state = "disputed",
                reviewerName = "Nadia Karim",
                written = "The watering reminder is lovely. The streak page is hard to find.",
                reason = "No review on Google Play",
                outcome = "open",
                answerUntil = now.plusSeconds(23 * 3600 + 1_800).toString(),
            )
        val request =
            Request(id = "p1", appName = post.appName, packageName = post.packageName, icon = post.icon, isLive = false, reward = 30)
        val (review, settled) = requireNotNull(settledCheck(request, refused))
        frame.show { Themed(dark = false) { ReviewCheck(review, settled = settled) } }
        frame.settle(700)
        frame.write("owner")
    }

    @Composable
    private fun Themed(
        dark: Boolean,
        content: @Composable () -> Unit,
    ) = TestTrackTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().exchangeBackground()) { Inset(content) }
        }
    }
}
