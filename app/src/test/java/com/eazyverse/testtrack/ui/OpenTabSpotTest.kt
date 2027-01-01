package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToKey
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.video.AppListSamples
import com.eazyverse.testtrack.video.NoNetwork
import com.eazyverse.testtrack.video.VolunteerSetupSamples
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Open tab's order, and that a crew somebody was sent there for comes into view wherever it stands. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h560dp-port-mdpi", application = Application::class)
class OpenTabSpotTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private val host = FakeTopCardHost()
    private val did = mutableListOf<String>()

    private fun spot(
        number: Int,
        state: SpotState,
    ) = VolunteerSetupSamples.spot.copy(crewId = "crew-$number", name = "Crew $number", state = state)

    private val joined = listOf(spot(41, SpotState.VOLUNTEERING), spot(42, SpotState.VOLUNTEERING))
    private val offers = listOf(spot(51, SpotState.OPEN), spot(52, SpotState.OPEN), spot(53, SpotState.OPEN))

    @Before fun start() {
        NoNetwork.install()
        Session.init(RuntimeEnvironment.getApplication())
    }

    private fun show(
        spots: List<VolunteerSpot>,
        setup: Boolean = false,
    ) {
        val vm = CrewViewModel().apply { preview(emptyList(), open = AppListSamples.filling.copy(name = "Crew 68"), tab = CrewPhase.OPEN) }
        val section =
            VolunteerSection(
                spots,
                onVolunteer = { did += "take ${it.crewId}" },
                onOpen = { did += "open ${it.crewId}" },
                setup = VolunteerSetupSamples.open.takeIf { setup },
                onContinue = { did += "continue $it" },
            )
        val guide = CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true))
        compose.setContent {
            TestTrackTheme {
                CompositionLocalProvider(LocalTopCard provides host) { CrewOpenTab(vm, AppListSamples.actions, guide, section) }
            }
        }
        compose.waitForIdle()
    }

    private fun top(words: String) = compose.onNodeWithText(words, substring = true).getUnclippedBoundsInRoot().top

    /** Somebody taps the card or the notification for [crewId] while the tab is up. */
    private fun sentFor(crewId: String) {
        compose.runOnIdle { host.spot = crewId }
        compose.waitForIdle()
        assertNull(host.spot)
    }

    @Test
    fun `crews the reader volunteers in come under the seat card, before the offers`() {
        show(joined.take(1) + offers.take(1))
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("volunteer-head")
        assertTrue(top("Crew 68") < top(tr(R.string.lobby_vol_heading)))
        assertTrue(top(tr(R.string.lobby_vol_heading)) < top("Crew 41"))
        assertTrue(top("Crew 41") < top("Crew 51"))
    }

    @Test
    fun `a setup under way stands over the seat card, and alone it brings no heading`() {
        show(listOf(spot(65, SpotState.SETTING_UP)), setup = true)
        assertTrue(top("Crew 65") < top("Crew 68"))
        compose.onAllNodesWithText(tr(R.string.lobby_vol_heading)).assertCountEquals(0)
    }

    @Test
    fun `sent for an offer, its row is in view and its sheet opens`() {
        show(joined + offers)
        sentFor("crew-52")
        compose.onNodeWithText("Crew 52").assertIsDisplayed()
        assertEquals(listOf("take crew-52"), did)
    }

    @Test
    fun `sent for a crew joined already, its row is in view and its page opens`() {
        // A card over the list counts among the items before the heading.
        host.now = TopCard.Notice(TeamNotice("n", "Short pause on Sunday"))
        show(joined + offers)
        sentFor("crew-42")
        compose.onNodeWithText("Crew 42").assertIsDisplayed()
        assertEquals(listOf("open crew-42"), did)
    }

    @Test
    fun `sent for the setup under way, it comes back into view from further down`() {
        show(listOf(spot(65, SpotState.SETTING_UP)) + joined + offers, setup = true)
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("volunteer-spots")
        sentFor("crew-65")
        compose.onNodeWithText("Crew 65").assertIsDisplayed()
        assertEquals(listOf("continue setup-1"), did)
    }

    @Test
    fun `with a setup over the seat card a joined crew is still found`() {
        show(listOf(spot(65, SpotState.SETTING_UP)) + joined, setup = true)
        sentFor("crew-42")
        compose.onNodeWithText("Crew 42").assertIsDisplayed()
        assertEquals(listOf("open crew-42"), did)
    }
}
