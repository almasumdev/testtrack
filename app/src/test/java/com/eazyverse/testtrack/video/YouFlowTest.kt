package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.ui.LocalUpdateOffer
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.ProvideUpdateOffer
import com.eazyverse.testtrack.ui.SettingsActions
import com.eazyverse.testtrack.ui.SettingsView
import com.eazyverse.testtrack.ui.UpdateOffer
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val ASK = "Restart to update?"
private const val TALL = "w360dp-h2000dp-port-xxhdpi"

/** What each row on the You page does, and that the restart dialog opens by itself only once. Run with -PvideoFrames. */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-xxhdpi", application = Application::class)
class YouFlowTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames", videoFramesOn)

    private val set = SettingsView(group = true, notifications = true, invite = inviteRow(100, 60))

    private val done = mutableListOf<String>()

    private fun say(what: String): () -> Unit = { done += what }

    private val actions =
        SettingsActions(
            onMode = { done += it.name },
            onGroup = say("group"),
            onNotifications = say("notifications"),
            onHowTo = say("how to"),
            onAbout = say("about"),
            onRate = say("rate"),
            onFeedback = say("feedback"),
            onInvite = say("invite"),
            onEdit = say("edit"),
            onBlocked = say("blocked"),
            onDelete = say("delete"),
            onSignOut = say("sign out"),
        )

    @Test
    fun every_row_does_its_own_job() {
        compose.setContent {
            TestTrackTheme { MeBody(Sam, settings = set, actions = actions) }
        }
        listOf(
            "Testers group",
            "Notifications",
            "Dark",
            "How to use",
            "About TestTrack",
            "Enjoying TestTrack?",
            "You both get 100 tix",
            "Send feedback",
            "Edit profile",
            "Blocked members",
            "Request account deletion",
            "Sign out",
        ).forEach(::tap)
        assertEquals(
            listOf(
                "group",
                "notifications",
                ThemeMode.DARK.name,
                "how to",
                "about",
                "rate",
                "invite",
                "feedback",
                "edit",
                "blocked",
                "delete",
                "sign out",
            ),
            done,
        )
    }

    @Test
    fun what_is_not_set_has_its_own_button() {
        compose.setContent { TestTrackTheme { MeBody(Sam, actions = actions) } }
        tap("Join")
        tap("Turn on")
        assertEquals(listOf("group", "notifications"), done)
    }

    @Test
    @Config(qualifiers = TALL)
    fun signed_out_or_with_no_mail_app_the_rows_that_could_do_nothing_are_gone() {
        holdRobot()
        compose.setContent {
            TestTrackTheme {
                MeBody(null, signedOut = true, settings = set.copy(mailable = false), actions = actions)
            }
        }
        val gone = listOf("Testers group", "Notifications", "Edit profile", "Sign out", "Send feedback", "You both get 100 tix")
        compose.onNodeWithText("Sign in to see your profile").assertIsDisplayed()
        gone.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        bring("Share with other developers")
        gone.forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("Share with other developers").assertIsDisplayed()
        tap("How to use")
        assertEquals(listOf("how to"), done)
    }

    @Test
    @Config(qualifiers = TALL)
    fun with_no_connection_and_no_kept_profile_the_settings_are_still_there() {
        holdRobot()
        var retries = 0
        compose.setContent {
            TestTrackTheme { MeBody(null, offline = true, settings = set, actions = actions, onRetry = { retries++ }) }
        }
        tap("Try again")
        assertEquals(1, retries)
        tap("Dark")
        tap("Blocked members")
        compose.onNodeWithText("Edit profile").assertDoesNotExist()
        tap("Sign out")
        assertEquals(listOf(ThemeMode.DARK.name, "blocked", "sign out"), done)
    }

    /** The page is a lazy list, so a row under the fold is scrolled to before it exists. */
    private fun bring(text: String) {
        if (held) compose.mainClock.advanceTimeBy(500) else compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))
    }

    private fun tap(text: String) {
        bring(text)
        compose.onNodeWithText(text).performClick()
        if (held) compose.mainClock.advanceTimeBy(500)
    }

    private var held = false

    /**
     * The robot never stops moving, so with it on the page the clock is moved by hand. Scrolling to a row
     * waits for frames that then never come, so these run on a phone [TALL] enough to show every row.
     */
    private fun holdRobot() {
        held = true
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun back_from_a_page_the_list_is_where_it_was_left() {
        lateinit var nav: NavHostController
        compose.setContent {
            nav = rememberNavController()
            TestTrackTheme {
                NavHost(nav, "home") {
                    composable("home") { MeBody(Sam, settings = set, actions = actions) }
                    composable("about") { Text("About") }
                }
            }
        }
        bring("Sign out")
        val before = compose.onNodeWithText("Sign out").getUnclippedBoundsInRoot()
        compose.runOnIdle { nav.navigate("about") }
        compose.onNodeWithText("Sign out").assertDoesNotExist()
        compose.runOnIdle { nav.popBackStack() }
        assertEquals(before, compose.onNodeWithText("Sign out").getUnclippedBoundsInRoot())
    }

    /** Past the moment the page has to be clear before the restart dialog opens. */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    @Test
    fun the_restart_dialog_opens_by_itself_once_and_waits_for_its_pages() {
        var offer by mutableStateOf<UpdateOffer?>(UpdateOffer(UpdateOffer.State.DOWNLOADING, "2.7.27", progress = .9f))
        var mayAsk by mutableStateOf(false)
        var you by mutableStateOf(true)
        var restarts = 0
        compose.setContent {
            TestTrackTheme {
                ProvideUpdateOffer(offer, mayAsk = mayAsk) {
                    if (you) MeBody(Sam, update = LocalUpdateOffer.current) else Text("Home")
                }
            }
        }
        offer = UpdateOffer(UpdateOffer.State.READY, "2.7.27", autoAsk = true) { restarts++ }
        settle()
        compose.onNodeWithText(ASK).assertDoesNotExist()

        mayAsk = true
        settle()
        assertEquals(1, compose.onAllNodesWithText(ASK).fetchSemanticsNodes().size)
        compose.onNodeWithText("Later").performClick()

        // Another page, and back to You: it was answered.
        you = false
        compose.waitForIdle()
        compose.onNodeWithText(ASK).assertDoesNotExist()
        you = true
        settle()
        compose.onNodeWithText(ASK).assertDoesNotExist()

        // The row still asks, and only the dialog restarts.
        tap("Restart to finish updating")
        compose.onNodeWithText(ASK).assertIsDisplayed()
        assertEquals(0, restarts)
        compose.onAllNodesWithText("Restart").onLast().performClick()
        assertEquals(1, restarts)
    }
}
