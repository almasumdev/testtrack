package com.eazyverse.testtrack.ui

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.net.Answer
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Tokens
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.video.NoNetwork
import com.eazyverse.testtrack.video.setState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 23 December 2026: the Check page itself over the feed model, with every reload failing, so what
 * changes is only what an accepted answer takes off.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi", application = Application::class)
class CheckScreenRunTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private var closes = 0

    @Before fun signIn() {
        NoNetwork.install()
        ApiSession.load(RuntimeEnvironment.getApplication())
        ApiSession.clear()
        ApiSession.remember(Tokens("access", "refresh", 900))
    }

    @After fun signOut() = ApiSession.clear()

    private fun review(
        id: String,
        app: String,
        who: String,
    ) = Waiting(id = id, appName = app, reviewerName = who)

    private val list =
        listOf(
            review("a1", "Steps Daily", "Asha"),
            review("b1", "Budget Buddy", "Bimal"),
            review("a2", "Steps Daily", "Chitra"),
        )

    private fun answer(
        feed: FeedViewModel,
        id: String,
    ) {
        compose.runOnIdle { feed.decide(RuntimeEnvironment.getApplication(), id, Answer.ACCEPTED, null) {} }
        compose.waitUntil(10_000) {
            // The model answers on the main looper, after a write off it.
            shadowOf(Looper.getMainLooper()).idle()
            id in feed.decidedHere && !feed.busy
        }
        compose.waitForIdle()
    }

    private fun shows(
        title: String,
        app: String,
        pager: String,
    ) {
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNodeWithText(app).assertIsDisplayed()
        compose.onNodeWithText(pager).assertIsDisplayed()
    }

    @Test fun answersRunThroughEveryAppThenCloseOnce() {
        val feed = FeedViewModel()
        feed.setState("waiting", list)
        val restoration = StateRestorationTester(compose)
        restoration.setContent { TestTrackTheme { CheckScreen(feed, "b1", onClose = { closes++ }) } }
        shows("Bimal's review", "Budget Buddy", "1 of 3")

        answer(feed, "b1")
        assertEquals(listOf("a1", "a2"), feed.waiting.map { it.id })
        shows("Chitra's review", "Steps Daily", "2 of 3")

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        shows("Chitra's review", "Steps Daily", "2 of 3")

        answer(feed, "a2")
        shows("Asha's review", "Steps Daily", "3 of 3")
        assertEquals(0, closes)

        answer(feed, "a1")
        assertEquals(1, closes)
        // The last one stays up while the page leaves: no skeleton, nothing blank.
        shows("Asha's review", "Steps Daily", "3 of 3")
    }

    @Test fun aPageOpenedAfterAnAnswerIsNotClosedByIt() {
        val feed = FeedViewModel()
        feed.setState("waiting", list)
        compose.setContent { TestTrackTheme { CheckScreen(feed, "a2", onClose = { closes++ }) } }
        answer(feed, "a2")
        shows("Asha's review", "Steps Daily", "2 of 3")
        // Listed again, as when the new screenshot asked for comes in: an ordinary row.
        compose.runOnIdle { feed.setState("waiting", list) }
        compose.waitForIdle()
        shows("Asha's review", "Steps Daily", "2 of 4")
        assertEquals(0, closes)
    }
}
