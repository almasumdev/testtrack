package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.domain.installShortLabel
import com.eazyverse.testtrack.net.ApiMyPost
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A request's reports read from a server before the install hold, and from one that sends it. */
class CircleWireTest {
    private val words = EnglishWords()

    private val json = Json { ignoreUnknownKeys = true }

    private fun post(
        reports: String = "[]",
        paused: Boolean = false,
        extra: String = "",
    ) = json.decodeFromString<ApiMyPost>(
        """{"id":"p1","app_name":"Nikosh","unlisted_at":${if (paused) "\"2026-12-05T10:00:00+00:00\"" else "null"},""" +
            """"reports":$reports$extra}""",
    )

    private val oldReports =
        """[{"reason":"stuck_install","label":"Install is greyed out or stuck on pending","note":"","at":"2026-12-05T09:00:00+00:00"},""" +
            """{"reason":"other","label":"Something else","note":"No Install button","at":"2026-12-05T09:30:00+00:00"}]"""

    @Test fun `an older server's request counts every report as open and pauses at two`() {
        val r = requestOf(post(reports = oldReports))
        assertEquals(2, r.reports.size)
        assertEquals(2, r.openReports)
        assertEquals(2, r.reportsToPause)
        assertTrue(r.reports.all { it.open })
        assertFalse(r.unlisted)
        assertTrue(r.canFix)
    }

    @Test fun `an older server's paused request can be fixed, and a clean one cannot`() {
        assertTrue(requestOf(post(reports = oldReports, paused = true)).canFix)
        assertFalse(requestOf(post()).canFix)
    }

    @Test fun `an older server's chips use the local short labels`() {
        val r = requestOf(post(reports = oldReports))
        assertEquals("Stuck on pending", r.reports[0].shortLabel)
        assertEquals("Something else", r.reports[1].shortLabel)
        assertEquals("Install is greyed out or stuck on pending", r.reports[0].label)
    }

    @Test fun `the new fields are read when the server sends them`() {
        val r =
            requestOf(
                post(
                    extra = ""","open_reports":1,"reports_to_pause":3""",
                    reports =
                        """[{"reason":"crashes","label":"It crashes","short_label":"Crashes","open":false,"note":""},""" +
                            """{"reason":"sign_in","label":"Sign-in fails","short_label":"No sign-in","open":true,"note":"n"}]""",
                ),
            )
        assertEquals(1, r.openReports)
        assertEquals(3, r.reportsToPause)
        assertEquals(listOf("Crashes when it opens", "Sign-in doesn't work"), r.reports.map { it.shortLabel })
        assertEquals(listOf(false, true), r.reports.map { it.open })
        assertEquals(listOf("n"), r.openReportList.map { it.note })
        assertTrue(r.canFix)
    }

    @Test fun `no open reports and not paused is nothing to fix, a closed request never`() {
        assertFalse(requestOf(post(extra = ""","open_reports":0,"reports_to_pause":3""")).canFix)
        assertFalse(requestOf(post(extra = ""","open_reports":2,"closed":true""")).canFix)
    }

    @Test fun `a short label from the server wins, then the local one, then the full label`() {
        assertEquals("Stuck on pending", installShortLabel("stuck_install", "Long words", "Mine"))
        assertEquals("Mine", installShortLabel("a_new_reason", "Long words", "Mine"))
        assertEquals("Stuck on pending", installShortLabel("stuck_install", "Long words"))
        assertEquals("Long words", installShortLabel("a_new_reason", "Long words"))
    }
}
