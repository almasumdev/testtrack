package com.eazyverse.testtrack.net

import android.app.Application
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Waiting chat pictures live in the app's private files, go with the sign-out and go once their message is settled. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ChatSendFilesTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var folder: File

    @Before fun setUp() {
        folder = File(context.filesDir, "chat-send-test").apply { deleteRecursively() }
        ChatSendFiles.useDirForTest(folder)
    }

    @After fun tearDown() {
        folder.deleteRecursively()
        ChatSendFiles.useDirForTest(null)
    }

    @Test fun `a kept picture is in the private folder and deleted by its uri`() {
        val file = ChatSendFiles.keep(context, "p1", byteArrayOf(1, 2, 3))
        assertEquals(folder, file.parentFile)
        assertTrue(file.exists())
        ChatSendFiles.delete(file.toURI().toString())
        assertFalse(file.exists())
    }

    @Test fun `only our own files are deleted`() {
        val other = File(context.filesDir, "not-ours.jpg").apply { writeBytes(byteArrayOf(1)) }
        ChatSendFiles.delete(other.toURI().toString())
        assertTrue(other.exists())
        other.delete()
        ChatSendFiles.delete(null)
        ChatSendFiles.delete("")
    }

    @Test fun `a sign-out clears every waiting picture`() {
        val a = ChatSendFiles.keep(context, "a", byteArrayOf(1))
        val b = ChatSendFiles.keep(context, "b", byteArrayOf(2))
        ApiCache.clear()
        assertFalse(a.exists())
        assertFalse(b.exists())
    }

    @Test fun `a picture that waited too long is swept when the next is kept`() {
        val old = ChatSendFiles.keep(context, "old", byteArrayOf(1))
        old.setLastModified(1_000L)
        val fresh = ChatSendFiles.keep(context, "new", byteArrayOf(2))
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }
}
