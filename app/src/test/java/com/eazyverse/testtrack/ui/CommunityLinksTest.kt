package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.EnglishWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The About page's community block says only what its links hold, and its stars go where the studio's rule says. */
class CommunityLinksTest {
    private val words = EnglishWords()

    private fun link(use: CommunityUse) = CommunityLink(null, null, "", "https://example.com", use)

    @Test
    fun `only links with an address are shown`() {
        assertEquals(listOf("WhatsApp", "Facebook", "Telegram", "GitHub"), COMMUNITY.map { it.label })
        assertTrue(COMMUNITY.none { it.url.isBlank() })
    }

    @Test
    fun `every place opens through our own website, only the code is on GitHub`() {
        assertEquals(
            listOf(
                "https://eazyverse.com/testtrack/community/whatsapp",
                "https://eazyverse.com/testtrack/community/facebook",
                "https://eazyverse.com/testtrack/community/telegram",
                "https://github.com/almasumdev/testtrack",
            ),
            COMMUNITY.map { it.url },
        )
    }

    @Test
    fun `the line names what the shown links hold and nothing else`() {
        assertEquals("Ask other members or read the code.", communityLine(COMMUNITY))
        assertEquals(
            "Ask other members or read the code.",
            communityLine(listOf(CommunityUse.ASK, CommunityUse.ASK, CommunityUse.CODE).map(::link)),
        )
        assertEquals("", communityLine(listOf(link(CommunityUse.CODE))))
    }

    @Test
    fun `only the fifth star opens Play, unless there is no mail app`() {
        assertEquals(listOf(5), (1..5).filter { ratingOpensPlay(it, canMail = true) })
        assertEquals((1..5).toList(), (1..5).filter { ratingOpensPlay(it, canMail = false) })
        assertFalse(ratingOpensPlay(4, canMail = true))
    }
}
