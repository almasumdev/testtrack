package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.ServerUpload
import com.eazyverse.testtrack.domain.ChatKind
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatMention
import com.eazyverse.testtrack.domain.ChatPicture
import com.eazyverse.testtrack.domain.ChatQuote
import com.eazyverse.testtrack.domain.SendState
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatMention
import com.eazyverse.testtrack.net.ApiChatReply
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.ChatOutbox
import com.eazyverse.testtrack.net.ChatPostIn
import com.eazyverse.testtrack.net.QueuedChat
import com.eazyverse.testtrack.net.sendChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant

/*
 * The offline queue. A message that cannot reach the server yet stays on its bubble as "Sends when
 * you're back online", is kept in the outbox file under its own id, and goes by itself, one at a
 * time and in the order written, after the next read that the server answers. Only a failure that
 * a later try can cure waits like this; a refusal (the day's limit, a ban, the rules, a closed or
 * gone crew, not a member) is shown on the bubble for the person to act on. When the result of a
 * try is not known (it timed out), the poll brings the server's copy of the message and takes it
 * in by id, which ends the wait without a second post.
 */

/** One write at a time, in the order asked, so an older copy never lands over a newer one. */
private val outboxWrites = Mutex()

/** How a try at sending ended. */
internal enum class SendOutcome { SENT, QUEUED, REFUSED, RULES }

/** A picture kept for sending that is no longer on the phone (the system cleared it). */
internal class PictureLost : Exception("That picture is no longer on this phone. Send it again.")

/** A failure a later try can cure: no connection, a timeout, the server briefly down, or a slow-down. Not a refusal. */
internal fun Throwable.sendIsTransient(): Boolean =
    when (this) {
        is ApiError -> isAuth || status == 0 || status == 408 || (status >= 500 && status != 507) || (status == 429 && code != "chat_limit")
        is PictureLost -> false
        is IOException -> true
        else -> false
    }

/** The line [id], moved to [send]. A line the server already has is left alone. */
internal fun CrewChatViewModel.mark(
    id: String,
    send: SendState,
    error: String = "",
) {
    lines = lines.map { if (it.id == id && it.send != SendState.SENT) it.copy(send = send, error = error) else it }
}

/** Writes what is still unsent to the outbox file: all of the crew's, so the file is always the whole of it. */
internal fun CrewChatViewModel.persistQueue() {
    val crew = crewId
    if (crew.isBlank() || !keep.sameSession()) return
    val items =
        lines.filter { it.mine && it.send != SendState.SENT }.mapNotNull { line ->
            pending[line.id]?.let { line.toQueued(it) }
        }
    val session = ApiSession.generation
    AppScope.main.launch { outboxWrites.withLock { withContext(Dispatchers.IO) { ChatOutbox.write(crew, items, session) } } }
}

/** Forgets every unsent message of this chat: it is closed to the reader, so nothing may go. */
internal fun CrewChatViewModel.dropQueue() {
    pending.clear()
    persistQueue()
    val crew = crewId
    val session = ApiSession.generation
    AppScope.main.launch { outboxWrites.withLock { withContext(Dispatchers.IO) { ChatOutbox.write(crew, emptyList(), session) } } }
}

private fun ChatLine.toQueued(job: ChatPending) =
    QueuedChat(
        id = id,
        text = job.text,
        replyTo = job.replyTo,
        quote = job.quote?.let { ApiChatReply(it.id, 0, it.authorSeatId, it.excerpt, it.picture, it.deleted) },
        mentions = job.mentions.map { ApiChatMention(if (it.app) "app" else "member", it.seatId, it.label) },
        pictureId = job.pictureId,
        pictureUri = job.pictureUri,
        pictureSent = job.pictureSent,
        at = job.at.toEpochMilli(),
        failed = send == SendState.FAILED,
        error = if (send == SendState.FAILED) error else "",
    )

/** What was kept in the outbox, as the lines and the retry data it was written from. */
internal fun CrewChatViewModel.restoreQueue(items: List<QueuedChat>) {
    val fresh = items.filter { item -> lines.none { it.id == item.id } }
    if (fresh.isEmpty()) return
    fresh.forEach { item ->
        pending[item.id] =
            ChatPending(
                text = item.text,
                replyTo = item.replyTo,
                pictureId = item.pictureId,
                pictureUri = item.pictureUri,
                pictureSent = item.pictureSent,
                mentions = item.mentions.map { ChatMention(app = it.kind == "app", seatId = it.seatId, label = it.label) },
                quote = item.quote?.let { ChatQuote(it.id, it.authorSeatId, it.excerpt, it.picture, it.deleted) },
                at = Instant.ofEpochMilli(item.at),
            )
    }
    lines = lines + fresh.map { it.toLine(mySeat) }
}

private fun QueuedChat.toLine(seat: String?) =
    ChatLine(
        id = id,
        kind = ChatKind.USER,
        authorSeatId = seat,
        mine = true,
        text = text,
        mentions = mentions.map { ChatMention(app = it.kind == "app", seatId = it.seatId, label = it.label) },
        quote = quote?.let { ChatQuote(it.id, it.authorSeatId, it.excerpt, it.picture, it.deleted) },
        picture = pictureId?.let { ChatPicture(it, local = pictureUri.orEmpty()) },
        at = Instant.ofEpochMilli(at),
        send = if (failed) SendState.FAILED else SendState.QUEUED,
        error = error,
    )

/** Lines written before the people were known have no seat yet: now they do. */
internal fun CrewChatViewModel.adoptSeat() {
    val seat = mySeat ?: return
    if (lines.none { it.mine && it.authorSeatId == null && it.send != SendState.SENT }) return
    lines = lines.map { if (it.mine && it.authorSeatId == null && it.send != SendState.SENT) it.copy(authorSeatId = seat) else it }
}

/**
 * A written message goes now, or waits its turn: the phone is known to be offline, or others are
 * queued before it, so it joins the queue and goes in order.
 */
internal fun CrewChatViewModel.submit(
    id: String,
    context: Context? = null,
) {
    val behind = draining || lines.any { it.send == SendState.QUEUED && it.id != id }
    val wait = keep.offline || behind
    if (wait) mark(id, SendState.QUEUED)
    persistQueue()
    when {
        !wait -> post(id, context)
        !keep.offline -> drainQueue()
    }
}

/**
 * Sends what waits, the oldest first and one at a time, each as soon as the one before is done.
 * Stops when a try fails for want of a connection (the next answered read tries again) or the
 * rules are asked. A refused message is marked and the rest go on. Runs on [AppScope], like any send.
 */
internal fun CrewChatViewModel.drainQueue() {
    if (draining || rulesAsk) return
    if (lines.none { it.send == SendState.QUEUED }) return
    draining = true
    val crew = crewId
    AppScope.main.launch {
        try {
            while (crew == crewId) {
                val next = lines.firstOrNull { it.send == SendState.QUEUED }?.id ?: break
                if (pending[next] == null) {
                    mark(next, SendState.FAILED)
                    continue
                }
                if (!posting.add(next)) break
                mark(next, SendState.SENDING)
                val outcome =
                    try {
                        attempt(next, crew, null)
                    } finally {
                        posting.remove(next)
                    }
                if (outcome == SendOutcome.QUEUED || outcome == SendOutcome.RULES) break
            }
        } finally {
            draining = false
        }
    }
}

/**
 * One try at sending [id]: the picture first when there is one (under its own id, which the server
 * takes again as the same picture), then the message. It ends as sent, waiting for a connection,
 * refused, or waiting on the rules.
 */
internal suspend fun CrewChatViewModel.attempt(
    id: String,
    crew: String,
    context: Context?,
): SendOutcome {
    val job = pending[id] ?: return SendOutcome.REFUSED
    return try {
        var pictureId = job.pictureId
        if (pictureId != null && !job.pictureSent) {
            val uri = Uri.parse(requireNotNull(job.pictureUri))
            val app = requireNotNull(context ?: this.app)
            if (uri.scheme == "file" && !File(requireNotNull(uri.path)).exists()) throw PictureLost()
            // A volunteer's "seat" in the chat is their volunteer id, which is no seat: the crew goes instead.
            val seat = people.values.firstOrNull { it.mine && !it.volunteer }?.seatId
            pictureId =
                ServerUpload.send(
                    pictureId,
                    ServerUpload.CHAT,
                    "image/jpeg",
                    seatId = seat,
                    crewId = if (seat == null) crew else null,
                    remint = { fresh ->
                        pending[id]?.let { pending[id] = it.copy(pictureId = fresh) }
                        persistQueue()
                    },
                ) { pictureBytes(app, uri) }
            val now = pending[id] ?: return SendOutcome.REFUSED
            pending[id] = now.copy(pictureId = pictureId, pictureSent = true)
            persistQueue()
        }
        val sent = Api.sendChat(crew, ChatPostIn(id, job.text, job.replyTo, pictureId))
        pending.remove(id)
        limits = sent.limits.toLimits()
        left(sent.left)
        take(listOf(sent.message))
        persistQueue()
        pollSoon()
        SendOutcome.SENT
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failed(id, e)
    }
}
