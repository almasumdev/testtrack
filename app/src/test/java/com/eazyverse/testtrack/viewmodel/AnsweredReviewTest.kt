package com.eazyverse.testtrack.viewmodel

import android.app.Application
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.RequestReview
import com.eazyverse.testtrack.net.Answer
import com.eazyverse.testtrack.net.ApiCache
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.Decided
import com.eazyverse.testtrack.net.KeptDecisions
import com.eazyverse.testtrack.net.Tokens
import com.eazyverse.testtrack.net.keptAfter
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppFeedbackStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 23 December 2026: a review you answered leaves To check at once and no late or kept answer brings it back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AnsweredReviewTest {
    @Before fun signIn() {
        ApiSession.load(RuntimeEnvironment.getApplication())
        ApiSession.clear()
        ApiSession.remember(Tokens("access", "refresh", 900))
    }

    @After fun signOut() = ApiSession.clear()

    private fun kept(
        rows: List<String>,
        load: Int,
        answeredAt: Map<String, Int>,
    ) = rowsKept(rows, load, answeredAt) { it }

    @Test fun aLoadAskedForBeforeTheAnswerDoesNotBringItBack() {
        // Two loads had been asked for when the server accepted r1.
        assertEquals(listOf("r2"), kept(listOf("r1", "r2"), 1, mapOf("r1" to 2)))
        assertEquals(listOf("r2"), kept(listOf("r1", "r2"), 2, mapOf("r1" to 2)))
        // The copy kept on the phone is older than every load.
        assertEquals(listOf("r2"), kept(listOf("r1", "r2"), 0, mapOf("r1" to 2)))
    }

    @Test fun aLoadAskedForAfterItMayListTheSameIdAgain() {
        assertEquals(listOf("r1", "r2"), kept(listOf("r1", "r2"), 3, mapOf("r1" to 2)))
        assertEquals(listOf("r1"), kept(listOf("r1"), 1, emptyMap()))
    }

    @Test fun anOlderLoadAnsweringLateIsDroppedAndAFailedOneFillsNothing() {
        val answers = FeedAnswers()
        answers.asked(setOf(FeedPart.WAITING), 1)
        answers.asked(setOf(FeedPart.WAITING), 2)
        // Load 2 fails, so takes nothing; load 1 answering after it is still not taken.
        assertEquals(false, answers.took(FeedPart.WAITING, 1))
        assertEquals(false, FeedPart.WAITING in answers)
    }

    private val request =
        Request(
            id = "p1",
            appName = "Steps",
            done = 1,
            reviews = listOf(RequestReview("r1", "submitted"), RequestReview("r2", "submitted")),
        )

    @Test fun theRequestShowsTheAnswerAtOnce() {
        fun after(answer: Answer) = requestsAfter(listOf(request), Decided("r1", answer)).single()
        assertEquals("approved" to 2, after(Answer.ACCEPTED).let { it.reviews[0].state to it.done })
        assertEquals("disputed" to true, after(Answer.REFUSED).reviews[0].let { it.state to it.canAcceptLater })
        assertEquals("checking" to 1, after(Answer.ASKED_AGAIN).let { it.reviews[0].state to it.done })
        assertEquals("submitted", after(Answer.ACCEPTED).reviews[1].state)
        // One that already says it, from a newer read, is not counted twice.
        val accepted = after(Answer.ACCEPTED)
        assertEquals(accepted, requestsAfter(listOf(accepted), Decided("r1", Answer.ACCEPTED)).single())
    }

    @Test fun myAppsCountsOneFewerToCheck() {
        val app = AppEntry(id = "a", pkg = "com.example.a", name = "Steps", feedback = AppFeedbackStatus("collecting", "p1", toCheck = 2))
        val other = app.copy(id = "b", pkg = "com.example.b")
        val after = listOf(app, other).after(Decided("r1", Answer.ACCEPTED, "com.example.a"))
        assertEquals(listOf(1, 2), after.map { it.feedback?.toCheck })
        // Not one that was waiting to be checked: a refusal taken back.
        assertEquals(listOf(app), listOf(app).after(Decided("r1", Answer.ACCEPTED)))
    }

    private val waiting = """[{"id":"r1","extra":1},{"id":"r2"}]"""
    private val posts = """[{"id":"p1","reviews_done":1,"reviews":[{"id":"r1","state":"submitted","note":null}]}]"""
    private val apps = """{"apps":[{"package_name":"com.example.a","feedback":{"to_check":2,"done":1}}],"more":true}"""
    private val accepted = Decided("r1", Answer.ACCEPTED, "com.example.a")

    @Test fun theKeptAnswersSayItTooInTheServersOwnShape() {
        assertEquals("""[{"id":"r2"}]""", keptAfter("/reviews/waiting", waiting, accepted))
        assertEquals(
            """[{"id":"p1","reviews_done":2,"reviews":[{"id":"r1","state":"approved","note":null}]}]""",
            keptAfter("/feed/posts/mine", posts, accepted),
        )
        assertEquals(
            """{"apps":[{"package_name":"com.example.a","feedback":{"to_check":1,"done":1}}],"more":true}""",
            keptAfter("/apps", apps, accepted),
        )
        assertNull(keptAfter("/reviews/waiting", waiting, Decided("r9", Answer.ACCEPTED)))
        assertNull(keptAfter("/apps", apps, Decided("r1", Answer.ACCEPTED)))
    }

    @Test fun aLateAnswerIsNotKeptOverTheOneWithTheDecision() {
        val session = ApiSession.generation
        KeptDecisions.write("/reviews/waiting", waiting, KeptDecisions.mark(), session)
        val before = KeptDecisions.mark()
        KeptDecisions.record(accepted, session)
        assertEquals("""[{"id":"r2"}]""", ApiCache.read("/reviews/waiting"))

        // Asked for before the answer was accepted, so it may still hold r1.
        KeptDecisions.write("/reviews/waiting", waiting, before, session)
        assertEquals("""[{"id":"r2"}]""", ApiCache.read("/reviews/waiting"))
        // A list the answer does not change is kept all the same.
        KeptDecisions.write("/crews", "{}", before, session)
        assertEquals("{}", ApiCache.read("/crews"))

        // Asked for afterwards it is the truth, the same id and all: a new screenshot came in.
        KeptDecisions.write("/reviews/waiting", waiting, KeptDecisions.mark(), session)
        assertEquals(waiting, ApiCache.read("/reviews/waiting"))
    }
}
