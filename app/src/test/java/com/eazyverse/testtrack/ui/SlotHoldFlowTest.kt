package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.SlotHold
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import com.eazyverse.testtrack.viewmodel.claimsFirst
import com.eazyverse.testtrack.viewmodel.myReviewOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** The hold on a review page and on a My reviews ticket, and when Play needs a claim first. */
class SlotHoldFlowTest {
    private val words = EnglishWords()
    private val now = Instant.parse("2026-12-22T10:00:00Z")
    private val later = "2026-12-22T11:00:00+00:00"
    private val earlier = "2026-12-22T09:00:00+00:00"

    private val post =
        ApiPost(
            id = "p1",
            appName = "Pixel Weather",
            packageName = "com.example.pixelweather",
            ask = "",
            isLive = true,
            reward = 30,
            reviewsBought = 3,
            reviewsDone = 0,
            ownerName = "",
            mine = false,
            createdAt = earlier,
        )

    private val claimed =
        ApiReview(
            id = "r1",
            postId = "p1",
            state = "claimed",
            usedMs = 0,
            neededMs = 180_000,
            proofRef = "",
            written = "",
            reason = "",
            createdAt = earlier,
        )

    private val held = claimed.copy(slotHold = "held", installBy = later)
    private val over = claimed.copy(slotHold = "ended", installBy = earlier, canRestart = "ok")

    private fun job(review: ApiReview) = ReviewJob(post, review)

    @Test
    fun a_review_is_claimed_first_only_when_new_or_out_of_its_hour() {
        assertTrue(claimsFirst(job(previewOf(post)), now))
        assertTrue(claimsFirst(job(over), now))
        assertTrue(claimsFirst(job(held.copy(installBy = earlier)), now))
        assertFalse(claimsFirst(job(held), now))
        // An older server holds nothing.
        assertFalse(claimsFirst(job(claimed), now))
        // Reported and waiting on the developer: straight to Play.
        assertFalse(claimsFirst(job(over.copy(installBlockedAt = earlier)), now))
        assertFalse(claimsFirst(job(claimed.copy(state = "installed")), now))
    }

    @Test
    fun only_a_claimed_review_has_a_hold_to_show() {
        assertEquals(SlotHold.Over, job(over).slotHold(now))
        assertEquals(SlotHold.None, job(over.copy(state = "installed")).slotHold(now))
        assertEquals(SlotHold.None, job(over.copy(installBlockedAt = earlier)).slotHold(now))
        assertEquals(SlotHold.None, job(previewOf(post)).slotHold(now))
    }

    @Test
    fun a_preview_is_full_only_when_the_server_says_so() {
        val open = post.copy(fullNow = false)
        assertTrue(ReviewJob(post.copy(fullNow = true), previewOf(post)).fullNow)
        assertFalse(ReviewJob(open, previewOf(post)).fullNow)
        assertTrue(ReviewJob(open, previewOf(post)).holdsSlot)
        assertFalse(ReviewJob(post, previewOf(post)).fullNow)
        assertFalse(ReviewJob(post, previewOf(post)).holdsSlot)
        assertFalse(ReviewJob(post.copy(fullNow = true), held).fullNow)
    }

    @Test
    fun the_page_says_the_hour_is_up_only_when_the_hour_ran_out() {
        fun hourIsUp(review: ApiReview) = job(review).let { it.hourIsUp(it.slotHold(now)) }

        assertTrue(hourIsUp(over))
        assertFalse(hourIsUp(held))
        assertFalse(hourIsUp(over.copy(canRestart = "full")))
        // Reported during the hold, then fixed: the report ended the hold, half an hour's grace before.
        val fixed = over.copy(installReportedAt = "2026-12-22T09:30:00+00:00")
        assertFalse(hourIsUp(fixed))
        // Taken on an older build: no slot was ever held, so no hour ended.
        assertFalse(hourIsUp(over.copy(installBy = null)))
        // Held again after the fix, and that hour ran out too.
        assertTrue(hourIsUp(fixed.copy(installBy = "2026-12-22T09:45:00+00:00")))
    }

    @Test
    fun with_no_slot_to_be_had_there_is_only_another_app_to_find() {
        fun noSlot(review: ApiReview) = job(review).let { it.noSlotNow(it.slotHold(now)) }

        assertTrue(noSlot(over.copy(canRestart = "full")))
        assertTrue(noSlot(over.copy(canRestart = "wait", restartAt = later)))
        assertFalse(noSlot(over.copy(canRestart = "wait", restartAt = earlier)))
        assertFalse(noSlot(over))
        assertFalse(noSlot(held))
        assertFalse(noSlot(claimed))
        assertTrue(ReviewJob(post.copy(fullNow = true), previewOf(post)).noSlotNow(SlotHold.None))
        assertFalse(ReviewJob(post.copy(fullNow = false), previewOf(post)).noSlotNow(SlotHold.None))
    }

    @Test
    fun giving_up_frees_a_slot_only_while_one_is_held() {
        assertEquals("Your slot opens to others. Nothing counts against you.", giveUpWords(job(held), now))
        // Never held, held no more, and an older server.
        listOf(over.copy(installBy = null), over, claimed).forEach {
            assertEquals("Nothing counts against you.", giveUpWords(job(it), now))
        }
    }

    @Test
    fun my_reviews_says_a_closed_request_was_closed() {
        fun ended(why: String?) =
            mineHistory(
                myReviewOf(claimed.copy(state = "abandoned", decidedAt = earlier, endedReason = why)) { "" },
                ZoneOffset.UTC,
            )

        assertEquals("Request closed on Dec 22", ended("request_deleted"))
        assertEquals("Given up on Dec 22", ended(null))
    }

    @Test
    fun my_reviews_says_where_the_hold_stands() {
        fun line(review: ApiReview) = mineNext(myReviewOf(review) { "" }, now, ZoneOffset.UTC)

        val running = line(held)
        assertTrue(running, running.startsWith("Install by 11:00") && running.length <= 24)
        assertEquals("Start again for a slot", line(over))
        assertEquals("No slots left", line(over.copy(canRestart = "full")))
        assertEquals("Try again tomorrow", line(over.copy(canRestart = "wait")))
        val wait = over.copy(canRestart = "wait", restartAt = "2026-12-22T16:40:00Z")
        assertEquals("Try again at 16:40", mineNext(myReviewOf(wait) { "" }, now, ZoneOffset.UTC, hour24 = true))
        assertEquals("Try again tomorrow", line(wait.copy(restartAt = "2026-12-23T09:20:00Z")))
        assertEquals("Install from Play", line(claimed))
        assertEquals("Paused: can't install", line(over.copy(installBlockedAt = earlier)))
    }

    @Test
    fun my_reviews_counts_down_only_a_running_hold() {
        assertEquals(Instant.parse(later), mineDeadline(myReviewOf(held) { "" }, now))
        assertNull(mineDeadline(myReviewOf(over) { "" }, now))
        assertNull(mineDeadline(myReviewOf(claimed) { "" }, now))
    }

    @Test
    fun an_older_servers_answers_still_read() {
        val review =
            Api.json.decodeFromString<ApiReview>(
                """{"id":"r1","post_id":"p1","state":"claimed","used_ms":0,"needed_ms":30000,"proof_ref":"",""" +
                    """"written":"","reason":"","created_at":"2026-12-22T09:00:00+00:00"}""",
            )
        assertNull(review.slotHold)
        assertNull(review.installBy)
        assertNull(review.canRestart)
        assertNull(review.restartAt)
        assertEquals(SlotHold.None, job(review).slotHold(now))

        val old =
            Api.json.decodeFromString<ApiPost>(
                """{"id":"p1","app_name":"A","package_name":"a.b","ask":"","is_live":true,"reward":30,"reviews_bought":3,""" +
                    """"reviews_done":0,"owner_name":"","mine":false,"created_at":"2026-12-22T09:00:00+00:00"}""",
            )
        assertNull(old.fullNow)
    }
}
