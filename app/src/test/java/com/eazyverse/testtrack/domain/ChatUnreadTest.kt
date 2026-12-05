package com.eazyverse.testtrack.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** What counts as unread: others' words after the read mark, not stubs, bot news or the reader's own. */
class ChatUnreadTest {
    private fun line(
        id: String,
        seq: Long,
        kind: ChatKind = ChatKind.USER,
        mine: Boolean = false,
        blocked: Boolean = false,
        held: Boolean = false,
    ) = ChatLine(id = id, seq = seq, kind = kind, mine = mine, blocked = blocked, held = held)

    @Test
    fun `blocked and held stubs are not unread`() {
        val lines =
            listOf(
                line("a", 1),
                line("b", 2, blocked = true),
                line("c", 3, held = true),
                line("d", 4, mine = true),
                line("e", 5, kind = ChatKind.BOT),
                line("f", 6, kind = ChatKind.TEAM),
            )
        assertEquals(listOf("a", "f"), ChatThread.unread(lines, 0).map { it.id })
        assertEquals(listOf("f"), ChatThread.unread(lines, 1).map { it.id })
    }
}
