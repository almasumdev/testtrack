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

/** A picture is past its day by the phone's clock too, and a picture still being sent never is. */
class ChatPictureExpiryTest {
    private val now = java.time.Instant.parse("2026-12-05T12:00:00Z")

    @Test
    fun `expired by the server or by the clock`() {
        assertEquals(true, ChatPicture("p", expired = true).expiredAt(now))
        assertEquals(true, ChatPicture("p", expiresAt = now.minusSeconds(1)).expiredAt(now))
        assertEquals(true, ChatPicture("p", expiresAt = now).expiredAt(now))
        assertEquals(false, ChatPicture("p", expiresAt = now.plusSeconds(60)).expiredAt(now))
        assertEquals(false, ChatPicture("p").expiredAt(now))
    }

    @Test
    fun `a picture on its way is not expired`() {
        assertEquals(false, ChatPicture("p", expiresAt = now.minusSeconds(60), local = "file:///x.jpg").expiredAt(now))
    }
}

/** The read mark reaches only what is whole in view: a newest message cut off at the bottom is not read yet. */
class ChatSeenUpToTest {
    // Newest first, as the list is: rows 0 and 1 are messages 9 and 8, row 2 a time line's neighbour 7.
    private val rows: List<ChatRow> =
        listOf(
            ChatRow.Line(ChatLine("m9", seq = 9), first = true),
            ChatRow.Line(ChatLine("m8", seq = 8), first = true),
            ChatRow.Line(ChatLine("m7", seq = 7), first = true),
        )

    @Test
    fun `at the bottom the mark is the whole chat`() {
        assertEquals(null, ChatThread.seenUpTo(rows, listOf(0, 1), firstIndex = 0, firstOffset = 0, slack = 10))
        assertEquals(null, ChatThread.seenUpTo(rows, listOf(0, 1), firstIndex = 0, firstOffset = 10, slack = 10))
    }

    @Test
    fun `a newest message cut off at the bottom is not read`() {
        assertEquals(8L, ChatThread.seenUpTo(rows, listOf(0, 1, 2), firstIndex = 0, firstOffset = 200, slack = 10))
    }

    @Test
    fun `scrolled up the mark is the newest whole message`() {
        assertEquals(8L, ChatThread.seenUpTo(rows, listOf(1, 2), firstIndex = 1, firstOffset = 0, slack = 10))
        assertEquals(7L, ChatThread.seenUpTo(rows, listOf(1, 2), firstIndex = 1, firstOffset = 300, slack = 10))
    }

    @Test
    fun `nothing whole in view reads nothing`() {
        assertEquals(0L, ChatThread.seenUpTo(rows, listOf(1), firstIndex = 1, firstOffset = 300, slack = 10))
        assertEquals(0L, ChatThread.seenUpTo(rows, emptyList(), firstIndex = 0, firstOffset = 0, slack = 10))
    }
}
