package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatMention
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.QueuedChat
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/** Which failures wait in the offline queue and which are shown on the bubble, and what the outbox keeps. */
class ChatQueueTest {
    private fun refusal(
        status: Int,
        code: String = "x",
    ) = ApiError(status, code, "said")

    @Test
    fun `no connection and timeouts wait in the queue`() {
        assertTrue(IOException("no route").sendIsTransient())
        assertTrue(SocketTimeoutException().sendIsTransient())
    }

    @Test
    fun `a server that is down or slowing us down waits too`() {
        assertTrue(refusal(500).sendIsTransient())
        assertTrue(refusal(503).sendIsTransient())
        assertTrue(refusal(408).sendIsTransient())
        assertTrue(refusal(429, "rate_limited").sendIsTransient())
        assertTrue(refusal(0).sendIsTransient())
    }

    @Test
    fun `refusals are shown on the bubble, not queued`() {
        assertFalse(refusal(429, "chat_limit").sendIsTransient())
        assertFalse(refusal(403, "not_allowed").sendIsTransient())
        assertFalse(refusal(403, "chat_paused").sendIsTransient())
        assertFalse(refusal(409, "chat_closed").sendIsTransient())
        assertFalse(refusal(410, "chat_gone").sendIsTransient())
        assertFalse(refusal(422, "link_not_allowed").sendIsTransient())
        assertFalse(refusal(507, "storage_full").sendIsTransient())
        assertFalse(PictureLost().sendIsTransient())
        assertFalse(IllegalStateException().sendIsTransient())
    }

    @Test
    fun `a queued message keeps its id and words through the file`() {
        val item =
            QueuedChat(
                id = "m1",
                text = "hi @[seat:s1]",
                mentions = listOf(ApiChatMention("member", "s1", "Sam")),
                pictureId = "p1",
                pictureUri = "file:///x/p1.jpg",
                at = 5,
                failed = true,
                error = "No messages left today.",
            )
        val back = Api.json.decodeFromString<QueuedChat>(Api.json.encodeToString(item))
        assertEquals(item, back)
    }
}
