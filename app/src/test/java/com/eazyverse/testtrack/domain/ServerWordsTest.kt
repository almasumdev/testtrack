package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.ChatNotifications
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The server's sentences said from their keys, and the English shown where they can't be. */
class ServerWordsTest {
    private val words = EnglishWords()
    private val lines = serverAnswerLines + serverPushLines

    private fun args(vararg values: Pair<String, Any>) =
        JsonObject(
            values.associate { (name, value) ->
                name to if (value is Number) JsonPrimitive(value) else JsonPrimitive(value.toString())
            },
        )

    @Test
    fun a_known_key_is_said_with_its_values() =
        assertEquals("Ledger is full", ServerWords.text("blocked.crew_full", args("crew" to "Ledger")))

    @Test
    fun an_unknown_key_or_none_says_nothing() {
        assertNull(ServerWords.text("nothing.like_this"))
        assertNull(ServerWords.text(""))
        assertNull(ServerWords.text(null))
        assertEquals("As sent", serverText("As sent", "nothing.like_this"))
    }

    @Test
    fun a_missing_value_says_nothing() {
        assertNull(ServerWords.text("blocked.crew_full"))
        assertNull(ServerWords.text("blocked.crew_full", args("app" to "Ledger")))
        assertNull(ServerWords.text("chat.bot_halfway", args("night" to 7)))
        assertNull(ServerWords.text("push.apps_left_title", args()))
    }

    @Test
    fun a_value_of_the_wrong_kind_says_nothing() {
        assertNull(ServerWords.text("blocked.crew_full", args("crew" to 4)))
        assertNull(ServerWords.text("chat.too_long", args("max" to "500")))
        assertNull(ServerWords.text("chat.too_long", args("max" to 1.5)))
        assertNull(ServerWords.text("push.cannot_install_body", args("problem" to "no_such_code")))
        val odd: List<JsonElement> = listOf(JsonPrimitive("text"), JsonObject(mapOf("crew" to JsonObject(emptyMap()))))
        odd.forEach { assertNull(ServerWords.text("blocked.crew_full", it)) }
    }

    @Test
    fun a_count_picks_its_plural() {
        assertEquals("1 app left today", ServerWords.text("push.apps_left_title", args("count" to 1)))
        assertEquals("3 apps left today", ServerWords.text("push.apps_left_title", args("count" to 3)))
    }

    @Test
    fun two_counts_each_take_their_own_plural() =
        assertEquals(
            "Come back 48 hours after your first 1 minute and use it for 1 more.",
            ServerWords.text("review.come_back", args("hours" to 48, "minutes" to 1)),
        )

    @Test
    fun a_report_code_and_a_picked_reason_are_shown_in_the_apps_words() {
        assertEquals("It installs but crashes when it opens", ServerWords.text("push.cannot_install_body", args("problem" to "crashes")))
        assertEquals(
            "Ledger: It crashes when it opens",
            ServerWords.text("push.reported_body", args("crew" to "Ledger", "reason" to "It crashes when it opens")),
        )
    }

    @Test
    fun a_push_reads_its_args_as_text_and_survives_bad_ones() {
        val data = mapOf("title_key" to "push.gift_title", "title_args" to """{"tix":5}""")
        assertEquals("5 tix from the TestTrack team", ServerWords.push(data, "title"))
        assertNull(ServerWords.push(data + ("title_args" to "not json"), "title"))
        assertNull(ServerWords.push(data - "title_args", "title"))
        assertNull(ServerWords.push(data, "body"))
    }

    @Test
    fun the_newest_chat_message_reads_without_the_count() {
        fun body(
            key: String,
            args: String,
        ) = ChatNotifications.chatBody(mapOf("body" to "3 new messages. As sent", "body_key" to key, "body_args" to args), 3)

        assertEquals("Sofia: hi", body("push.chat_many_body", """{"count":3,"name":"Sofia","line":"hi"}"""))
        assertEquals("A developer: hi", body("push.chat_many_body_developer", """{"count":3,"line":"hi"}"""))
        assertEquals("Deleted account sent a picture", body("push.chat_many_picture_body_deleted", """{"count":3}"""))
        assertEquals("Sofia sent a picture", body("push.chat_many_picture_body", """{"count":3,"name":"Sofia"}"""))
        assertEquals("As sent", body("push.chat_many_body", "{}"))
    }

    @Test
    fun every_lines_values_fit_its_string() {
        lines.forEach { (key, line) ->
            val given =
                JsonObject(
                    line.args.associate { arg ->
                        arg.name to
                            when (arg) {
                                is ServerArg.Words, is ServerArg.Phrase -> JsonPrimitive("x")
                                is ServerArg.Problem -> JsonPrimitive("crashes")
                                is ServerArg.Whole, is ServerArg.Amount -> JsonPrimitive(2)
                            }
                    },
                )
            val said = ServerWords.text(key, given)
            assertNotNull(key, said)
            assertEquals(key, false, said!!.contains('%'))
            // Every place in the string is filled, and none is left without a value.
            val raw = if (line.countedBy == null) listOf(words.text(line.id)) else (1..2).map { words.quantity(line.id, it) }
            raw.forEach { form ->
                val places = Regex("%(\\d+)\\$").findAll(form).map { it.groupValues[1].toInt() }.toSet()
                assertEquals(key, (1..line.args.size).toSet(), places)
            }
        }
    }

    @Test
    fun a_name_the_server_gave_is_never_cut() {
        assertEquals("Tania", firstWord("Tania Ahmed", ""))
        assertEquals("Deleted account", firstWord("Deleted account", "name.deleted_account"))
    }

    @Test
    fun no_key_is_listed_twice() = assertEquals(serverAnswerLines.size + serverPushLines.size, lines.size)
}
