package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.RoundStore
import com.eazyverse.testtrack.domain.StopEnd
import com.eazyverse.testtrack.domain.StopResult
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NightRoundWordsTest {
    private val words = EnglishWords()

    private val zone = ZoneId.of("Asia/Dhaka")

    private fun at(
        day: Int,
        hour: Int,
        minute: Int = 0,
    ) = LocalDateTime
        .of(2026, 11, day, hour, minute)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun same_local_date_is_the_same_night() {
        assertFalse(isNewNight(at(22, 21), at(22, 23, 59), zone))
    }

    @Test
    fun past_local_midnight_is_a_new_night() {
        assertTrue(isNewNight(at(22, 23, 50), at(23, 0, 5), zone))
    }

    @Test
    fun a_round_with_no_start_is_never_a_new_night() {
        assertFalse(isNewNight(0L, at(23, 12), zone))
    }

    @Test
    fun nothing_is_said_when_every_app_counted_with_its_picture() {
        val stop = RoundStore.Stop("s1", "com.a", "A")
        assertNull(lastSnack(RoundStore.Round(listOf(stop), 0, 5L)))
    }

    @Test
    fun last_word_names_missing_pictures_instead_of_done() {
        assertEquals("Counted, but 1 picture is missing. Add it from its row.", roundLastWord(emptyList(), 1))
        assertEquals("Counted, but 3 pictures are missing. Add them from their rows.", roundLastWord(emptyList(), 3))
    }

    @Test
    fun last_word_keeps_the_skipped_line_and_adds_missing_pictures() {
        assertEquals(
            "1 app skipped. Update it first. 2 pictures are missing. Add them from their rows.",
            roundLastWord(listOf("Update it first."), 2),
        )
    }

    @Test
    fun a_stored_round_keeps_its_held_mark_and_missing_count() {
        val stop = RoundStore.Stop("s1", "com.a", "A")
        val round = RoundStore.Round(listOf(stop), 0, 5L, recordedIndex = 0, noPicture = 2)
        val json = Json { ignoreUnknownKeys = true }
        val back = json.decodeFromString(RoundStore.Round.serializer(), json.encodeToString(RoundStore.Round.serializer(), round))
        assertEquals(0, back.recordedIndex)
        assertEquals(2, back.noPicture)
        // A round saved by an older build has neither.
        val old = json.decodeFromString(RoundStore.Round.serializer(), """{"stops":[],"index":0,"since":1}""")
        assertEquals(-1, old.recordedIndex)
        assertEquals(0, old.noPicture)
    }

    @Test
    fun a_stored_round_keeps_how_each_app_ended() {
        val stop = RoundStore.Stop("s1", "com.a", "A", pictureOnly = true)
        val ended = RoundStore.Ended.of(StopResult("A", StopEnd.NOT_SAVED, "Offline", 12_000L), 0)
        val round = RoundStore.Round(listOf(stop), 0, 5L, ended = listOf(ended))
        val json = Json { ignoreUnknownKeys = true }
        val back = json.decodeFromString(RoundStore.Round.serializer(), json.encodeToString(RoundStore.Round.serializer(), round))
        assertTrue(back.stops.single().pictureOnly)
        assertEquals(StopResult("A", StopEnd.NOT_SAVED, "Offline", 12_000L), back.ended.single().result())
    }

    @Test
    fun an_app_result_from_an_older_build_has_no_stop_index() {
        val json = Json { ignoreUnknownKeys = true }
        val old =
            json.decodeFromString(
                RoundStore.Round.serializer(),
                """{"stops":[],"index":2,"since":1,"ended":[{"label":"A","end":"COUNTED"}]}""",
            )
        val ended = old.ended.single()
        assertEquals(-1, ended.index)
        assertEquals(StopEnd.COUNTED, ended.result().end)
    }

    @Test
    fun a_round_from_an_older_build_loads_with_no_results_and_full_visits() {
        val json = Json { ignoreUnknownKeys = true }
        val old =
            json.decodeFromString(
                RoundStore.Round.serializer(),
                """{"stops":[{"seatId":"s1","packageName":"com.a","label":"A"}],"index":0,"since":1}""",
            )
        assertTrue(old.ended.isEmpty())
        assertFalse(old.stops.single().pictureOnly)
    }

    @Test
    fun an_end_this_build_does_not_know_reads_as_broke() {
        assertEquals(StopEnd.BROKE, RoundStore.Ended("A", "SOMETHING_NEW").result().end)
    }

    private fun result(
        end: StopEnd,
        reason: String = "",
    ) = StopResult("Steps", end, reason)

    @Test
    fun `each app that did not count has its own line`() {
        assertEquals("Steps isn't on this phone.", stopLine(result(StopEnd.NOT_INSTALLED)))
        assertEquals("Steps didn't open.", stopLine(result(StopEnd.NOT_OPENED)))
        assertEquals("Steps wasn't saved. Open it again when you're online.", stopLine(result(StopEnd.NOT_SAVED)))
        assertEquals("You skipped Steps.", stopLine(result(StopEnd.SKIPPED)))
        assertEquals("Something went wrong with Steps. It was skipped.", stopLine(result(StopEnd.BROKE)))
    }

    @Test
    fun `a counted, refused or short app has no line of its own`() {
        listOf(StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE, StopEnd.REFUSED, StopEnd.SHORT).forEach {
            assertNull("$it", stopLine(result(it)))
        }
    }

    @Test
    fun `the round-level lines are the plan's words`() {
        assertEquals("Stopped at Steps. Tap Open all to go on.", stoppedAtLine("Steps"))
        assertEquals("Screen sharing stopped. Tap Open all to go on.", SCREEN_SHARING_STOPPED_LINE)
        assertEquals("Usage access is off. Turn it on, then tap Open all.", USAGE_OFF_LINE)
        assertEquals("Apps aren't opening from the timer. Tap Open all to try again.", NOT_OPENING_LINE)
    }

    @Test
    fun `results that all counted say nothing`() {
        assertNull(lastSnack(emptyList<StopResult>()))
        assertNull(lastSnack(listOf(result(StopEnd.COUNTED), result(StopEnd.COUNTED))))
    }

    @Test
    fun `results keep today's refused and missing picture lines`() {
        assertEquals(
            "1 app skipped. Update Steps first.",
            lastSnack(listOf(result(StopEnd.COUNTED), result(StopEnd.REFUSED, "Update Steps first.")))?.text,
        )
        assertEquals(
            "Counted, but 2 pictures are missing. Add them from their rows.",
            lastSnack(listOf(result(StopEnd.COUNTED_NO_PICTURE), result(StopEnd.COUNTED_NO_PICTURE)))?.text,
        )
        assertEquals(
            "1 app skipped. Update Steps first. 1 picture is missing. Add it from its row.",
            lastSnack(listOf(result(StopEnd.REFUSED, "Update Steps first."), result(StopEnd.COUNTED_NO_PICTURE)))?.text,
        )
    }

    @Test
    fun `a problem app is said before the refused and missing lines`() {
        assertEquals("Steps didn't open.", lastSnack(listOf(result(StopEnd.NOT_OPENED)))?.text)
        assertEquals(
            "You skipped Steps. Counted, but 1 picture is missing. Add it from its row.",
            lastSnack(listOf(result(StopEnd.COUNTED_NO_PICTURE), result(StopEnd.SKIPPED)))?.text,
        )
    }

    @Test
    fun `only the first problem app is said`() {
        val first = StopResult("A", StopEnd.NOT_INSTALLED)
        val second = StopResult("B", StopEnd.BROKE)
        assertEquals("A isn't on this phone.", lastSnack(listOf(first, second))?.text)
    }

    @Test
    fun `a short visit is said when it happens and not again in the last line`() {
        assertNull(lastSnack(listOf(result(StopEnd.SHORT))))
    }

    private fun ended(vararg ends: StopEnd) = ends.mapIndexed { i, e -> RoundStore.Ended("App $i", e.name, index = i) }

    @Test
    fun `the own app adds nothing to the round's last word`() {
        val stops = listOf(RoundStore.Stop("s1", "com.a", "A"), RoundStore.Stop("me", "com.me", "Mine", own = true))
        val ownGone = RoundStore.Round(stops, 1, 5L, ended = ended(StopEnd.COUNTED, StopEnd.NOT_INSTALLED))
        assertNull(lastLine(ownGone))
        val ownNoPicture = RoundStore.Round(stops, 1, 5L, ended = ended(StopEnd.COUNTED, StopEnd.COUNTED_NO_PICTURE))
        assertNull(lastLine(ownNoPicture))
        // A crew app's own missing picture is still said.
        val theirs = RoundStore.Round(stops, 1, 5L, ended = ended(StopEnd.COUNTED_NO_PICTURE, StopEnd.COUNTED))
        assertEquals("Counted, but 1 picture is missing. Add it from its row.", lastLine(theirs)?.text)
    }

    @Test
    fun `the control counts the crew apps only, the own app left out`() {
        val stops =
            listOf(
                RoundStore.Stop("s1", "com.a", "A"),
                RoundStore.Stop("s2", "com.b", "B"),
                RoundStore.Stop("me", "com.me", "Mine", own = true),
            )
        val first = RoundStore.Round(stops, 0, 5L)
        assertEquals(2, first.crewTotal)
        assertEquals(0, first.crewIndex)
        assertEquals(1, first.crewLeft)
        // The last crew app is 2/2 with nothing left to test, though the own app still follows it.
        val last = first.copy(index = 1)
        assertEquals(2, last.crewTotal)
        assertEquals(1, last.crewIndex)
        assertEquals(0, last.crewLeft)
        // With no own app the counts are the round's own.
        val plain = RoundStore.Round(stops.take(2), 1, 5L)
        assertEquals(2, plain.crewTotal)
        assertEquals(0, plain.crewLeft)
    }

    @Test
    fun `cutting the last crew app says the round's last word, not a stop`() {
        val stops = listOf(RoundStore.Stop("s1", "com.a", "A"), RoundStore.Stop("me", "com.me", "Mine", own = true))
        val round = RoundStore.Round(stops, 0, 5L, ended = ended(StopEnd.COUNTED))
        assertNull(cutLine(stops[0], StopResult("A", StopEnd.COUNTED), round, round.crewLeft))
    }

    @Test
    fun `a saved round from before the own mark still loads, with no own app`() {
        val old = """{"stops":[{"seatId":"s1","packageName":"com.a","label":"A"}],"index":0,"since":1}"""
        val round = Json { ignoreUnknownKeys = true }.decodeFromString(RoundStore.Round.serializer(), old)
        assertFalse(round.stops.single().own)
        assertTrue(round.stops.single().pictured)
        assertFalse(RoundStore.Stop("me", "com.me", "Mine", own = true).pictured)
        assertFalse(RoundStore.Stop("s", "com.a", "A", privateTestId = "p1").pictured)
    }
}
