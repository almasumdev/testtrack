package com.eazyverse.testtrack.net

import android.content.Context
import java.io.File

/**
 * The pictures of chat messages still waiting to be sent, kept in the app's private files (not the
 * cache, which the system may clear and a sign-out does not reach). They go with the session: [clear]
 * runs on sign-out with the rest of [ApiCache], and a picture is deleted once its message has gone
 * or been given up. One that is left behind is swept after [KEEP_MS].
 */
object ChatSendFiles {
    /** Older than this a waiting picture is dropped: its message left the outbox by then. */
    const val KEEP_MS = 2 * 24 * 60 * 60 * 1000L

    @Volatile private var dir: File? = null

    private fun dirOf(context: Context) = File(context.applicationContext.filesDir, "chat-send").apply { mkdirs() }

    fun load(context: Context) {
        if (dir == null) dir = dirOf(context)
    }

    /** For a test: keep the pictures in [folder]. */
    internal fun useDirForTest(folder: File?) {
        dir = folder
    }

    /** Writes [jpeg] as the picture [pictureId] and sweeps ones that waited too long. A disk write: call it off the main thread. */
    fun keep(
        context: Context,
        pictureId: String,
        jpeg: ByteArray,
        now: Long = System.currentTimeMillis(),
    ): File {
        val folder = dir ?: dirOf(context).also { dir = it }
        folder.mkdirs()
        folder.listFiles()?.filter { now - it.lastModified() > KEEP_MS }?.forEach { it.delete() }
        return File(folder, "$pictureId.jpg").apply { writeBytes(jpeg) }
    }

    /** Deletes the picture at [uri] (a `file:` uri as the line holds it), only if it is one of ours. */
    fun delete(uri: String?) {
        val folder = dir ?: return
        val path = uri?.takeIf { it.isNotBlank() }?.let { runCatching { java.net.URI(it).path }.getOrNull() ?: it } ?: return
        runCatching {
            val file = File(path).canonicalFile
            if (file.parentFile == folder.canonicalFile) file.delete()
        }
    }

    /** Every waiting picture goes: a sign-out. */
    fun clear() {
        dir?.listFiles()?.forEach { it.delete() }
    }
}
