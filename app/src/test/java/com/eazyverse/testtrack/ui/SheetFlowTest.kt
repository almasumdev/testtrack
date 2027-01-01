package com.eazyverse.testtrack.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.video.focusTopWindow
import com.eazyverse.testtrack.video.windowRoots
import mkit.ui.KitSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** The app's one bottom sheet: how tall it opens, what makes it a page, what closes it. One dp is one px. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-mdpi", application = Application::class)
class SheetFlowTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createComposeRule()

    private var high by mutableStateOf(200)
    private var locked by mutableStateOf(false)
    private var leaving by mutableStateOf(false)
    private var open by mutableStateOf(true)
    private val said = mutableListOf<String>()

    @Composable
    private fun Sample() {
        TestTrackTheme {
            if (open) {
                PickerSheet(
                    "Sample",
                    onDismiss = {
                        said += "gone"
                        open = false
                    },
                    dismissible = !locked,
                    footer = { close ->
                        Box(
                            Modifier.fillMaxWidth().height(48.dp).testTag("foot"),
                        ) { Text("Send", Modifier.testTag("send").clickToClose(close)) }
                    },
                ) {
                    SheetLeaves(leaving)
                    Box(Modifier.fillMaxWidth().height(high.dp).testTag("inside"))
                    Text("The end", Modifier.testTag("end"))
                }
            }
        }
    }

    private fun Modifier.clickToClose(close: (() -> Unit) -> Unit) = clickable { close { said += "next" } }

    private fun box(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun title(): Rect = compose.onNodeWithText("Sample").fetchSemanticsNode().boundsInRoot

    private fun back() = compose.runOnIdle { ShadowDialog.getLatestDialog().onBackPressed() }

    private fun pull(by: Float) =
        compose.onNodeWithText("Sample").performTouchInput { swipe(center, center + Offset(0f, by), durationMillis = 1_500) }

    @Test
    fun a_short_sheet_is_as_tall_as_its_content_and_all_of_it_shows() {
        compose.setContent { Sample() }
        compose.waitForIdle()
        assertEquals(200f, box("inside").height)
        assertTrue("the footer ends at ${box("foot").bottom}", box("foot").bottom <= 800f)
        assertTrue("the title is at ${title().top}", title().top > 400f)
        assertEquals(16f, title().left)
    }

    @Test
    fun a_sheet_with_nothing_left_to_ask_slides_away_by_itself() {
        compose.setContent { Sample() }
        compose.waitForIdle()
        val from = title().top
        compose.mainClock.autoAdvance = false
        leaving = true
        compose.waitForIdle()
        repeat(8) { compose.mainClock.advanceTimeByFrame() }
        assertTrue("still on its way down", open)
        assertTrue("the title is at ${title().top}, it was at $from", title().top > from)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(listOf("gone"), said)
    }

    @Test
    fun content_that_does_not_fit_makes_it_a_page_that_stays_one() {
        high = 2_000
        compose.setContent { Sample() }
        compose.waitForIdle()
        assertTrue("the title is at ${title().top}", title().top < 64f)
        // X stands before the title.
        assertEquals(56f, title().left)
        val foot = box("foot")
        assertTrue(foot.bottom <= 800f)
        compose.onNodeWithTag("end").performScrollTo().assertIsDisplayed()
        assertTrue("the last line is over the footer", box("end").bottom <= foot.top)
        assertEquals(foot, box("foot"))
        high = 100
        compose.waitForIdle()
        assertTrue("it stays a page", title().top < 64f)
    }

    @Test
    fun a_caller_with_its_own_list_inside_still_works() {
        compose.setContent {
            TestTrackTheme {
                PickerSheet("Sample", onDismiss = {}, skipHalf = true, fitMax = 0.9f) {
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(40) { Box(Modifier.fillMaxWidth().height(60.dp).testTag("row$it")) }
                    }
                }
            }
        }
        repeat(6) { compose.onNodeWithText("Sample").performTouchInput { swipe(center + Offset(0f, 700f), center, durationMillis = 300) } }
        compose.waitForIdle()
        compose.onNodeWithTag("row39").assertIsDisplayed()
    }

    @Test
    fun a_little_pull_springs_back_and_a_long_one_closes() {
        compose.setContent { Sample() }
        val rest = title()
        pull(40f)
        compose.waitForIdle()
        assertEquals(rest, title())
        assertEquals(emptyList<String>(), said)
        pull(200f)
        compose.waitForIdle()
        assertEquals(listOf("gone"), said)
    }

    @Test
    fun back_closes_it() {
        compose.setContent { Sample() }
        back()
        compose.waitForIdle()
        assertEquals(listOf("gone"), said)
    }

    @Test
    fun a_tap_over_it_closes_it_and_a_tap_on_it_does_not() {
        compose.setContent { Sample() }
        compose.onNodeWithTag("inside").performTouchInput { click() }
        compose.waitForIdle()
        assertEquals(emptyList<String>(), said)
        compose.onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(180f, 20f)) }
        compose.waitForIdle()
        assertEquals(listOf("gone"), said)
    }

    @Test
    fun close_from_inside_dismisses_once_and_then_runs_what_is_next() {
        compose.setContent { Sample() }
        compose.onNodeWithTag("send").performClick()
        compose.waitForIdle()
        assertEquals(listOf("gone", "next"), said)
    }

    @Test
    fun a_locked_sheet_refuses_every_way_out_until_it_is_let_go() {
        locked = true
        compose.setContent { Sample() }
        val rest = title()
        pull(300f)
        back()
        compose.onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(180f, 20f)) }
        compose.onNodeWithTag("send").performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), said)
        assertEquals(rest, title())
        locked = false
        compose.waitForIdle()
        back()
        compose.waitForIdle()
        assertEquals(listOf("gone"), said)
    }

    @Test
    fun a_lock_brings_back_a_sheet_on_its_way_down() {
        compose.setContent { Sample() }
        compose.waitForIdle()
        val rest = title()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("send").performClick()
        compose.mainClock.advanceTimeBy(64)
        locked = true
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(emptyList<String>(), said)
        assertEquals(rest, title())
    }

    @Test
    fun a_page_is_still_a_page_after_the_phone_is_turned() {
        high = 2_000
        val turn = StateRestorationTester(compose)
        turn.setContent { Sample() }
        compose.waitForIdle()
        high = 100
        turn.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
        assertTrue("the title is at ${title().top}", title().top < 64f)
    }

    @Test
    fun its_own_keyboard_makes_it_a_page_with_the_button_over_the_keys() {
        var typed by mutableStateOf("")
        compose.setContent {
            TestTrackTheme {
                PickerSheet("Sample", onDismiss = {}, footer = { Box(Modifier.fillMaxWidth().height(48.dp).testTag("foot")) }) {
                    OutlinedField(typed, { typed = it }, "Note", singleLine = false)
                }
            }
        }
        compose.onNode(hasSetTextAction()).performClick()
        compose.runOnIdle { focusTopWindow() }
        val keys =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 300))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(windowRoots().last(), keys) }
        compose.waitForIdle()
        assertTrue("the title is at ${title().top}", title().top < 64f)
        assertTrue("the footer ends at ${box("foot").bottom}", box("foot").bottom <= 500f)
    }

    /** The frame is the kit's, built beside it: both must put the same things in the same places. */
    @Test
    fun it_stands_where_the_kits_sheet_does() {
        var kit by mutableStateOf(false)
        var rows by mutableStateOf(3)
        val row: @Composable (Int) -> Unit = { Box(Modifier.fillMaxWidth().height(60.dp).testTag("row$it")) }
        compose.setContent {
            TestTrackTheme {
                if (kit) {
                    KitSheet(onDismiss = {}, title = "Sample") { items(rows) { row(it) } }
                } else {
                    PickerListSheet("Sample", onDismiss = {}, gap = 2.dp) { items(rows) { row(it) } }
                }
            }
        }

        fun places() = listOf(title(), box("row0"), box("row1")).map { it.topLeft to it.height }
        for (count in listOf(3, 40)) {
            kit = false
            rows = count
            compose.waitForIdle()
            val ours = places()
            kit = true
            compose.waitForIdle()
            assertEquals("$count rows", places(), ours)
        }
    }

    @Test
    fun the_language_search_finds_the_english_name_and_makes_the_sheet_a_page() {
        val spanish = Language("es", "Español")
        val picked = mutableListOf<Language?>()
        compose.setContent {
            TestTrackTheme {
                LanguageSheet(
                    LanguageSetting(listOf(Language("en", "English"), spanish), null, Language("en", "English")),
                    onPick = { picked += it },
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithText("Spanish").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("span")
        compose.waitForIdle()
        assertTrue(
            compose
                .onNodeWithText("Language")
                .fetchSemanticsNode()
                .boundsInRoot.top < 64f,
        )
        compose.onNodeWithText("Phone language").assertDoesNotExist()
        compose.onNodeWithText("Español").performClick()
        compose.waitForIdle()
        assertEquals(listOf<Language?>(spanish), picked)
    }

    @Test
    fun enter_makes_a_new_line_in_a_box_for_more_than_one() {
        var note by mutableStateOf("")
        var name by mutableStateOf("")
        compose.setContent {
            TestTrackTheme {
                Column {
                    TestersNoteField(note, { note = it }, enabled = true)
                    OutlinedField(name, { name = it }, "Name")
                }
            }
        }
        // Default is what leaves Enter on the keyboard; Done takes its place.
        compose.onNode(hasSetTextAction() and hasImeAction(ImeAction.Default)).performTextInput("Add three tasks.\nTick one off.")
        assertEquals("Add three tasks.\nTick one off.", note)
        compose.onNode(hasSetTextAction() and hasImeAction(ImeAction.Done)).assertIsDisplayed()
    }
}
