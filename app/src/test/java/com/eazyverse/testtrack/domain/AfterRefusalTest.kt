package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.net.ApiActions
import com.eazyverse.testtrack.net.ApiReview
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** 22 December 2026: a refused review is answered within a day, then the TestTrack team decides. */
class AfterRefusalTest {
    private val words = EnglishWords()
    private val now = Instant.parse("2026-12-22T10:00:00Z")
    private val until = "2026-12-23T09:30:00Z"
    private val json = Json { ignoreUnknownKeys = true }

    private fun after(
        state: String = "disputed",
        answered: Boolean = false,
        answerUntil: String? = until,
        at: Instant = now,
        ahead: Duration = Duration.ZERO,
    ) = afterRefusalOf(state, answered, answerUntil, at, ahead)

    @Test
    fun `the reviewer has until the server's time, then the team decides`() {
        assertEquals(AfterRefusal.Answering(Instant.parse(until)), after())
        assertEquals("23h left to answer", after().leftToAnswer(now))
        assertEquals(AfterRefusal.Deciding(answered = false), after(at = Instant.parse(until)))
        assertEquals(AfterRefusal.Deciding(answered = false), after(answerUntil = null))
        assertEquals(AfterRefusal.Deciding(answered = true), after(answered = true, answerUntil = null))
        assertEquals(AfterRefusal.None, after(state = "submitted"))
    }

    @Test
    fun `a phone set wrong still counts by the server's clock`() {
        // The server is a day ahead of this phone, so what the phone reads as plenty of time is over.
        val ahead = Duration.ofDays(1)
        assertEquals(AfterRefusal.Deciding(answered = false), after(ahead = ahead))
        assertEquals(AfterRefusal.Answering(Instant.parse(until).minus(ahead)), after(at = now.minus(ahead), ahead = ahead))
    }

    private fun review(extra: String) =
        json.decodeFromString<ApiReview>(
            """{"id":"r1","post_id":"p1","state":"disputed","used_ms":0,"needed_ms":0,"proof_ref":"","written":"",""" +
                """"reason":"","created_at":"2026-12-22T09:00:00Z"$extra}""",
        )

    private fun afterOf(review: ApiReview) = after(review.state, review.repliedAt != null, review.answerUntil)

    @Test
    fun `a server without the field leaves the answer open, a null closes it, also once kept on the phone`() {
        val older = review("")
        assertEquals(AfterRefusal.Answering(null), afterOf(older))
        assertNull(afterOf(older).leftToAnswer(now))
        val over = review(""","answer_until":null""")
        assertEquals(AfterRefusal.Deciding(answered = false), afterOf(over))
        for (was in listOf(older, over, review(""","answer_until":"$until""""))) {
            val kept = json.decodeFromString<ApiReview>(json.encodeToString(ApiReview.serializer(), was))
            assertEquals(was.answerUntil, kept.answerUntil)
        }
    }

    @Test
    fun `the owner sees whose turn it is`() {
        val refused = RequestReview("r1", "disputed", outcome = "open", answerUntil = until)
        assertEquals("Waiting for their answer", requestReviewStatus(refused, now))
        assertEquals("Refused, team deciding", requestReviewStatus(refused.copy(answerUntil = null), now))
        val answered = refused.copy(evidence = Evidence(reply = "It is there."))
        assertEquals("Refused, team deciding", requestReviewStatus(answered, now))
    }

    @Test
    fun `cases an older server still counts add nothing to Circle's number`() {
        val counts = json.decodeFromString<ApiActions>("""{"circle":5,"parts":{"to_approve":3,"cases_to_vote":2}}""")
        assertEquals(3, counts.circleHere)
        assertEquals(3, json.decodeFromString<ApiActions>("""{"circle":3,"parts":{"to_approve":3}}""").circleHere)
    }
}
