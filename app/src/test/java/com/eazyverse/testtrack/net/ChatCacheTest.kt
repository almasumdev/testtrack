package com.eazyverse.testtrack.net

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The kept crew chats: newest 200, merged by id, versioned, and gone with the session. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChatCacheTest {
    private fun msg(
        seq: Long,
        text: String = "m$seq",
        deleted: Boolean = false,
    ) = ApiChatMessage(id = "id$seq", seq = seq, rev = seq, text = text, deleted = deleted)

    @Before fun signIn() {
        val app = RuntimeEnvironment.getApplication()
        ApiSession.load(app)
        ApiCache.load(app)
        ApiSession.clear()
        ApiSession.remember(Tokens("access", "refresh", 900))
    }

    @After fun cleanUp() = ApiSession.clear()

    @Test fun keepsTheNewest200AndSaysThereIsMore() {
        val all = (1L..250L).map { msg(it) }.shuffled()
        ChatCache.write("c1", ChatSnapshot(rev = 9, messages = all), ApiSession.generation)
        val got = ChatCache.read("c1")!!
        assertEquals(200, got.messages.size)
        assertEquals(51L, got.messages.first().seq)
        assertEquals(250L, got.messages.last().seq)
        assertTrue(got.moreBefore)
        assertEquals(9L, got.rev)
    }

    @Test fun smallChatKeepsMoreBeforeAsGiven() {
        ChatCache.write("c1", ChatSnapshot(messages = listOf(msg(1), msg(2))), ApiSession.generation)
        val got = ChatCache.read("c1")!!
        assertEquals(2, got.messages.size)
        assertFalse(got.moreBefore)
    }

    @Test fun roundTripsPeopleBlockedAndPictureMetadata() {
        val pic = ApiChatMessage(id = "p", seq = 1, picture = ApiChatPicture(id = "pic", width = 3, height = 4))
        val snap =
            ChatSnapshot(
                people = listOf(ApiChatPerson(seatId = "s1", ownerName = "Ann")),
                messages = listOf(pic),
                blocked = listOf("u9"),
                canPost = true,
            )
        ChatCache.write("c1", snap, ApiSession.generation)
        assertEquals(snap, ChatCache.read("c1"))
    }

    @Test fun versionMismatchReadsAsNone() {
        ApiCache.write("/chat/c1", """{"v":999,"rev":5}""", ApiSession.generation)
        assertNull(ChatCache.read("c1"))
        ApiCache.write("/chat/c1", "not json", ApiSession.generation)
        assertNull(ChatCache.read("c1"))
    }

    @Test fun signOutAndEndedSessionWritesAreGone() {
        val old = ApiSession.generation
        ChatCache.write("c1", ChatSnapshot(messages = listOf(msg(1))), old)
        assertNotNull(ChatCache.read("c1"))
        ApiSession.clear()
        ApiCache.clear()
        ApiSession.remember(Tokens("next", "next", 900))
        assertNull(ChatCache.read("c1"))
        ChatCache.write("c1", ChatSnapshot(messages = listOf(msg(1))), old)
        assertNull(ChatCache.read("c1"))
    }

    @Test fun dropAndKeepOnly() {
        val g = ApiSession.generation
        listOf("a", "b", "c").forEach { ChatCache.write(it, ChatSnapshot(messages = listOf(msg(1))), g) }
        ChatCache.drop("a", g)
        assertNull(ChatCache.read("a"))
        ChatCache.keepOnly(setOf("b"), g)
        assertNotNull(ChatCache.read("b"))
        assertNull(ChatCache.read("c"))
    }

    @Test fun mergeReplacesByIdAndSortsBySeq() {
        val current = listOf(msg(1), msg(2, "hello"), msg(3))
        val stub = msg(2, text = "", deleted = true).copy(rev = 10)
        val merged = ChatCache.mergeWire(current, listOf(msg(5), stub, msg(4)), reset = false)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), merged.map { it.seq })
        assertTrue(merged[1].deleted)
        assertEquals("", merged[1].text)
        assertEquals(10L, merged[1].rev)
    }

    @Test fun resetReplacesEverything() {
        val merged = ChatCache.mergeWire(listOf(msg(1), msg(2)), listOf(msg(7), msg(6)), reset = true)
        assertEquals(listOf(6L, 7L), merged.map { it.seq })
    }
}
