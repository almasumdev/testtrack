package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The how-to video as Remote Config names it: a good value is used whole, and any slip gives the built-in one. */
class HowToVideoTest {
    private fun value(
        id: String = "\"abcdefghi_-\"",
        topics: String = """{"join_group":{"start":5,"length":70}}""",
    ) = """{"id":$id,"topics":$topics}"""

    private fun isDefault(raw: String) = assertEquals(raw, HowToVideo.Default, HowToVideo.of(raw))

    @Test fun `the built-in value reads back`() {
        val video = HowToVideo.of(HowToVideo.DEFAULT_JSON)
        assertEquals("BSmBx1EicRE", video.id)
        assertEquals(13, video.parts.size)
        assertEquals(HowToPart(176, 110), video.parts["take_seat"])
        assertNull(video.parts["volunteer"])
    }

    @Test fun `another video and other times are used`() {
        val video = HowToVideo.of(value())
        val part = video.parts.getValue("join_group")
        assertEquals("https://youtu.be/abcdefghi_-?t=5", video.link(part))
        assertEquals("1:10", part.clock)
        assertNull(video.parts["add_app"])
    }

    @Test fun `no topics at all is no videos`() = assertTrue(HowToVideo.of(value(topics = "{}")).parts.isEmpty())

    @Test fun `what this version does not know is left alone`() {
        val raw = """{"v":2,"id":"abcdefghi_-","topics":{"new_one":{"start":0,"length":9,"title":"x"}}}"""
        assertEquals(mapOf("new_one" to HowToPart(0, 9)), HowToVideo.of(raw).parts)
    }

    @Test fun `bad json gives the built-in video`() =
        listOf("", "  ", "nonsense", "{", "[]", "null", "{}", """{"id":"abcdefghi_-"}""", value(topics = "[]")).forEach(::isDefault)

    @Test fun `a bad id gives the built-in video`() =
        listOf("\"\"", "\"short\"", "\"abcdefghi_-x\"", "\"abcdefghi/-\"", "\"abc?t=1&v=2\"", "\"abcdefghi_-\\n\"", "12345678901", "null")
            .forEach { isDefault(value(id = it)) }

    @Test fun `bad numbers give the built-in video`() =
        listOf(
            """{"start":-1,"length":5}""",
            """{"start":5,"length":0}""",
            """{"start":5,"length":-3}""",
            """{"start":1.5,"length":5}""",
            """{"start":"5","length":5}""",
            """{"start":5}""",
            """{"start":99999999999,"length":5}""",
            """{"start":100000,"length":5}""",
            """{"start":null,"length":5}""",
            "5",
        ).forEach { isDefault(value(topics = """{"join_group":{"start":5,"length":70},"tix":$it}""")) }

    @Test fun `a length reads as a clock`() =
        assertEquals(
            listOf("0:09", "1:00", "2:08"),
            listOf(9, 60, 128).map { HowToPart(0, it).clock },
        )
}
