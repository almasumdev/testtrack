package com.eazyverse.testtrack.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.data.ProofImages
import com.eazyverse.testtrack.data.ServerUpload
import com.eazyverse.testtrack.domain.ChatAllowance
import com.eazyverse.testtrack.domain.ChatDraft
import com.eazyverse.testtrack.domain.ChatKind
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatMention
import com.eazyverse.testtrack.domain.ChatPicture
import com.eazyverse.testtrack.domain.ChatQuote
import com.eazyverse.testtrack.domain.SendState
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatLeft
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.deleteChat
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

/**
 * What a line still unsent needs to go again: the same id and words, so a repeated try is the same
 * message. It is also what the outbox file keeps (see CrewChatQueue.kt).
 */
internal data class ChatPending(
    val text: String,
    val replyTo: String?,
    /** The picture's id, and where it is on the phone until the server has it. */
    val pictureId: String? = null,
    val pictureUri: String? = null,
    val pictureSent: Boolean = false,
    /** What the line shows of its mentions and its quote, to draw it again after a restart. */
    val mentions: List<ChatMention> = emptyList(),
    val quote: ChatQuote? = null,
    val at: Instant = Instant.now(),
)

/** A line written here before the server has it. */
internal fun CrewChatViewModel.local(
    id: String,
    text: String,
    picture: ChatPicture? = null,
) = ChatLine(
    id = id,
    kind = ChatKind.USER,
    authorSeatId = mySeat,
    mine = true,
    text = text,
    mentions =
        draft.spans.map { span ->
            val who = people[span.seatId]
            ChatMention(
                app = span.app,
                seatId = span.seatId,
                label = if (span.app) who?.appName.orEmpty() else who?.name.orEmpty(),
            )
        },
    quote =
        replyTo?.let {
            ChatQuote(it.id, it.authorSeatId, it.text, picture = it.picture != null)
        },
    picture = picture,
    at = Instant.now(),
    send = SendState.SENDING,
)

/** [line] as a retry needs it: its words, mentions and quote as the line shows them. */
private fun CrewChatViewModel.pendingOf(
    line: ChatLine,
    text: String,
    picture: ChatPicture? = null,
    pictureUri: String? = null,
) = ChatPending(
    text = text,
    replyTo = replyTo?.id,
    pictureId = picture?.id,
    pictureUri = pictureUri,
    mentions = line.mentions,
    quote = line.quote,
    at = line.at ?: Instant.now(),
)

/** The words written, sent: shown at once as sending (or waiting for the connection), then as the server keeps them. */
fun CrewChatViewModel.send() {
    if (!ChatAllowance.canSend(draft, problem, messagesLeft, canPost, canSendNow)) return
    if (rulesNeeded) {
        // Agree to the rules first; the words stay in the field until then.
        askRules(then = { send() })
        return
    }
    val id = ServerUpload.newId()
    val text = draft.toWire()
    val line = local(id, text)
    pending[id] = pendingOf(line, text)
    lines = lines + line
    clearDraft()
    submit(id)
}

/**
 * An edited picture and its caption, sent as one message. The JPEG is kept in the cache under the
 * picture's id, so the line shows it at once and a try later (or after a restart) can go again: the
 * server takes the same picture id twice as one picture. It goes through the same picture pipeline
 * as the night's pictures, then as a message. False when it cannot go now.
 */
suspend fun CrewChatViewModel.sendPicture(
    context: Context,
    jpeg: ByteArray,
    caption: ChatDraft,
): Boolean {
    val captionProblem = ChatAllowance.problem(caption, limits, packages)
    if (!ChatAllowance.canPickPicture(captionProblem, messagesLeft, picturesLeft, canPost, canSendNow)) {
        when {
            !canSendNow -> Snacks.info("Still loading the chat. Try again in a moment.")
            !canPost ->
                Snacks.info(
                    when (whyNot) {
                        "out" -> "Your app is out of this run, so you can't post."
                        "paused" -> "The team has paused your messages in this chat."
                        else -> "You can't post in this chat right now."
                    },
                )
            picturesLeft <= 0 -> Snacks.info("No pictures left today.")
            messagesLeft <= 0 -> Snacks.info("No messages left today.")
            else -> Snacks.error("Fix the caption first.")
        }
        return false
    }
    val app = context.applicationContext
    val id = ServerUpload.newId()
    val pictureId = ServerUpload.newId()
    val file = withContext(Dispatchers.IO) { keepPicture(app, pictureId, jpeg) }
    val uri = Uri.fromFile(file).toString()
    // The caption becomes the draft for a moment, so the line carries its mentions.
    edit(caption)
    val text = draft.toWire()
    val picture = ChatPicture(pictureId, local = uri)
    val line = local(id, text, picture)
    pending[id] = pendingOf(line, text, picture, uri)
    lines = lines + line
    clearDraft()
    submit(id, app)
    return true
}

/** The picture as it goes, in the cache. Ones left from two days back are cleared on the way. */
private fun keepPicture(
    context: Context,
    pictureId: String,
    jpeg: ByteArray,
): File {
    val dir = File(context.cacheDir, "chat-send").apply { mkdirs() }
    val old = System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
    dir.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
    return File(dir, "$pictureId.jpg").apply { writeBytes(jpeg) }
}

/**
 * The bytes of a picture waiting to go: an edited one as it was kept, anything else made ready
 * again. A kept file over the server's cap is drawn again under it, since a 413 is final.
 */
internal fun pictureBytes(
    context: Context,
    uri: Uri,
): ByteArray {
    if (uri.scheme != "file") return ProofImages.bytes(context, uri, ProofImages.CREW_MAX_BYTES)
    val kept = File(requireNotNull(uri.path)).readBytes()
    return if (kept.size <= ProofImages.CREW_MAX_BYTES) kept else ProofImages.bytes(context, uri, ProofImages.CREW_MAX_BYTES)
}

/** A failed line, tried again under its own id. */
fun CrewChatViewModel.retry(
    line: ChatLine,
    context: Context,
) {
    if (line.send != SendState.FAILED || pending[line.id] == null) return
    mark(line.id, SendState.SENDING)
    submit(line.id, context.applicationContext)
}

/** One of your own messages, gone for everyone. Its row stays as a deleted line. */
fun CrewChatViewModel.delete(line: ChatLine) {
    if (!line.mine || line.deleted) return
    if (line.send != SendState.SENT) {
        // Never reached the server: it only has to go from here.
        pending.remove(line.id)
        lines = lines.filterNot { it.id == line.id }
        persistQueue()
        return
    }
    viewModelScope.launch {
        try {
            val gone = Api.deleteChat(crewId, line.id)
            limits = gone.limits.toLimits()
            left(gone.left)
            take(listOf(gone.message))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is ApiError) Snacks.error(e.message) else Snacks.offline { delete(line) }
        }
    }
}

internal fun CrewChatViewModel.post(
    id: String,
    context: Context? = null,
) {
    if (pending[id] == null) return
    if (!posting.add(id)) return
    val crew = crewId
    // Not the view model's own scope: leaving the chat must not cancel a send under way. The id is
    // reused on a retry, so it finishing on its own is safe. The state it writes goes to this view
    // model, which nobody reads once it is cleared; its poll wake-up is a plain channel send.
    val sending =
        AppScope.main.launch {
            try {
                attempt(id, crew, context)
            } finally {
                posting.remove(id)
            }
        }
    read.track(sending)
}

/**
 * The rules are agreed to: the line that was waiting goes, moved back to sending. A line that was
 * removed, already sent or already on its way is left alone, so nothing is posted twice or back.
 */
private fun CrewChatViewModel.resumeAfterRules(id: String) {
    if (pending[id] == null || id in posting) return
    if (lines.none { it.id == id && it.send != SendState.SENT }) return
    mark(id, SendState.SENDING)
    post(id)
}

/**
 * A try that did not go. A failure a later try can cure puts the line in the queue; a refusal
 * stays on the bubble, with what the server said when it is worth saying, for the person to act on.
 */
internal fun CrewChatViewModel.failed(
    id: String,
    e: Exception,
): SendOutcome {
    if (pending[id] == null) return SendOutcome.REFUSED
    val error = e as? ApiError
    if (error?.code == "chat_rules_needed") {
        rulesRefused(id, error)
        return SendOutcome.RULES
    }
    if (e.sendIsTransient()) {
        mark(id, SendState.QUEUED)
        persistQueue()
        return SendOutcome.QUEUED
    }
    val why =
        when {
            error?.code == "chat_limit" -> {
                val kind = error.details["kind"]
                val left = ApiChatLeft(messages = messagesLeft, pictures = picturesLeft)
                left(if (kind == "pictures") left.copy(pictures = 0) else left.copy(messages = 0))
                if (kind == "pictures") "No pictures left today." else "No messages left today."
            }
            error?.code == "link_not_allowed" -> "Links can't be sent here."
            error?.code == "not_allowed" -> {
                removedFromCrew()
                "You're no longer in this crew."
            }
            error?.code in CLOSED_CODES -> {
                pollSoon()
                error?.message.orEmpty()
            }
            error != null -> error.message
            e is PictureLost -> e.message.orEmpty()
            else -> ""
        }
    mark(id, SendState.FAILED, why)
    persistQueue()
    return SendOutcome.REFUSED
}

private val CLOSED_CODES = setOf("chat_closed", "chat_gone", "chat_paused", "chat_off")

/**
 * The server wants the rules agreed to first. The line stays as sending while they are asked, goes
 * once they agree, and is marked not sent if they say not now.
 */
private fun CrewChatViewModel.rulesRefused(
    id: String,
    error: ApiError,
) {
    error.details["rules_version"]?.toIntOrNull()?.let { rulesVersion = it }
    rulesNeeded = true
    askRules(
        then = { resumeAfterRules(id) },
        declined = {
            // A line that has since been tried again on its own is on its way: leave it be.
            if (id !in posting && pending[id] != null) {
                mark(id, SendState.FAILED, RULES_DECLINED_LINE)
                persistQueue()
            }
        },
    )
}
