package com.eazyverse.testtrack.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.domain.Waiting
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The decision an owner owes: accept a review of their app or refuse it. Both buttons exist and
 * reach the right call, and refusing says what it costs before it costs it.
 */
@RunWith(AndroidJUnit4::class)
class WaitingBodyTest {
    @get:Rule
    val compose = createComposeRule()

    private fun review(
        id: String = "r1",
        written: String = "",
        proof: String = "",
    ) = Waiting(id = id, appName = "Nikosh Budget", written = written, proofRef = proof)

    @Test
    fun a_request_page_shows_each_review_and_offers_to_close_with_the_refund() {
        var closed = 0
        compose.setContent {
            TestTrackTheme {
                RequestCheck(
                    Request(
                        id = "p1",
                        appName = "Porua",
                        bought = 3,
                        done = 1,
                        open = 1,
                        reward = 40,
                        refundable = 40,
                        reviews =
                            listOf(
                                RequestReview(id = "r1", state = "approved", reviewerName = "Tanvir"),
                                RequestReview(id = "r2", state = "rejected", reviewerName = "Mitu", reason = "Wrong app."),
                            ),
                    ),
                    onClose = { closed++ },
                )
            }
        }
        compose.onNodeWithText("Tanvir").assertIsDisplayed()
        compose.onNodeWithText("Accepted").assertIsDisplayed()
        compose.onNodeWithText("Refused and upheld").assertIsDisplayed()
        compose.onNodeWithText("Close and get 40 tix back").performClick()
        compose.onNodeWithText("Close it").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun an_account_with_nothing_owed_is_told_what_would_land_here() {
        compose.setContent {
            TestTrackTheme { WaitingBody(reviews = emptyList()) }
        }
        compose.onNodeWithText("Nothing to check").assertIsDisplayed()
    }

    @Test
    fun a_review_of_your_app_offers_both_answers() {
        var approved: Waiting? = null
        var refused: Waiting? = null
        compose.setContent {
            TestTrackTheme {
                val shown = review(written = "The total is readable.")
                ReviewCheck(shown, onApprove = { approved = shown }, onReject = { refused = shown })
            }
        }

        compose.onNodeWithText("Nikosh Budget").assertIsDisplayed()
        compose.onNodeWithText("The total is readable.").assertIsDisplayed()

        compose.onNodeWithText("Accept").performClick()
        assertEquals("r1", approved?.id)
        assertNull(refused)

        compose.onNodeWithText("Refuse").performClick()
        assertEquals("r1", refused?.id)
    }

    @Test
    fun a_review_says_it_accepts_itself_if_nobody_answers() {
        // The owner's real choice is between deciding and letting the clock decide, so the clock
        // is on the card rather than left to be discovered.
        compose.setContent {
            TestTrackTheme { ReviewCheck(review()) }
        }
        compose.onNodeWithText("Accepts itself", substring = true).assertIsDisplayed()
    }

    @Test
    fun the_pager_says_where_this_review_is_in_the_run() {
        compose.setContent { TestTrackTheme { ReviewCheck(review(), pager = "1 of 2") } }
        compose.onNodeWithText("1 of 2").assertIsDisplayed()
    }

    @Test
    fun a_row_opens_its_own_page_rather_than_deciding_in_the_list() {
        var opened: String? = null
        compose.setContent {
            TestTrackTheme {
                WaitingBody(
                    reviews = listOf(review().copy(reviewerName = "Tanvir Hasan", decideBy = System.currentTimeMillis() + 30 * 3_600_000L)),
                    onOpenReview = { opened = it.id },
                )
            }
        }
        // Who sent it and how long is left, on the row; no buttons until it is opened.
        compose.onNodeWithText("Tanvir Hasan, live app").assertIsDisplayed()
        compose.onNodeWithText("1d 5h").assertIsDisplayed()
        compose.onNodeWithText("Accept").assertDoesNotExist()
        compose.onNodeWithText("Nikosh Budget").performClick()
        assertEquals("r1", opened)
    }

    @Test
    fun nothing_can_be_pressed_twice_while_the_first_press_is_in_flight() {
        compose.setContent {
            TestTrackTheme {
                ReviewCheck(review(), busy = true)
            }
        }
        compose.onNodeWithText("Accept").assertIsNotEnabled()
        compose.onNodeWithText("Refuse").assertIsNotEnabled()
    }

    // ------------------------------------------------------------------ refusing

    @Test
    fun a_refusal_needs_a_reason_and_says_what_it_costs() {
        var reason: String? = null
        compose.setContent {
            TestTrackTheme {
                FeedRefuseSheet(
                    onRefuse = { text, _ -> reason = text },
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithText("Refuse and hold 15 tix").assertIsNotEnabled()
        assertNull(reason)
        // What refusing holds, said before it is held.
        compose
            .onNodeWithText("15 tix are held from you", substring = true)
            .assertIsDisplayed()

        compose.onNode(hasSetTextAction()).performTextInput("Too short")
        compose.onNodeWithText("Refuse and hold 15 tix").assertIsNotEnabled()

        compose.onNode(hasSetTextAction()).performTextInput(" and then some more detail")
        compose.onNodeWithText("Refuse and hold 15 tix").performClick()
        assertEquals("Too short and then some more detail", reason)
    }
}
