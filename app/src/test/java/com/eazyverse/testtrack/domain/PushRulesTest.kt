package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which notification a push takes, who it is for, and where a tap on it leads. */
class PushRulesTest {
    private fun slot(
        title: String,
        key: String? = null,
        ref: String = "crew81",
    ) = noteSlot(listOfNotNull("kind" to "crew", "ref" to ref, "title" to title, key?.let { "title_key" to it }).toMap())

    @Test
    fun different_news_about_one_crew_keeps_both_notes() {
        assertNotEquals(
            slot("Miss today too and your app leaves", "push.warning_title"),
            slot("Notes has an update", "push.update_title"),
        )
        assertNotEquals(slot("Notes has an update", "push.update_title"), slot("Maps has an update", "push.update_title"))
        assertNotEquals(slot("Notes is in Crew 81"), slot("Notes has an update"))
    }

    @Test
    fun the_same_words_about_the_same_thing_replace_each_other() {
        assertEquals(slot("Notes has an update", "push.update_title"), slot("Notes has an update", "push.update_title"))
        assertEquals(slot("Notes has an update"), slot("Notes has an update"))
        assertNotEquals(slot("Notes has an update"), slot("Notes has an update", ref = "crew82"))
    }

    @Test
    fun a_later_missed_day_replaces_the_earlier_one_for_its_crew() {
        for (key in listOf("push.missed_day_title", "push.bare_day_title")) {
            assertEquals(slot("Day 2", key), slot("Day 3", key))
            assertNotEquals(slot("Day 2", key), slot("Day 2", key, ref = "crew82"))
        }
    }

    @Test
    fun a_newer_feedback_count_replaces_the_earlier_one() {
        val key = "push.feedback_due_title"
        assertEquals(slot("1 app needs your Play feedback", key, ref = ""), slot("2 apps need your Play feedback", key, ref = ""))
        assertNotEquals(slot("1 app needs your Play feedback", key, ref = ""), slot("3 apps left today", ref = ""))
    }

    @Test
    fun tonights_reminder_replaces_yesterdays_with_or_without_keys() {
        val tonight = slot("3 apps left today", "push.apps_left_title", ref = "")
        assertEquals(tonight, slot("1 app left today", "push.apps_left_title", ref = ""))
        assertEquals(tonight, slot("2 apps left today", ref = ""))
        assertEquals(tonight, slot("1 app left today", ref = ""))
    }

    @Test
    fun a_push_is_dropped_signed_out_or_when_it_names_another_account() {
        assertTrue(pushIsForThisAccount("u1", "u1"))
        assertFalse(pushIsForThisAccount("u2", "u1"))
        assertTrue(pushIsForThisAccount(null, "u1"))
        assertTrue(pushIsForThisAccount("", "u1"))
        assertFalse(pushIsForThisAccount("u2", null))
        assertFalse(pushIsForThisAccount(null, null))
    }

    @Test
    fun a_tap_leads_to_what_the_note_is_about() {
        assertEquals(TapTarget.CrewTab("crew81"), tapTarget("crew", "crew81"))
        assertEquals(TapTarget.CrewTab(), tapTarget("crew", ""))
        assertEquals(TapTarget.CrewTab("crew81", "seat4"), tapTarget("crew", "crew81", "seat4"))
        assertEquals(TapTarget.CrewTab("crew81"), tapTarget("crew", "crew81", ""))
        assertEquals(TapTarget.CrewTab(), tapTarget("private", "test7"))
        // A setup still going, or over without a spot, is not a crew of theirs; a confirmed one is.
        assertEquals(TapTarget.Setup("crew81"), tapTarget("crew", "crew81", "seat4", "volunteer_setup_app_added"))
        assertEquals(TapTarget.Setup("crew81", "s1"), tapTarget("crew", "crew81", event = "volunteer_setup_expired", setupId = "s1"))
        assertEquals(TapTarget.CrewTab("crew81"), tapTarget("crew", "crew81", event = "volunteer_setup_confirmed"))
        assertEquals(TapTarget.CrewTab(), tapTarget("crew", "", event = "volunteer_setup_expired"))
        assertEquals(TapTarget.Invites, tapTarget("invite", "x"))
        assertEquals(TapTarget.Notice, tapTarget("notice", "n1"))
        assertEquals(TapTarget.Review("review9"), tapTarget("feedback", "review9"))
        assertNull(tapTarget("feedback", ""))
        assertNull(tapTarget("admin", "x"))
        assertNull(tapTarget(null, null))
    }
}
