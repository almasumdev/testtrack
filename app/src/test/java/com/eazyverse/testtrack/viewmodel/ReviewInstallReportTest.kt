package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiReview
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class ReviewInstallReportTest {
    private fun review(state: String) =
        ApiReview(
            id = "r1",
            postId = "p1",
            state = state,
            usedMs = 0,
            neededMs = 30_000,
            proofRef = "",
            written = "",
            reason = "",
            createdAt = "2026-09-12T00:00:00+00:00",
        )

    private val behind = ApiError(409, "conflict", "That step is already behind you.")

    @Test fun aConflictFromAServerPastClaimedTakesItsReview() {
        val got = runBlocking { reportInstall({ throw behind }, { review("installed") }) }
        assertEquals("installed", got.state)
    }

    @Test fun aRealRefusalIsThrownAsItCame() {
        val full = ApiError(409, "conflict", "Every slot was taken.", mapOf("reason" to "full"))
        listOf(review("claimed"), null).forEach { there ->
            val thrown = assertThrows(ApiError::class.java) { runBlocking { reportInstall({ throw full }, { there }) } }
            assertSame(full, thrown)
        }
    }

    @Test fun anythingButAConflictIsNotReadBack() {
        val down = ApiError(500, "unknown", "Something went wrong.")
        assertThrows(ApiError::class.java) { runBlocking { reportInstall({ throw down }, { error("read") }) } }
    }

    @Test fun aRefusalStillClaimedHandsOverWhatTheServerSaysNow() {
        val full = ApiError(409, "conflict", "Someone else took the last slot.", mapOf("reason" to "full"))
        val ended = review("claimed").copy(slotHold = "ended", canRestart = "full")
        var told: ApiReview? = null
        assertThrows(ApiError::class.java) { runBlocking { reportInstall({ throw full }, { ended }) { told = it } } }
        assertSame(ended, told)
    }
}
