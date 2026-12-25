package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The About page's community block says only what its links hold, and its stars go where the studio's rule says. */
class CommunityLinksTest {
    private val words = EnglishWords()

    private fun link(use: String) =
        CommunityLink(null, null, "", "https://example.com", use, useFirst = use.replaceFirstChar(Char::uppercase))

    @Test
    fun `only links with an address are shown`() {
        assertEquals(listOf("WhatsApp group", "GitHub"), COMMUNITY.map { it.label })
        assertTrue(COMMUNITY.none { it.url.isBlank() })
    }

    @Test
    fun `the line names what the shown links hold and nothing else`() {
        assertEquals("Ask other members or read the code.", communityLine(COMMUNITY))
        assertEquals("Read the code.", communityLine(listOf(link("read the code"))))
        assertEquals("Ask, listen, or read.", communityLine(listOf("ask", "ask", "listen", "read").map(::link)))
    }

    @Test
    fun `only the fifth star opens Play, unless there is no mail app`() {
        assertEquals(listOf(5), (1..5).filter { ratingOpensPlay(it, canMail = true) })
        assertEquals((1..5).toList(), (1..5).filter { ratingOpensPlay(it, canMail = false) })
        assertFalse(ratingOpensPlay(4, canMail = true))
    }
}
