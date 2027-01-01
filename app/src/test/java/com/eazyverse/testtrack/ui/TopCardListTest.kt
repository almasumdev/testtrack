package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The card in a real list: the rows keep their place when one is added, and when the card goes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi", application = Application::class)
class TopCardListTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private val notice = TopCard.Notice(TeamNotice("n", "Short pause on Sunday"))
    private val host = FakeTopCardHost()
    private var rows by mutableStateOf((1..20).map { "Row $it" })
    private lateinit var state: TopCardState

    private fun show() =
        compose.setContent {
            TestTrackTheme {
                CompositionLocalProvider(LocalTopCard provides host) {
                    val list = rememberLazyListState()
                    state = rememberTopCard(CardPlace.CIRCLE, list)
                    LazyColumn(state = list, contentPadding = PaddingValues(top = 12.dp)) {
                        topCard(state)
                        items(rows, key = { it }) { Box(Modifier.fillMaxWidth().height(80.dp)) { Text(it) } }
                    }
                }
            }
        }

    private fun top(row: String) = compose.onNodeWithText(row).getUnclippedBoundsInRoot().top

    @Test
    fun `without a card a new row does not push the others down`() {
        show()
        val before = top("Row 1")
        compose.runOnIdle { rows = listOf("New") + rows }
        compose.waitForIdle()
        assertEquals(before, top("Row 1"))
    }

    @Test
    fun `a card of the next arrival is in sight over the first row`() {
        show()
        compose.runOnIdle {
            host.now = notice
            state.arrive()
        }
        compose.onNodeWithText("Short pause on Sunday").assertIsDisplayed()
        compose.onNodeWithText("Row 1").assertIsDisplayed()
        assertTrue(top("Short pause on Sunday") < top("Row 1"))
    }

    @Test
    fun `the X closes the card and leaves no item behind`() {
        host.now = notice
        show()
        compose.onNodeWithContentDescription(tr(R.string.common_close)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Short pause on Sunday").assertDoesNotExist()
        assertEquals(12.dp, top("Row 1"))
        compose.runOnIdle { rows = listOf("New") + rows }
        compose.waitForIdle()
        assertEquals(12.dp, top("Row 1"))
    }

    private val need = VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20, free = 2, totalTix = 240)
    private val upTo = trn(R.plurals.lobby_vol_up_to, 240)

    @Test
    fun `the volunteer ticket is one button that says where it leads, with no X`() {
        var seen = 0
        compose.setContent { TestTrackTheme { VolunteerTicket(need) { seen++ } } }
        val ticket = compose.onNodeWithText("Volunteer in Crew 19")
        // Found by any of its words: they are all the one node's.
        for (words in listOf("2 spots, 12 nights left", upTo)) {
            assertEquals(ticket.getUnclippedBoundsInRoot(), compose.onNodeWithText(words).getUnclippedBoundsInRoot())
        }
        compose.onNodeWithContentDescription(trn(R.plurals.lobby_vol_card_pay, 20)).assertHasClickAction()
        compose.onNodeWithContentDescription(tr(R.string.common_close)).assertDoesNotExist()
        assertEquals(tr(R.string.card_volunteer_see), ticket.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        ticket.performTouchInput { click(topLeft.copy(x = 40f, y = top + 20f)) }
        ticket.performTouchInput { click(centerRight.copy(x = right - 20f)) }
        assertEquals(2, seen)
    }

    @Test
    fun `without a total there is no third line`() {
        compose.setContent { TestTrackTheme { VolunteerTicket(need.copy(totalTix = 0)) {} } }
        compose.onNodeWithText("2 spots, 12 nights left").assertIsDisplayed()
        compose.onNodeWithText(upTo).assertDoesNotExist()
    }

    @Test
    fun `a notice stands over the volunteer ticket, which moves up when the notice is closed`() {
        host.now = notice
        host.need = need
        show()
        val before = top("Volunteer in Crew 19")
        assertTrue(top("Short pause on Sunday") < before)
        assertTrue(before < top("Row 1"))
        compose.onNodeWithContentDescription(tr(R.string.common_close)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Short pause on Sunday").assertDoesNotExist()
        assertTrue(top("Volunteer in Crew 19") < before)
        assertTrue(top("Volunteer in Crew 19") < top("Row 1"))
    }

    @Test
    fun `the volunteer ticket goes with its spot, and the same spot heard of again moves nothing`() {
        host.need = need
        show()
        val ticket = top("Volunteer in Crew 19")
        val row = top("Row 1")
        compose.runOnIdle { host.need = need.copy() }
        compose.waitForIdle()
        assertEquals(ticket to row, top("Volunteer in Crew 19") to top("Row 1"))
        compose.runOnIdle { host.need = null }
        compose.waitForIdle()
        compose.onNodeWithText("Volunteer in Crew 19").assertDoesNotExist()
        assertEquals(12.dp, top("Row 1"))
    }

    @Test
    fun `a spot heard of while the list is up comes in over the first row`() {
        show()
        compose.runOnIdle { host.need = need }
        compose.onNodeWithText("Volunteer in Crew 19").assertIsDisplayed()
        compose.onNodeWithText("Row 1").assertIsDisplayed()
    }

    @Test
    fun `a long notice opens and folds again in the same place`() {
        val text = "The app may not load for a few minutes while we move to a new server. ".repeat(6).trim()
        compose.setContent { TestTrackTheme { TopCardFace(TopCard.Notice(TeamNotice("n", "Short pause", text)), {}, {}) } }

        fun height() = compose.onNodeWithText(text).getUnclippedBoundsInRoot().let { it.bottom - it.top }
        val folded = height()
        compose.onNodeWithText(tr(R.string.card_notice_more)).performClick()
        assertTrue(height() > folded)
        compose.onNodeWithText(tr(R.string.card_notice_more)).assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.apps_reports_show_less)).performClick()
        assertEquals(folded, height())
        compose.onNodeWithText(tr(R.string.card_notice_more)).assertIsDisplayed()
    }
}
