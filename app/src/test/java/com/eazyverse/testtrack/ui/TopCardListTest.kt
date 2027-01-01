package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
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

    @Test
    fun `the volunteer ticket is one button with its pill, and the X is another over it`() {
        val card = TopCard.Volunteer(VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20, free = 2))
        var seen = 0
        var closed = 0
        compose.setContent { TestTrackTheme { TopCardFace(card, { seen++ }, { closed++ }) } }
        val ticket = compose.onNodeWithText("Volunteer in Crew 19")
        ticket.assertHasClickAction()
        // Found by any of its words: they are all the one node's.
        for (words in listOf("2 spots, 12 nights left", tr(R.string.card_volunteer_see))) {
            compose.onNodeWithText(words).assertHasClickAction()
            assertEquals(ticket.getUnclippedBoundsInRoot(), compose.onNodeWithText(words).getUnclippedBoundsInRoot())
        }
        compose.onNodeWithContentDescription(trn(R.plurals.lobby_vol_card_pay, 20)).assertHasClickAction()
        // The pill, at the bottom beside the stub; then the stub, at the end.
        ticket.performTouchInput { click(bottomRight.copy(x = right - 110f, y = bottom - 28f)) }
        ticket.performTouchInput { click(centerRight.copy(x = right - 20f)) }
        assertEquals(2 to 0, seen to closed)
        compose.onNodeWithContentDescription(tr(R.string.common_close)).performClick()
        assertEquals(2 to 1, seen to closed)
    }

    /** The ticket for [free] spots on a screen [width] wide, and how tall it comes out. */
    private fun ticketHeight(
        free: Int,
        width: Dp,
    ): Dp {
        val card = TopCard.Volunteer(VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20, free = free))
        compose.setContent { TestTrackTheme { Box(Modifier.width(width)) { TopCardFace(card, {}, {}) } } }
        val ticket = compose.onNodeWithText("Volunteer in Crew 19").getUnclippedBoundsInRoot()
        return ticket.bottom - ticket.top
    }

    @Test
    fun `the volunteer ticket is two rows while the words fit beside the pill`() {
        // The padding, the tile, the gap, the pill and the padding.
        assertEquals((12 + 40 + 10 + 34 + 12).dp.value, ticketHeight(free = 1, width = 328.dp).value, 1f)
    }

    @Test
    fun `words that do not fit beside the pill stand over it unbroken`() {
        // One 16 line and the 8 gap more: a broken line would be two.
        assertEquals((12 + 40 + 10 + 16 + 8 + 34 + 12).dp.value, ticketHeight(free = 2, width = 280.dp).value, 1f)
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
