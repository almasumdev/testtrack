package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.net.ApiVolunteerSpot
import com.eazyverse.testtrack.net.ApiVolunteerSpots
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.video.NoNetwork
import com.eazyverse.testtrack.video.VolunteerSetupSamples
import com.eazyverse.testtrack.viewmodel.FakeSetupPort
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSetupViewModel
import com.eazyverse.testtrack.viewmodel.VolunteerViewModel
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

/** From the sheet that starts a setup to the page of one that is over, with the server played. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-port-mdpi", application = Application::class)
class VolunteerSetupFlowTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val port = FakeSetupPort()
    private val setups = VolunteerSetupViewModel(SavedStateHandle(), port)
    private var listed = "open"
    private val volunteers =
        VolunteerViewModel { ApiVolunteerSpots(canJoin = true, spots = listOf(ApiVolunteerSpot("c", name = "Crew 65", state = listed))) }

    @Before fun start() {
        NoNetwork.install()
        Session.init(RuntimeEnvironment.getApplication())
    }

    /** A snack is the whole app's: one left up would stand in the next test's sheet. */
    @After fun clean() = Snacks.clear()

    /** The sheet of Crew 65 with Start setup tapped and its answer on the way; gives the setups opened after it. */
    private fun starting(): List<String> {
        val opened = mutableListOf<String>()
        port.startHold = CompletableDeferred()
        val crews = CrewViewModel()
        compose.setContent { TestTrackTheme { VolunteerJoinHost(crews, volunteers, setups, {}, { opened += it }) } }
        compose.runOnIdle { volunteers.pick(VolunteerSetupSamples.spot.copy(crewId = "c")) }
        compose.onNodeWithText("Start setup").performClick()
        compose.waitForIdle()
        listed = "setting_up"
        compose.runOnIdle { volunteers.load() }
        compose.waitForIdle()
        return opened
    }

    @Test
    fun `a list read while the start is on its way keeps the sheet, and the answer opens the page`() {
        val opened = starting()
        assertEquals("c", volunteers.picked?.crewId)
        compose.runOnIdle { port.startHold?.complete(Unit) }
        compose.waitForIdle()
        assertEquals(listOf("s"), opened)
        assertNull(volunteers.picked)
    }

    @Test
    fun `a start that fails lets the sheet go when its spot is gone from the list`() {
        val opened = starting()
        port.fail = IOException("no network")
        compose.runOnIdle { port.startHold?.complete(Unit) }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), opened)
        assertNull(volunteers.picked)
    }

    @Test
    fun `back from clearing the apps returns to how it ended`() {
        val view = VolunteerSetupSamples.over(SetupState.EXPIRED)
        // The robot never stands still, so the clock is moved by hand.
        compose.mainClock.autoAdvance = false
        compose.setContent { TestTrackTheme { VolunteerSetupBody(view) } }
        compose.onNodeWithText("Uninstall the apps").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onAllNodesWithText("Time ran out").assertCountEquals(0)
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Time ran out").assertIsDisplayed()
        assertEquals(false, compose.activity.isFinishing)
    }

    @Test
    fun `with only crews of their own the heading stands over them, with no word on offers`() {
        val own = VolunteerSetupSamples.spot.copy(state = SpotState.VOLUNTEERING)
        compose.setContent {
            TestTrackTheme {
                LazyColumn {
                    val section = VolunteerSection(listOf(own))
                    volunteerSetup(section)
                    volunteerSpots(section, SpotPlaces())
                }
            }
        }
        compose.onNodeWithText("You volunteer here").assertIsDisplayed()
        compose.onAllNodesWithText("No free spots").assertCountEquals(0)
        compose.onNodeWithText("Volunteer in a running crew").assertIsDisplayed()
        compose.onAllNodesWithText("No app needed", substring = true).assertCountEquals(0)
    }
}
