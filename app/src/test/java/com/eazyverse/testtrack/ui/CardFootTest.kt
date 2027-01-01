package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A card's last line: an 80 wide chip, 80 of words and a 120 wide pill ask for 296 with the two gaps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h560dp-port-mdpi", application = Application::class)
class CardFootTest {
    private val english = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private fun foot(
        width: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
        pill: Boolean = true,
    ) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            Box(Modifier.width(width.dp).testTag("card")) {
                CardFoot(
                    chip = { Box(Modifier.testTag("chip").size(80.dp, 24.dp)) },
                    note = { Box(Modifier.testTag("note").size(80.dp, 18.dp)) },
                ) { if (pill) Box(Modifier.testTag("pill").size(120.dp, 48.dp)) }
            }
        }
    }

    /** Where a part stands in the card, which itself starts at the window's other side in Arabic. */
    private fun at(tag: String): DpRect {
        val card = compose.onNodeWithTag("card").getUnclippedBoundsInRoot()
        val part = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        return DpRect(part.left - card.left, part.top, part.right - card.left, part.bottom)
    }

    private fun box(
        left: Int,
        top: Int,
        width: Int,
        height: Int,
    ) = DpRect(left.dp, top.dp, (left + width).dp, (top + height).dp)

    @Test fun what_just_fits_is_one_line() {
        foot(296)
        assertEquals(box(0, 12, 80, 24), at("chip"))
        assertEquals(box(88, 15, 80, 18), at("note"))
        assertEquals(box(176, 0, 120, 48), at("pill"))
    }

    @Test fun one_dp_less_puts_the_words_above_from_the_start() {
        foot(295)
        assertEquals(box(0, 0, 80, 18), at("note"))
        // 8 to the pill as it is drawn, 7 inside its touch area.
        assertEquals(box(175, 19, 120, 48), at("pill"))
        assertEquals(box(0, 31, 80, 24), at("chip"))
    }

    @Test fun a_pill_with_no_room_by_the_chip_is_under_it_at_the_end() {
        foot(200)
        assertEquals(box(0, 0, 80, 18), at("note"))
        assertEquals(box(0, 26, 80, 24), at("chip"))
        assertEquals(box(80, 51, 120, 48), at("pill"))
    }

    @Test fun arabic_is_the_other_way_round() {
        foot(295, LayoutDirection.Rtl)
        assertEquals(box(215, 0, 80, 18), at("note"))
        assertEquals(box(215, 31, 80, 24), at("chip"))
        assertEquals(box(0, 19, 120, 48), at("pill"))
    }

    @Test fun with_no_pill_the_words_end_at_the_edge() {
        foot(200, pill = false)
        assertEquals(box(0, 0, 80, 24), at("chip"))
        assertEquals(box(120, 3, 80, 18), at("note"))
    }

    // ------------------------------------------------------------------ a headline and the words beside it

    private val head = "6 apps left tonight"
    private val side = "12 of 14 opened yours"

    /** The card's two lines of words, in cards [widths] wide, one under another. */
    private fun standing(
        vararg widths: Int,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            TestTrackTheme {
                Column {
                    widths.forEach { Box(Modifier.width(it.dp).testTag("$it")) { CardStanding(head, Color.Black, side) } }
                }
            }
        }
    }

    private fun words(
        width: Int,
        text: String,
    ): DpRect {
        val card = compose.onNodeWithTag("$width").getUnclippedBoundsInRoot()
        val part = compose.onNode(hasText(text) and hasParent(hasTestTag("$width"))).getUnclippedBoundsInRoot()
        return DpRect(part.left - card.left, part.top - card.top, part.right - card.left, part.bottom - card.top)
    }

    @Test fun the_words_beside_a_headline_go_under_it_whole() {
        standing(400, 200)
        val wide = words(400, side)
        assertEquals(400.dp, wide.right)
        assertTrue("$wide", wide.top < words(400, head).bottom)
        val narrow = words(200, side)
        assertEquals(0.dp, narrow.left)
        assertEquals(words(200, head).bottom + 2.dp, narrow.top)
        // One line in both, and as wide as it asks for.
        assertEquals(wide.bottom - wide.top, narrow.bottom - narrow.top)
        assertEquals(wide.right - wide.left, narrow.right - narrow.left)
    }

    @Test fun in_arabic_they_go_under_it_from_the_right() {
        standing(400, 200, direction = LayoutDirection.Rtl)
        assertEquals(0.dp, words(400, side).left)
        assertEquals(200.dp, words(200, side).right)
        assertEquals(200.dp, words(200, head).right)
    }
}
