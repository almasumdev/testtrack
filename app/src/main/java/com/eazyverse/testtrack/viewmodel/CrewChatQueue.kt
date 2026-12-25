package com.eazyverse.testtrack.viewmodel

import android.net.Uri
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.ServerUpload
import com.eazyverse.testtrack.domain.ChatKind
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatMention
import com.eazyverse.testtrack.domain.ChatPicture
import com.eazyverse.testtrack.domain.ChatQuote
import com.eazyverse.testtrack.domain.SendFault
import com.eazyverse.testtrack.domain.SendState
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatMention
import com.eazyverse.testtrack.net.ApiChatReply
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.ChatOutbox
import com.eazyverse.testtrack.net.ChatPostIn
import com.eazyverse.testtrack.net.ChatSendFiles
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
internal enum class SendOutcome { SENT, QUEUED, REFUSED, RULES, STALE }

/** A picture kept for sending that is no longer on the phone (the system cleared it). */
internal class PictureLost : Exception(SendFault.PICTURE_LOST.kept)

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

/** Forgets every unsent message of this chat, and the pictures kept for them: it is closed to the reader, so nothing may go. */
internal fun CrewChatViewModel.dropQueue() {
    pending.values.forEach { ChatSendFiles.delete(it.pictureUri) }
    pending.clear()
    persistQueue()
}

/** The message [id] of [crew] is settled (sent, or given up) outside this binding: leaves that crew's outbox file. */
private fun removeQueued(
    crew: String,
    id: String,
    session: Long,
) {
    AppScope.main.launch {
        outboxWrites.withLock {
            withContext(Dispatchers.IO) { ChatOutbox.write(crew, ChatOutbox.read(crew).filter { it.id != id }, session) }
        }
    }
}

/** A message of this chat is settled: its picture, kept for a retry, is no longer needed. */
internal fun CrewChatViewModel.settled(id: String) {
    pending.remove(id)?.let { ChatSendFiles.delete(it.pictureUri) }
}

private fun ChatLine.toQueued(job: ChatPending) =
    QueuedChat(
        id = id,
        text = job.text,
        replyTo = job.replyTo,
        quote = job.quote?.let { ApiChatReply(it.id, 0, it.authorSeatId, it.excerpt, it.picture, it.deleted) },
        mentions = job.mentions.map { ApiChatMention(if (it.app) "app" else "member", it.seatId, it.label, it.labelKey) },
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
                mentions =
                    item.mentions.map {
                        ChatMention(app = it.kind == "app", seatId = it.seatId, label = it.label, labelKey = it.labelKey)
                    },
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
        mentions = mentions.map { ChatMention(app = it.kind == "app", seatId = it.seatId, label = it.label, labelKey = it.labelKey) },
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
 * What a send was started under: the crew, the sign-in and the binding of the view model. Every
 * network step and every change of state checks it first, so a send that outlives a sign-out or a
 * switch to another crew stops and touches nothing of the new one.
 */
internal class SendScope(
    val crew: String,
    val session: Long,
    val bound: Int,
)

internal fun CrewChatViewModel.scopeNow() = SendScope(crewId, ApiSession.generation, binding)

internal fun CrewChatViewModel.stillIn(scope: SendScope) =
    scope.crew == crewId && scope.bound == binding && scope.session == ApiSession.generation && ApiSession.signedIn

/** Thrown inside a send when its scope is gone: it stops where it is, with nothing changed. */
private class StaleSend : Exception()

/**
 * A written message joins the queue, which is the only way anything is sent: one message at a
 * time, in the order written, so two quick sends never overtake each other. Known to be offline,
 * it waits as queued; otherwise it goes as soon as those before it are done.
 */
internal fun CrewChatViewModel.submit(id: String) {
    if (keep.offline) mark(id, SendState.QUEUED)
    persistQueue()
    if (!keep.offline) drainQueue()
}

/** The next message to go: queued, or sending but not on its way yet (it waited behind another, or for the rules). */
internal fun CrewChatViewModel.nextWaiting(): String? =
    lines.firstOrNull { it.mine && (it.send == SendState.QUEUED || (it.send == SendState.SENDING && it.id !in posting)) }?.id

/**
 * Sends what waits, the oldest first and one at a time. Stops when a try fails for want of a
 * connection (the next answered read tries again), the rules are asked, or the scope is gone. A
 * refused message is marked and the rest go on. Runs on [AppScope], like any send, and is
 * tracked so leaving the chat waits for it.
 */
internal fun CrewChatViewModel.drainQueue() {
    if (draining || rulesAsk || nextWaiting() == null) return
    draining = true
    val scope = scopeNow()
    val job =
        AppScope.main.launch {
            try {
                while (stillIn(scope)) {
                    val next = nextWaiting() ?: break
                    if (pending[next] == null) {
                        mark(next, SendState.FAILED)
                        continue
                    }
                    posting.add(next)
                    mark(next, SendState.SENDING)
                    val outcome =
                        try {
                            attempt(next, scope)
                        } finally {
                            if (scope.bound == binding) posting.remove(next)
                        }
                    if (outcome != SendOutcome.SENT && outcome != SendOutcome.REFUSED) break
                }
            } finally {
                if (scope.bound == binding) draining = false
            }
        }
    read.track(job)
}

/**
 * One try at sending [id]: the picture first when there is one (under its own id, which the server
 * takes again as the same picture), then the message. It ends as sent, waiting for a connection,
 * refused, waiting on the rules, or stale (the sign-in or the crew changed under it).
 */
internal suspend fun CrewChatViewModel.attempt(
    id: String,
    scope: SendScope,
): SendOutcome {
    if (!stillIn(scope)) return SendOutcome.STALE
    val job = pending[id] ?: return SendOutcome.REFUSED
    return try {
        var pictureId = job.pictureId
        if (pictureId != null && !job.pictureSent) {
            val uri = Uri.parse(requireNotNull(job.pictureUri))
            val app = requireNotNull(this.app)
            if (uri.scheme == "file" && !File(requireNotNull(uri.path)).exists()) throw PictureLost()
            // A volunteer's "seat" in the chat is their volunteer id, which is no seat: the crew goes instead.
            val seat = people.values.firstOrNull { it.mine && !it.volunteer }?.seatId
            pictureId =
                ServerUpload.send(
                    pictureId,
                    ServerUpload.CHAT,
                    "image/jpeg",
                    seatId = seat,
                    crewId = if (seat == null) scope.crew else null,
                    remint = { fresh ->
                        if (stillIn(scope)) {
                            pending[id]?.let { pending[id] = it.copy(pictureId = fresh) }
                            persistQueue()
                        }
                    },
                    ready = { if (!stillIn(scope)) throw StaleSend() },
                ) { pictureBytes(app, uri) }
            if (!stillIn(scope)) return SendOutcome.STALE
            val now = pending[id] ?: return SendOutcome.REFUSED
            pending[id] = now.copy(pictureId = pictureId, pictureSent = true)
            persistQueue()
        }
        if (!stillIn(scope)) return SendOutcome.STALE
        val sent = Api.sendChat(scope.crew, ChatPostIn(id, job.text, job.replyTo, pictureId))
        if (!stillIn(scope)) {
            // Sent for a crew this view model has left: only that crew's outbox needs to forget it.
            if (scope.session == ApiSession.generation) removeQueued(scope.crew, id, scope.session)
            ChatSendFiles.delete(job.pictureUri)
            return SendOutcome.STALE
        }
        settled(id)
        limits = sent.limits.toLimits()
        left(sent.left)
        take(listOf(sent.message))
        persistQueue()
        pollSoon()
        SendOutcome.SENT
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is StaleSend || !stillIn(scope)) SendOutcome.STALE else failed(id, e)
    }
}
