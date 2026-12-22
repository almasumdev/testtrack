package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Live
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedLivePartsTest {
    private val mine = setOf("req1")

    private fun parts(vararg events: Live.Event) = feedPartsFor(events.toList(), mine)

    @Test
    fun aPostOfSomeoneElseIsOnlyTheFeed() {
        assertEquals(setOf(FeedPart.POSTS), parts(Live.Event("feed", "post.changed", "other")))
    }

    @Test
    fun oneOfMyPostsIsTheFeedAndMyRequests() {
        assertEquals(setOf(FeedPart.POSTS, FeedPart.REQUESTS), parts(Live.Event("feed", "post.changed", "req1")))
    }

    @Test
    fun aReviewIsFeedMineWaitingAndRequests() {
        assertEquals(
            setOf(FeedPart.POSTS, FeedPart.MINE, FeedPart.WAITING, FeedPart.REQUESTS),
            parts(Live.Event("user:u1", "review.changed", "r1")),
        )
    }

    @Test
    fun aRefusalOfMineMovingOnIsMineAndMyRequests() {
        assertEquals(setOf(FeedPart.MINE, FeedPart.REQUESTS), parts(Live.Event("user:u1", "dispute.changed", "d1")))
    }

    @Test
    fun somebodyElsesRefusalIsNoList() {
        assertEquals(emptySet<FeedPart>(), parts(Live.Event("feed", "dispute.opened", "d1")))
    }

    @Test
    fun tixMovingIsNoList() {
        assertEquals(emptySet<FeedPart>(), parts(Live.Event("user:u1", "tix.changed")))
    }

    @Test
    fun aBurstIsTheUnionOfItsEvents() {
        assertEquals(
            setOf(FeedPart.POSTS, FeedPart.MINE, FeedPart.REQUESTS),
            parts(Live.Event("feed", "post.created", "x"), Live.Event("user:u1", "dispute.changed", "d1")),
        )
    }

    @Test
    fun aGapOrTheTimerRefetchesEverything() {
        assertEquals(FeedPart.entries.toSet(), parts(Live.Event("feed", "post.changed", "x", reconcile = true)))
        assertEquals(FeedPart.entries.toSet(), feedPartsFor(emptyList(), mine))
    }
}
