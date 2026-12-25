package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.HoldCap
import com.eazyverse.testtrack.viewmodel.WaitingToInstall
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** What the buttons of a slot hold do when pressed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi", application = Application::class)
class ReviewHoldTapTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private val pressed = mutableListOf<String>()

    private fun post(name: String) =
        ApiPost(
            id = name,
            appName = name,
            packageName = "com.example.app",
            ask = "",
            isLive = true,
            reward = 30,
            reviewsBought = 3,
            reviewsDone = 0,
            ownerName = "",
            mine = false,
            createdAt = "2026-12-22T09:00:00+00:00",
            fullNow = false,
        )

    private val over =
        ApiReview(
            id = "r1",
            postId = "Pixel Weather",
            state = "claimed",
            usedMs = 0,
            neededMs = 180_000,
            proofRef = "",
            written = "",
            reason = "",
            createdAt = "2026-12-22T09:00:00+00:00",
            slotHold = "ended",
            installBy = Instant.now().minusSeconds(120).toString(),
            canRestart = "ok",
        )

    private fun press(
        words: String,
        content: @Composable () -> Unit,
    ) {
        // The robot on "Your hour is up" never stops moving, so the clock is turned by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { TestTrackTheme(content = content) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText(words).performClick()
        compose.mainClock.advanceTimeBy(1_000)
    }

    @Composable
    private fun Page(review: ApiReview) {
        val post = post("Pixel Weather")
        ReviewBody(
            post = post,
            job = ReviewJob(post, review),
            sideloaded = false,
            onClose = { pressed += "close" },
            onFindApp = { pressed += "find" },
            onLeave = { pressed += "leave ${it.name}" },
            onSend = { _, _ -> pressed += "send" },
        )
    }

    /** ReviewScreen answers this step with startReview, which takes a new hold first. */
    @Test
    fun start_again_starts_the_install_step() {
        press("Start again") { Page(over) }
        assertEquals(listOf("leave INSTALL"), pressed)
    }

    @Test
    fun find_another_app_goes_to_the_requests() {
        press("Find another app") { Page(over.copy(canRestart = "full")) }
        assertEquals(listOf("find"), pressed)
    }

    @Test
    fun a_waiting_app_opens_its_own_review() {
        val waiting = listOf("Fly Fares", "Coffee Club").map { WaitingToInstall(post(it), Instant.now().plusSeconds(1_800)) }
        press("Coffee Club") {
            HoldCapDialog(
                HoldCap("Install one first.", waiting),
                onOpen = { pressed += it.post.appName },
                onClose = { pressed += "close" },
            )
        }
        assertEquals(listOf("Coffee Club"), pressed)
    }
}
