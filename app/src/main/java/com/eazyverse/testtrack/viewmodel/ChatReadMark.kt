package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.readChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Where a chat's read mark should be, and getting it there.
 *
 * The mark moves only to what the reader has had on screen: everything received while they are at
 * the bottom, or up to the newest message in view while they are scrolled up. It is sent from
 * [AppScope], so leaving the page does not drop it, and it is sent again whenever the server says it
 * is behind (a failed call, an empty poll). Every call and send in flight is kept in [jobs], so
 * leaving can wait for them. All of it runs on the main thread.
 */
internal class ChatReadMark(
    private val send: suspend (crewId: String, rev: Long) -> Unit = { id, rev -> Api.readChat(id, rev) },
) {
    private var crew = ""

    /** The newest message in view while scrolled up; null at the bottom, or with no list to scroll. */
    private var visible: Long? = null

    /** The mark the reader has earned so far. */
    private var want = 0L

    /** The mark the server last said, or one a call of ours has set since. */
    private var said = 0L
    private var done = 0
    private var marking: Job? = null
    private val jobs = mutableSetOf<Job>()

    /** Counts calls that went through, so a poll asked before one and answered after it is known to be behind. */
    val changes: Int get() = done

    fun bind(id: String) {
        crew = id
        visible = null
        want = 0
        said = 0
        marking = null
    }

    /** What the server last said the read mark is for [id]; 0 for any other crew. */
    fun said(id: String): Long = if (id == crew) said else 0

    /** The reader scrolled: [upTo] is the newest message in view, or null at the bottom. */
    fun see(
        upTo: Long?,
        cursor: Long,
        lines: List<ChatLine>,
    ) {
        visible = upTo
        earn(cursor, lines)
        sendNow()
    }

    /**
     * A read of the chat answered. [readRev] is the server's mark; [before] is [changes] as it was
     * asked. [earned] says it brought something from others to read.
     */
    fun page(
        readRev: Long,
        before: Int,
        earned: Boolean,
        cursor: Long,
        lines: List<ChatLine>,
    ) {
        said = if (done != before) maxOf(said, readRev) else readRev
        if (earned) want = maxOf(want, target(cursor))
        sendNow()
    }

    /** The mark owed when leaving: what is earned, up to what was in view. */
    fun owed(
        cursor: Long,
        lines: List<ChatLine>,
    ): Long {
        earn(cursor, lines)
        return want
    }

    /** A send in flight, to wait for when leaving. */
    fun track(job: Job) {
        jobs += job
        job.invokeOnCompletion { jobs -= job }
    }

    fun pending(): List<Job> = jobs.toList()

    private fun target(cursor: Long): Long = visible?.let { minOf(it, cursor) } ?: cursor

    private fun earn(
        cursor: Long,
        lines: List<ChatLine>,
    ) {
        val to = target(cursor)
        if (ChatThread.unread(lines, said).any { it.seq <= to }) want = maxOf(want, to)
    }

    private fun sendNow() {
        if (marking != null || crew.isBlank() || said >= want) return
        val id = crew
        val rev = want
        val job =
            AppScope.main.launch {
                try {
                    send(id, rev)
                    if (id == crew) {
                        said = maxOf(said, rev)
                        done++
                        marking = null
                        // The reader moved on while it was going: the rest goes at once.
                        sendNow()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Quiet: the next poll or scroll tries again.
                }
            }
        marking = job
        track(job)
        job.invokeOnCompletion { if (marking === job) marking = null }
    }
}
