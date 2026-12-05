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

/** The jump pill counts what others wrote after the newest message held when the reader left the bottom. */
class ChatJumpCountTest {
    private fun line(
        id: String,
        seq: Long,
        mine: Boolean = false,
        send: SendState = SendState.SENT,
    ) = ChatLine(id = id, seq = seq, mine = mine, send = send)

    @Test
    fun `newest seq ignores lines the server does not have`() {
        val lines = listOf(line("a", 4), line("b", 7), line("q", 0, mine = true, send = SendState.QUEUED))
        assertEquals(7L, ChatThread.newestSeq(lines))
        assertEquals(0L, ChatThread.newestSeq(emptyList()))
    }

    @Test
    fun `only others' new messages count, not own or queued ones`() {
        val left = 7L
        val lines =
            listOf(
                line("a", 7),
                line("b", 8),
                line("c", 9, mine = true),
                line("d", 10),
                line("q", 0, mine = true, send = SendState.QUEUED),
            )
        assertEquals(listOf("b", "d"), ChatThread.unread(lines, left).map { it.id })
    }
}
