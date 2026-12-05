package com.eazyverse.testtrack.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrewLiveNewsTest {
    private val mine = listOf(Crew(id = "c1", name = "Crew", phase = CrewPhase.RUN))

    private fun news(
        channel: String,
        type: String,
        ref: String? = null,
        crews: List<Crew> = mine,
    ) = crewNews(channel, type, ref, crews)

    @Test fun a_counted_visit_on_a_crew_channel_reloads() {
        assertTrue(news("crew:c1", "crew.visit"))
    }

    @Test fun a_visit_type_on_the_own_channel_reloads() {
        assertTrue(news("user:u", "crew.visit", crews = emptyList()))
    }

    @Test fun open_changed_for_one_of_my_crews_reloads() {
        assertTrue(news("feed", "open.changed", "c1"))
    }

    @Test fun open_changed_for_another_crew_is_ignored() {
        assertFalse(news("feed", "open.changed", "other"))
    }

    @Test fun other_feed_news_is_ignored() {
        assertFalse(news("feed", "post.changed", "c1"))
    }
}
