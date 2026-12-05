package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiReview
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a "can't install" report does to a review, read off the two times the server sends. */
class InstallHoldFlagsTest {
    private val at = "2026-12-05T10:00:00+00:00"

    private fun job(
        state: String = "claimed",
        blocked: String? = null,
        reported: String? = null,
        id: String = "r1",
    ) = ReviewJob(
        post =
            ApiPost(
                id = "p1",
                appName = "Nikosh Budget",
                packageName = "com.example.nikosh",
                ask = "",
                isLive = false,
                reward = 40,
                reviewsBought = 3,
                reviewsDone = 0,
                ownerName = "Rafiul",
                mine = false,
                createdAt = at,
            ),
        review =
            ApiReview(
                id = id,
                postId = "p1",
                state = state,
                usedMs = 0,
                neededMs = 30_000,
                proofRef = "",
                written = "",
                reason = "",
                createdAt = at,
                installBlockedAt = blocked,
                installReportedAt = reported,
            ),
    )

    @Test fun `a review from an older server is neither held nor reported`() {
        val old = Json { ignoreUnknownKeys = true }.decodeFromString<ApiReview>(OLD_REVIEW)
        val j = job().copy(review = old)
        assertFalse(j.held)
        assertFalse(j.reported)
        assertFalse(j.canDrop)
        assertTrue(j.canReportInstall)
    }

    @Test fun `a fresh claimed review can report and has nothing to drop`() {
        val j = job()
        assertTrue(j.canReportInstall)
        assertFalse(j.canDrop)
    }

    @Test fun `a report that holds the review stops a second report and offers the drop`() {
        val j = job(blocked = at, reported = at)
        assertTrue(j.held)
        assertTrue(j.reported)
        assertFalse(j.firstReportCleared)
        assertFalse(j.canReportInstall)
        assertTrue(j.canDrop)
    }

    @Test fun `after Fixed the hold is gone, so the first report is cleared and one more is allowed`() {
        val j = job(reported = at)
        assertFalse(j.held)
        assertTrue(j.firstReportCleared)
        assertTrue(j.canReportInstall)
        assertTrue(j.canDrop)
    }

    @Test fun `only a claimed review is held, reports or drops`() {
        val installed = job(state = "installed", blocked = at, reported = at)
        assertFalse(installed.held)
        assertFalse(installed.canReportInstall)
        assertFalse(installed.canDrop)
        assertFalse(job(state = "abandoned", reported = at).canDrop)
    }

    private fun withLeft(
        job: ReviewJob,
        left: Int?,
    ) = job.copy(review = job.review.copy(installReportsLeft = left))

    @Test fun `no reports left hides the button, even on a review never reported`() {
        assertFalse(withLeft(job(), 0).canReportInstall)
        assertFalse(withLeft(job(reported = at), 0).canReportInstall)
    }

    @Test fun `an unknown count from an older server shows the button as before`() {
        assertTrue(withLeft(job(), null).canReportInstall)
        assertTrue(withLeft(job(reported = at), null).canReportInstall)
    }

    @Test fun `one report left after Fixed shows the button`() {
        assertTrue(withLeft(job(reported = at), 1).canReportInstall)
    }

    @Test fun `a preview that is not taken yet cannot report or drop`() {
        val preview = job(id = "", reported = at)
        assertFalse(preview.canReportInstall)
        assertFalse(preview.canDrop)
    }

    private companion object {
        const val OLD_REVIEW =
            """{"id":"r1","post_id":"p1","state":"claimed","used_ms":0,"needed_ms":30000,"proof_ref":"","written":"","reason":"",""" +
                """"created_at":"2026-12-05T10:00:00+00:00"}"""
    }
}
