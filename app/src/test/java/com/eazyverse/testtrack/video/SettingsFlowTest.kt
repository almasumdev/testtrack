package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.ui.LocalUpdateOffer
import com.eazyverse.testtrack.ui.ProvideUpdateOffer
import com.eazyverse.testtrack.ui.SettingsActions
import com.eazyverse.testtrack.ui.SettingsBody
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

/** What each row on Settings does, and that the restart dialog opens by itself only once. Run with -PvideoFrames. */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-xxhdpi", application = Application::class)
class SettingsFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames", videoFramesOn)

    private val done = mutableListOf<String>()

    private fun say(what: String): () -> Unit = { done += what }

    private val actions =
        SettingsActions(
            onBack = say("back"),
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
            TestTrackTheme { SettingsBody(SettingsView(group = true, notifications = true, invite = inviteRow(100, 60)), actions) }
        }
        compose.onNodeWithContentDescription("Back").performClick()
        listOf(
            "Dark",
            "Testers group",
            "Notifications",
            "How to use",
            "About TestTrack",
            "Enjoying TestTrack?",
            "Send feedback",
            "You both get 100 tix",
            "Edit profile",
            "Blocked members",
            "Request account deletion",
            "Sign out",
        ).forEach { compose.onNodeWithText(it).performScrollTo().performClick() }
        assertEquals(
            listOf(
                "back",
                ThemeMode.DARK.name,
                "group",
                "notifications",
                "how to",
                "about",
                "rate",
                "feedback",
                "invite",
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
        compose.setContent { TestTrackTheme { SettingsBody(SettingsView(), actions) } }
        compose.onNodeWithText("Join").performScrollTo().performClick()
        compose.onNodeWithText("Turn on").performScrollTo().performClick()
        assertEquals(listOf("group", "notifications"), done)
    }

    @Test
    fun signed_out_or_with_no_mail_app_the_rows_that_could_do_nothing_are_gone() {
        compose.setContent {
            TestTrackTheme {
                SettingsBody(SettingsView(signedOut = true, mailable = false, invite = inviteRow(100, 60)), actions)
            }
        }
        listOf("Testers group", "Notifications", "Edit profile", "Sign out", "Send feedback", "You both get 100 tix")
            .forEach { compose.onNodeWithText(it).assertDoesNotExist() }
        compose.onNodeWithText("Share with other developers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun the_restart_dialog_opens_by_itself_once_and_waits_for_its_pages() {
        var offer by mutableStateOf<UpdateOffer?>(UpdateOffer(UpdateOffer.State.DOWNLOADING, "2.7.27", progress = .9f))
        var mayAsk by mutableStateOf(false)
        var settings by mutableStateOf(true)
        var restarts = 0
        compose.setContent {
            TestTrackTheme {
                ProvideUpdateOffer(offer, mayAsk = mayAsk) {
                    if (settings) SettingsBody(SettingsView(), update = LocalUpdateOffer.current) else Text("Home")
                }
            }
        }
        offer = UpdateOffer(UpdateOffer.State.READY, "2.7.27", autoAsk = true) { restarts++ }
        compose.waitForIdle()
        compose.onNodeWithText(ASK).assertDoesNotExist()

        mayAsk = true
        compose.waitForIdle()
        assertEquals(1, compose.onAllNodesWithText(ASK).fetchSemanticsNodes().size)
        compose.onNodeWithText("Later").performClick()

        // Back to the main screen, and to Settings again: it was answered.
        settings = false
        compose.waitForIdle()
        compose.onNodeWithText(ASK).assertDoesNotExist()
        settings = true
        compose.waitForIdle()
        compose.onNodeWithText(ASK).assertDoesNotExist()

        // The row still asks, and only the dialog restarts.
        compose.onNodeWithText("Restart to finish updating").performScrollTo().performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        assertEquals(0, restarts)
        compose.onAllNodesWithText("Restart").onLast().performClick()
        assertEquals(1, restarts)
    }
}
