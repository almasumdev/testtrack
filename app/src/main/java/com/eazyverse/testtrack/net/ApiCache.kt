package com.eazyverse.testtrack.net

import android.content.Context
import com.eazyverse.testtrack.data.Connectivity
import java.io.File

/**
 * The last answer to each of the screens' main questions, kept on the phone.
 *
 * It is both the offline backup and a first frame. Without a connection, or when a request fails
 * for want of one, a screen falls back to what it showed last time (see [online]). With one, a
 * screen may draw a kept answer first while the server answers, but only through [Api.recent],
 * which refuses one that is too old or from another day where that matters (see [writtenAt]). The
 * server's answer then replaces it. The profile is shown the same way: see [ProfileCache].
 *
 * Kept as the server's own JSON, one file per path, so there is no second format to keep in step:
 * an answer this build cannot read any more is simply not used. Written only by requests that
 * finished inside the same session they started in, and wiped with the session, so one account's
 * record never opens under another.
 */
object ApiCache {
    @Volatile private var dir: File? = null

    @Volatile private var app: Context? = null

    /**
     * Held by a write from its session check to its last byte, and by [clear]. The session's
     * generation moves before [clear] runs, so a write either sees the new generation and stops,
     * or finishes before the files go: never an old account's answer left behind a sign-out.
     */
    private val lock = Any()

    /** Runs inside a write, between its session check and the file, for a test to pause it there. */
    @Volatile internal var afterCheckForTest: (() -> Unit)? = null

    /** A test's say-so about the connection, so a frame does not depend on the machine's. */
    @Volatile internal var onlineForTest: Boolean? = null

    /**
     * Whether the phone has a working connection, as Android sees it. Not known yet counts as
     * offline, so the kept copy is what shows.
     */
    fun online(): Boolean = onlineForTest ?: (app?.let(Connectivity::isOnline) == true)

    fun load(context: Context) {
        app = context.applicationContext
        ChatSendFiles.load(context)
        if (dir != null) return
        dir = File(context.applicationContext.filesDir, "api-last").apply { mkdirs() }
    }

    private fun fileName(path: String) = path.trim('/').replace(Regex("[^A-Za-z0-9]+"), "_") + ".json"

    private fun file(path: String) = dir?.let { File(it, fileName(path)) }

    /** The text last kept for [path], or null. A disk read: call it off the main thread. */
    fun read(path: String): String? = runCatching { file(path)?.takeIf { it.exists() }?.readText() }.getOrNull()

    /**
     * When the answer for [path] was last kept, in epoch milliseconds, or 0 when nothing is. The
     * file's own time, so there is no second record to keep in step. A disk read: call it off the
     * main thread.
     */
    fun writtenAt(path: String): Long = runCatching { file(path)?.lastModified() ?: 0L }.getOrDefault(0L)

    /** Keep [text] for [path], unless the session changed while it was being fetched. */
    fun write(
        path: String,
        text: String,
        generation: Long,
    ) {
        synchronized(lock) {
            if (generation != ApiSession.generation) return
            afterCheckForTest?.invoke()
            runCatching { file(path)?.apply { parentFile?.mkdirs() }?.writeText(text) }
        }
    }

    /** Forget what is kept for [path], unless the session changed since [generation] was read. */
    fun drop(
        path: String,
        generation: Long,
    ) {
        synchronized(lock) {
            if (generation != ApiSession.generation) return
            runCatching { file(path)?.delete() }
        }
    }

    /**
     * Forget every kept answer whose path starts with [prefix] except those in [keep] (full paths),
     * unless the session changed since [generation] was read.
     */
    fun keepOnly(
        prefix: String,
        keep: Set<String>,
        generation: Long,
    ) {
        synchronized(lock) {
            if (generation != ApiSession.generation) return
            val head = fileName(prefix).removeSuffix(".json")
            val keepNames = keep.map(::fileName).toSet()
            runCatching {
                dir?.listFiles()?.forEach { if (it.name.startsWith(head) && it.name !in keepNames) it.delete() }
            }
        }
    }

    /** Forget every answer, for a sign-out. Waits for a write already past its check. */
    fun clear() {
        synchronized(lock) { dir?.listFiles()?.forEach { it.delete() } }
        ChatSendFiles.clear()
    }
}
