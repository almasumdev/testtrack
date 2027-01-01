package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A card's last line: an 80 wide chip, 80 of words and a 120 wide pill ask for 296 with the two gaps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h560dp-port-mdpi", application = Application::class)
class CardFootTest {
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
}
