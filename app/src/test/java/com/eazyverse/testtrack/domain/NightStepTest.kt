package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the card about tonight does next, in every state it has. */
class NightStepTest {
    private fun app(
        id: String,
        wait: NightWait? = null,
        asks: Boolean = false,
        dueDay: Int = 7,
        asksLater: Boolean = false,
        locks: Boolean = false,
    ) = NightApp(id, wait, asks, asksLater, dueDay, locks)

    private fun apps(
        count: Int,
        from: String,
        wait: NightWait? = null,
        asks: Boolean = false,
        dueDay: Int = 7,
    ) = List(count) { app("$from$it", wait, asks, dueDay) }

    private fun crew(
        day: Int,
        apps: List<NightApp>,
        id: String = "c1",
        lastNight: Int = 14,
    ) = NightCrew(id, day, lastNight, apps)

    private fun step(
        day: Int,
        vararg apps: NightApp,
    ) = nightStep(listOf(crew(day, apps.toList())))

    @Test
    fun `nights 1 to 5 run the tests and ask in a quiet row`() {
        (1..5).forEach { day ->
            val step = nightStep(listOf(crew(day, apps(14, "a", NightWait.READY, asks = true))))
            assertEquals(NightMain.RUN, step.main)
            assertEquals(14, step.ids.size)
            val ask = step.ask!!
            assertEquals("night $day", AskLook.QUIET, ask.look)
            assertEquals(14, ask.count)
            assertEquals(7, ask.night)
            assertFalse(ask.main)
        }
    }

    @Test
    fun `once tonight's tests are done the ask is the card's button`() {
        val step = nightStep(listOf(crew(3, apps(14, "a", asks = true))))
        assertEquals(NightMain.FEEDBACK, step.main)
        assertEquals(AskLook.CLEAR, step.ask!!.look)
        assertTrue(step.ask!!.main)
    }

    @Test
    fun `nights 6 and 7 are amber, second to the tests and first once they are done`() {
        listOf(6 to FeedbackTime.TOMORROW, 7 to FeedbackTime.TONIGHT).forEach { (day, time) ->
            val left = step(day, app("a", NightWait.READY, asks = true), app("b", asks = true))
            assertEquals(NightMain.RUN, left.main)
            assertEquals(AskLook.SOON, left.ask!!.look)
            assertEquals(time, left.ask!!.time)
            assertFalse(left.ask!!.main)
            val done = step(day, app("a", asks = true), app("b", asks = true))
            assertEquals(AskLook.SOON, done.ask!!.look)
            assertTrue(done.ask!!.main)
        }
    }

    @Test
    fun `from night 7 to 8 the same apps turn from tests to feedback`() {
        fun tonight(day: Int) =
            nightStep(
                listOf(crew(day, apps(9, "late", if (day > 7) NightWait.FEEDBACK else NightWait.READY, asks = true))),
            )
        val seventh = tonight(7)
        assertEquals(NightMain.RUN, seventh.main)
        assertEquals(AskLook.SOON, seventh.ask!!.look)
        assertEquals(0, seventh.ask!!.late)
        val eighth = tonight(8)
        assertEquals(NightMain.FEEDBACK, eighth.main)
        assertEquals(AskLook.LATE, eighth.ask!!.look)
        assertEquals(9, eighth.ask!!.late)
        assertTrue(eighth.ask!!.main)
    }

    @Test
    fun `tests that can run stay first beside late ones`() {
        val step = nightStep(listOf(crew(8, apps(5, "a", NightWait.READY) + apps(9, "late", NightWait.FEEDBACK, asks = true))))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(5, step.ids.size)
        assertEquals(AskLook.LATE, step.ask!!.look)
        assertEquals(9, step.ask!!.count)
        assertFalse(step.ask!!.main)
    }

    @Test
    fun `some late and some not are all asked for, and the late ones counted`() {
        val step = step(8, app("late", NightWait.FEEDBACK, asks = true), app("joined", asks = true, dueDay = 9))
        assertEquals(AskLook.LATE, step.ask!!.look)
        assertEquals(2, step.ask!!.count)
        assertEquals(1, step.ask!!.late)
    }

    @Test
    fun `feedback pictures on their way keep the button busy, and once in the tests are back`() {
        val going = nightStep(listOf(crew(8, apps(9, "a", NightWait.SENDING_FEEDBACK))))
        assertEquals(NightMain.SENDING_FEEDBACK, going.main)
        assertEquals(9, going.ids.size)
        assertNull(going.ask)
        val back = nightStep(listOf(crew(8, apps(9, "a", NightWait.READY))))
        assertEquals(NightMain.RUN, back.main)
        assertNull(back.ask)
    }

    @Test
    fun `while some feedback is still to write, what is on its way is only said`() {
        val step = step(8, app("sent", NightWait.SENDING_FEEDBACK), app("late", NightWait.FEEDBACK, asks = true))
        assertEquals(NightMain.FEEDBACK, step.main)
        assertEquals(NightMain.SENDING_FEEDBACK, step.going)
        assertEquals(1, step.goingCount)
    }

    @Test
    fun `an app to install holds its crew and comes before feedback`() {
        val step =
            nightStep(
                listOf(
                    crew(
                        8,
                        apps(9, "late", NightWait.FEEDBACK, asks = true) +
                            List(2) { app("gone$it", NightWait.INSTALL, asksLater = true, locks = true) },
                    ),
                ),
            )
        assertEquals(NightMain.INSTALL, step.main)
        assertEquals(listOf("gone0", "gone1"), step.ids)
        assertEquals("one run then covers the late ones and these", 11, step.thenAsks)
        assertEquals(AskLook.LATE, step.ask!!.look)
        assertFalse(step.ask!!.main)
    }

    @Test
    fun `before anything is late, installing opens the whole night`() {
        val missing = List(2) { app("g$it", NightWait.INSTALL, asksLater = true, locks = true) }
        val step = nightStep(listOf(crew(3, apps(12, "a", NightWait.READY, asks = true) + missing)))
        assertEquals(NightMain.INSTALL, step.main)
        assertEquals(14, step.thenRuns)
        assertEquals(0, step.thenAsks)
        assertEquals(AskLook.QUIET, step.ask!!.look)
    }

    @Test
    fun `an app that may be skipped does not hold the others`() {
        val step = step(3, app("a", NightWait.READY), app("gone", NightWait.INSTALL))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(listOf("a"), step.ids)
    }

    @Test
    fun `each other reason has its own button, in this order`() {
        val waits =
            listOf(
                NightWait.PICTURE to NightMain.PICTURES,
                NightWait.INSTALL to NightMain.INSTALL,
                NightWait.UPDATE to NightMain.UPDATE,
                NightWait.PLAY_COPY to NightMain.PLAY_COPY,
                NightWait.NOT_SENT to NightMain.SEND_AGAIN,
                NightWait.FEEDBACK to NightMain.FEEDBACK,
                NightWait.SENDING_FEEDBACK to NightMain.SENDING_FEEDBACK,
                NightWait.SENDING to NightMain.SENDING,
            )
        waits.forEachIndexed { i, (_, main) ->
            val rest = waits.drop(i).map { (wait, _) -> app(wait.name, wait, asks = wait == NightWait.FEEDBACK) }
            assertEquals(main, step(8, *rest.toTypedArray()).main)
        }
    }

    @Test
    fun `a missing picture beside ready tests is part of the same run`() {
        val step = step(3, app("a", NightWait.READY), app("b", NightWait.PICTURE))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(2, step.ids.size)
    }

    @Test
    fun `no button once nothing is owed`() {
        val step = nightStep(listOf(crew(9, apps(14, "a"))))
        assertEquals(NightMain.DONE, step.main)
        assertNull(step.ask)
        assertEquals(NightMain.DONE, nightStep(emptyList()).main)
    }

    @Test
    fun `while anything is owed there is always a button`() {
        NightWait.entries.forEach { one ->
            NightWait.entries.forEach { two ->
                fun of(
                    id: String,
                    wait: NightWait,
                ) = app(id, wait, asks = wait == NightWait.FEEDBACK, locks = wait == NightWait.INSTALL)
                val step = step(8, of("one", one), of("two", two))
                assertNotEquals("$one and $two", NightMain.DONE, step.main)
                assertTrue("$one and $two", step.ids.isNotEmpty())
            }
        }
    }

    // ------------------------------------------------------------------ several crews

    @Test
    fun `a held crew does not hold the other`() {
        val held = crew(8, listOf(app("gone", NightWait.INSTALL, locks = true), app("a", NightWait.READY)))
        val open = crew(3, listOf(app("b", NightWait.READY)), id = "c2")
        val step = nightStep(listOf(held, open))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(listOf("b"), step.ids)
    }

    @Test
    fun `two crews add up, and the soonest by its own calendar decides the look`() {
        // Night 9 of a crew it joined late, due on its 10th; the other is on night 2, due on the 7th.
        val near = crew(9, apps(3, "near", asks = true, dueDay = 10), id = "near")
        val far = crew(2, apps(5, "far", NightWait.READY, asks = true), id = "far")
        val step = nightStep(listOf(far, near))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(8, step.ask!!.count)
        assertEquals(AskLook.SOON, step.ask!!.look)
        assertEquals(FeedbackTime.TOMORROW, step.ask!!.time)
        assertEquals("near", step.ask!!.crewId)
        assertEquals(10, step.ask!!.night)
    }

    @Test
    fun `one crew late and one ready run first and ask in amber`() {
        val late = crew(8, apps(9, "late", NightWait.FEEDBACK, asks = true), id = "late")
        val ready = crew(4, apps(6, "ready", NightWait.READY, asks = true), id = "ready")
        val step = nightStep(listOf(late, ready))
        assertEquals(NightMain.RUN, step.main)
        assertEquals(6, step.ids.size)
        assertEquals(15, step.ask!!.count)
        assertEquals(9, step.ask!!.late)
        assertEquals("late", step.ask!!.crewId)
    }

    // ------------------------------------------------------------------ the nights

    @Test
    fun `feedback due on the last night is never late`() {
        assertEquals(FeedbackTime.RUN_END, feedbackTime(day = 14, dueDay = 14, lastNight = 14))
        assertEquals(FeedbackTime.RUN_END, feedbackTime(day = 13, dueDay = 16, lastNight = 14))
        assertEquals(FeedbackTime.RUN_END, feedbackTime(day = 3, dueDay = 0, lastNight = 14))
        assertEquals(AskLook.QUIET, step(13, app("a", NightWait.READY, asks = true, dueDay = 14)).ask!!.look)
    }

    @Test
    fun `a longer run and another due night count as the crew has them`() {
        assertEquals(FeedbackTime.TONIGHT, feedbackTime(day = 14, dueDay = 14, lastNight = 20))
        assertEquals(FeedbackTime.LATE, feedbackTime(day = 15, dueDay = 14, lastNight = 20))
        assertEquals(FeedbackTime.LATER, feedbackTime(day = 7, dueDay = 9, lastNight = 14))
    }

    @Test
    fun `due nights win over the end of a run`() {
        val end = crew(13, listOf(app("end", asks = true, dueDay = 14)), id = "end")
        val week = crew(4, listOf(app("week", asks = true)), id = "week")
        assertEquals("week", nightStep(listOf(end, week)).ask!!.crewId)
    }
}
