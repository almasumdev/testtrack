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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.tr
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
}
