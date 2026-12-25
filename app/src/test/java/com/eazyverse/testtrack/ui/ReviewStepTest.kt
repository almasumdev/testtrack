package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.opensWhen
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Where the stepper thinks somebody is.
 *
 * Pure arithmetic over what the server said, which is why it can be tested without a device. The
 * rule it is really guarding: the step comes from the server's state every time, so a phone that
 * was closed halfway through opens on the step it actually left off at rather than the first one.
 */
class ReviewStepTest {
    private val words = EnglishWords()

    private fun review(
        state: String,
        used: Long = 0,
        needed: Long = 30_000,
    ) = ApiReview(
        id = "r1",
        postId = "p1",
        state = state,
        usedMs = used,
        neededMs = needed,
        proofRef = "",
        written = "",
        reason = "",
        createdAt = "2026-09-12T00:00:00+00:00",
    )

    private val post =
        ApiPost(
            id = "p1",
            appName = "Nikosh Budget",
            packageName = "com.example.nikosh",
            ask = "Is the total readable?",
            isLive = true,
            reward = 40,
            reviewsBought = 3,
            reviewsDone = 0,
            ownerName = "Rafiul",
            mine = false,
            createdAt = "2026-09-12T00:00:00+00:00",
        )

    @Test
    fun a_review_can_be_given_up_any_time_before_it_is_sent() {
        for (state in listOf("claimed", "installed", "used")) {
            assertTrue(state, ReviewJob(post, review(state)).canGiveUp)
        }
        for (state in listOf("checking", "submitted", "approved", "rejected", "disputed", "abandoned", "expired")) {
            assertFalse(state, ReviewJob(post, review(state)).canGiveUp)
        }
        // Not taken yet: there is nothing to give up.
        assertFalse(ReviewJob(post, review("claimed").copy(id = "")).canGiveUp)
        // Reported: "Drop it" is the way out, held or fixed.
        val reported = ReviewJob(post, review("claimed").copy(installReportedAt = "2026-09-12T01:00:00+00:00"))
        assertFalse(reported.canGiveUp)
        assertTrue(reported.canDrop)
    }

    @Test
    fun each_server_state_lands_on_its_own_step() {
        assertEquals(ReviewStep.INSTALL, ReviewStep.of(review("claimed")))
        assertEquals(ReviewStep.USE, ReviewStep.of(review("installed")))
        assertEquals(ReviewStep.LEAVE, ReviewStep.of(review("used")))
        assertEquals(ReviewStep.WAIT, ReviewStep.of(review("submitted")))
        assertEquals(ReviewStep.WAIT, ReviewStep.of(review("approved")))
    }

    @Test
    fun an_unknown_state_waits_rather_than_starting_again() {
        // A state this build has never heard of means the server is ahead of the app. Showing the
        // first step again would invite somebody to redo work they have already done.
        assertEquals(ReviewStep.WAIT, ReviewStep.of(review("something_new")))
    }

    @Test
    fun a_live_post_waits_at_leave_until_play_has_actually_been_opened() {
        // The server's last word on a live post is "used". Nothing outside Google can see that a
        // review was left, so if the job did not carry this the proof step would be unreachable
        // and a live post could never be submitted at all.
        val waiting = ReviewJob(post, review("used"))
        assertEquals(ReviewStep.LEAVE, waiting.step)
        assertEquals(ReviewStep.PROVE, waiting.copy(leftReview = true).step)
    }

    @Test
    fun a_closed_test_reaches_proof_the_same_way_as_a_live_one() {
        // Closed tests are reviewed on Play too, as private tester feedback, and proved with a
        // screenshot of it; so having gone to Play opens the proof step for them as well.
        val closed = post.copy(isLive = false)
        assertEquals(ReviewStep.LEAVE, ReviewJob(closed, review("used")).step)
        assertEquals(ReviewStep.PROVE, ReviewJob(closed, review("used"), leftReview = true).step)
    }

    @Test
    fun having_opened_play_does_not_drag_an_earlier_step_forward() {
        // The flag is only ever read at LEAVE. Someone who opened Play out of order is still on
        // the step the server says they are on.
        assertEquals(ReviewStep.INSTALL, ReviewJob(post, review("claimed"), leftReview = true).step)
        assertEquals(ReviewStep.USE, ReviewJob(post, review("installed"), leftReview = true).step)
    }

    @Test
    fun the_usage_bar_is_a_fraction_of_what_is_needed() {
        assertEquals(0f, ReviewJob(post, review("installed", used = 0)).usedFraction, 0.001f)
        assertEquals(0.5f, ReviewJob(post, review("installed", used = 15_000)).usedFraction, 0.001f)
        assertEquals(1f, ReviewJob(post, review("used", used = 30_000)).usedFraction, 0.001f)
    }

    @Test
    fun the_bar_never_overflows_when_somebody_stays_longer() {
        val long = ReviewJob(post, review("used", used = 600_000))
        assertEquals(1f, long.usedFraction, 0.001f)
        assertEquals(0, long.secondsLeft)
    }

    @Test
    fun seconds_left_counts_down_and_stops_at_zero() {
        assertEquals(30, ReviewJob(post, review("installed", used = 0)).secondsLeft)
        assertEquals(10, ReviewJob(post, review("installed", used = 20_000)).secondsLeft)
        assertEquals(0, ReviewJob(post, review("used", used = 30_000)).secondsLeft)
    }

    @Test
    fun a_job_is_settled_once_it_is_out_of_the_reviewers_hands() {
        assertFalse(ReviewJob(post, review("claimed")).settled)
        assertFalse(ReviewJob(post, review("used")).settled)
        for (state in listOf("submitted", "approved", "rejected", "disputed")) {
            assertTrue(state, ReviewJob(post, review(state)).settled)
        }
    }

    @Test
    fun every_settled_state_has_something_to_say() {
        for (state in listOf("submitted", "approved", "rejected", "disputed")) {
            assertTrue(state, reviewOutcome(state).isNotBlank())
        }
    }

    @Test
    fun a_live_review_with_its_time_in_waits_for_tomorrow() {
        val later =
            java.time.OffsetDateTime
                .now()
                .plusHours(5)
                .toString()
        val oneDay = ReviewJob(post, review("installed", used = 300_000, needed = 300_000).copy(returnsAt = later, daysUsed = 1))
        assertTrue(oneDay.waitingForDay)

        // Used on two days already: only the hours since it was taken are left to pass.
        val twoDays = oneDay.copy(review = oneDay.review.copy(daysUsed = 2))
        assertTrue(twoDays.waitingForDay)
    }

    @Test
    fun a_waiting_review_opens_on_the_second_day_once_twenty_hours_have_passed() {
        val utc = java.time.ZoneOffset.UTC
        val job =
            ReviewJob(
                post,
                review("installed", used = 300_000, needed = 300_000).copy(
                    createdAt = "2026-10-29T18:00:00Z",
                    firstUsedAt = "2026-10-29T18:05:00Z",
                    returnsAt = "2026-10-30T14:05:00Z",
                    daysUsed = 1,
                ),
            )
        // The second calendar day, once twenty hours have passed since it was taken: 14:00.
        assertEquals(java.time.Instant.parse("2026-10-30T14:00:00Z"), job.opensAt(utc))
        // The next morning already counts as its second day.
        assertTrue(job.secondDayNow(java.time.Instant.parse("2026-10-30T09:00:00Z"), utc))
        assertFalse(job.secondDayNow(java.time.Instant.parse("2026-10-29T23:00:00Z"), utc))
        assertEquals(
            "tomorrow at 2:00 PM",
            opensWhen(job.opensAt(utc)!!, java.time.Instant.parse("2026-10-29T19:00:00Z"), utc).replace(' ', ' '),
        )
    }

    @Test
    fun the_phones_own_first_day_of_use_wins_over_when_the_server_heard() {
        val utc = java.time.ZoneOffset.UTC
        // Used at 11 PM, reported after midnight: the server heard it on the 30th.
        val job =
            ReviewJob(
                post,
                review("installed", used = 300_000, needed = 300_000).copy(
                    createdAt = "2026-10-29T18:00:00Z",
                    firstUsedAt = "2026-10-30T00:10:00Z",
                    returnsAt = "2026-10-30T20:10:00Z",
                    daysUsed = 1,
                ),
            )
        val morning = java.time.Instant.parse("2026-10-30T15:00:00Z")
        assertFalse(job.secondDayNow(morning, utc))
        val here =
            job.copy(
                firstUsedHere =
                    java.time.Instant
                        .parse("2026-10-29T23:00:00Z")
                        .toEpochMilli(),
            )
        assertTrue(here.secondDayNow(morning, utc))
        assertEquals(java.time.Instant.parse("2026-10-30T14:00:00Z"), here.opensAt(utc))
    }

    @Test
    fun a_closed_test_with_its_time_in_goes_to_google_play() {
        val closed = post.copy(isLive = false)
        val job = ReviewJob(closed, review("used", used = 120_000, needed = 120_000))
        assertEquals(ReviewStep.LEAVE, job.step)
        assertEquals("Send feedback on Play", stepAction(job.step, job))
    }

    @Test
    fun time_still_to_go_is_said_in_minutes() {
        val job = ReviewJob(post, review("installed", used = 60_000, needed = 300_000))
        assertEquals("4 minutes", usageLeftLabel(job.secondsLeft))
        val odd = ReviewJob(post, review("installed", used = 50_000, needed = 300_000))
        assertEquals("4 min 10 s", usageLeftLabel(odd.secondsLeft))
    }

    @Test
    fun a_partial_second_still_needs_more_usage() {
        val almost = ReviewJob(post, review("installed", used = 119_999, needed = 120_000))
        assertEquals(1, almost.secondsLeft)
        assertFalse(almost.waitingForDay)
        assertEquals(0, almost.copy(review = almost.review.copy(usedMs = 120_000)).secondsLeft)
    }

    @Test
    fun an_app_already_on_the_phone_says_so_and_starts_the_review_instead_of_opening_play() {
        val fresh = ReviewJob(post, review("claimed"))
        assertEquals("Get it on Play", stepAction(ReviewStep.INSTALL, fresh))
        val here = fresh.copy(onPhone = true)
        assertEquals("Start review", stepAction(ReviewStep.INSTALL, here))
    }
}
