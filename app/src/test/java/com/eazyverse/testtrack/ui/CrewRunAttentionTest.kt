package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import org.junit.Assert.*
import org.junit.Test

class CrewRunAttentionTest {
    private val words = EnglishWords()

    private val app = CrewApp("ready", "Demo", "demo.app", "Tester")
    private val actions = CrewActions({}, {}, {}, {}, {}, {}, localVersion = { 1L })

    @Test fun ready_and_settled_apps_do_not_create_an_update() {
        assertNull(crewRunAttention(listOf(app, app.copy(id = "done", done = true), app.copy(id = "report", reported = true)), actions))
    }

    @Test fun a_grace_update_stays_ready() {
        assertNull(crewRunAttention(listOf(app.copy(versionCode = 2, updateRequired = false)), actions))
    }

    @Test fun late_feedback_is_asked_for_in_the_card_about_tonight() {
        assertNull(crewRunAttention(listOf(app, app.copy(id = "late", feedbackLate = true)), actions))
    }

    @Test fun required_updates_keep_the_actual_apps_for_the_picker() {
        val apps =
            listOf(
                app.copy(id = "one", versionCode = 2, updateRequired = true),
                app.copy(id = "two", versionCode = 3, updateRequired = true),
            )
        val note = crewRunAttention(apps + apps, actions)!!
        assertEquals(apps, note.apps)
        assertEquals("2 apps need an update", note.title)
    }

    @Test fun with_late_feedback_beside_it_only_the_update_is_named() {
        val feedback = app.copy(id = "late", feedbackLate = true)
        val update = app.copy(id = "old", versionCode = 2, updateRequired = true)
        assertEquals(listOf(update), crewRunAttention(listOf(app, feedback, update), actions)!!.apps)
    }
}
