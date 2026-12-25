package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.domain.ChatLimits
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatPerson
import com.eazyverse.testtrack.domain.ChatPolling
import com.eazyverse.testtrack.domain.ChatQuote
import com.eazyverse.testtrack.domain.ChatState
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.SendState
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatBot
import com.eazyverse.testtrack.net.ApiChatLeft
import com.eazyverse.testtrack.net.ApiChatLimits
import com.eazyverse.testtrack.net.ApiChatMessage
import com.eazyverse.testtrack.net.ApiChatPage
import com.eazyverse.testtrack.net.ApiChatPerson
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.ChatCache
import com.eazyverse.testtrack.net.ChatOutbox
import com.eazyverse.testtrack.net.ChatSnapshot
import com.eazyverse.testtrack.net.chat
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewPhase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

/*
 * The crew chat kept on the phone: what is held beside the lines so it can be written back, the
 * read on open, and how a failed read or a refused one is handled with a kept chat showing. The
 * file itself is net/ChatCache.kt. Only what the server confirmed is ever written.
 */

/** A change is written this long after the last one, so a burst of messages is one write. */
private const val SAVE_DELAY_MS = 1_000L

/** One write at a time, in the order asked, so an older copy never lands over a newer one. */
private val writes = Mutex()

/** What the chat holds of itself for the cache, and whether the server has answered this time. */
internal class ChatKeep {
    /** The kept chat has been looked for (found or not). Until then the page draws nothing. */
    var checked by mutableStateOf(false)

    /** A kept chat is what the page first showed. */
    var fromCache by mutableStateOf(false)

    /** The server has answered since the chat opened: before that, nothing can be sent. */
    var ready by mutableStateOf(false)

    /** Reads are failing (a few in a row, or the first with a kept chat showing): the offline strip shows. */
    var offline by mutableStateOf(false)

    /** The server says the reader is no longer in this crew (403): the chat shows its closed state, with nothing kept or held. */
    var removed by mutableStateOf(false)

    /** The messages the server confirmed, as it sent them: what is written back. */
    var wire: List<ApiChatMessage> = emptyList()

    /** The allowance's reset time as last said, kept so a copy from another day is not trusted. */
    var resets: String? = null

    /** The bot as the server last named it, with its wording key: what is written back. */
    var bot = ApiChatBot()
    private var generation = ApiSession.generation

    /** A block or unblock changed what the held messages should show: nothing is written until a full read. */
    private var stale = false
    private var saving: Job? = null

    fun bind() {
        saving?.cancel()
        saving = null
        checked = false
        fromCache = false
        removed = false
        offline = false
        ready = false
        wire = emptyList()
        resets = null
        bot = ApiChatBot()
        generation = ApiSession.generation
        stale = false
    }

    /** The session this chat was opened in; a kept chat from another one is not used. */
    fun sameSession() = generation == ApiSession.generation && ApiSession.signedIn

    /** [take] brought something in. [worth] says it changed what is kept. */
    fun changed(
        vm: CrewChatViewModel,
        fresh: Boolean,
        worth: Boolean,
    ) {
        if (vm.state == ChatState.GONE) return forget(vm)
        if (fresh) stale = false
        if (worth) {
            saving?.cancel()
            saving =
                AppScope.main.launch {
                    delay(SAVE_DELAY_MS)
                    write(vm)
                }
        }
    }

    /** Off screen: what is waiting to be written goes now. */
    fun flush(vm: CrewChatViewModel) {
        saving?.cancel()
        saving = null
        write(vm)
    }

    private fun write(vm: CrewChatViewModel) {
        val id = vm.crewId
        if (!ready || stale || id.isBlank() || vm.state == ChatState.GONE || !sameSession()) return
        val snapshot = vm.snapshot()
        val session = generation
        AppScope.main.launch { writes.withLock { withContext(Dispatchers.IO) { ChatCache.write(id, snapshot, session) } } }
    }

    /** What is held may be wrong about blocked members: forget the copy until the chat is read in full again. */
    fun outdated(vm: CrewChatViewModel) {
        stale = true
        forget(vm)
    }

    /** Deletes the kept copy and stops a write waiting for it. A later answer from the server may keep one again. */
    fun forget(vm: CrewChatViewModel) {
        saving?.cancel()
        saving = null
        val id = vm.crewId
        val session = generation
        AppScope.main.launch { writes.withLock { withContext(Dispatchers.IO) { ChatCache.drop(id, session) } } }
    }
}

/** The chat as it stands, for the file: the server's own shapes, with only what it confirmed. */
internal fun CrewChatViewModel.snapshot() =
    ChatSnapshot(
        rev = cursor,
        readRev = read.said(crewId),
        state =
            when (state) {
                ChatState.GONE -> "gone"
                ChatState.READ_ONLY -> "read_only"
                else -> "open"
            },
        canPost = canPost,
        whyNot = whyNot,
        muted = muted,
        left = ApiChatLeft(messagesLeft, picturesLeft, keep.resets),
        limits = limits.toWire(),
        bot = keep.bot,
        rulesNeeded = rulesNeeded,
        rulesVersion = rulesVersion,
        moreBefore = moreBefore,
        people = people.values.map { it.toWire() },
        messages = keep.wire,
        blocked = blocked.toList(),
    )

/** A kept chat as the page the server would have sent; a copy from before the allowance reset says the day is full. */
private fun ChatSnapshot.toPage(): ApiChatPage {
    val resets = instantOf(left.resetsAt)
    return ApiChatPage(
        state = state,
        canPost = canPost,
        whyNot = whyNot,
        rev = rev,
        moreBefore = moreBefore,
        muted = muted,
        readRev = readRev,
        left = if (resets != null && resets.isAfter(Instant.now())) left else ApiChatLeft(),
        limits = limits,
        bot = bot,
        people = people,
        messages = messages,
        rulesNeeded = rulesNeeded,
        rulesVersion = rulesVersion,
    )
}

/**
 * Looks for a kept chat and, if there is one, shows it as the first page: the cursor is where it
 * stopped and the blocked list is the one it was kept with. Reads the file off the main thread.
 */
internal suspend fun CrewChatViewModel.restoreCache() {
    val id = crewId
    if (id.isBlank()) return
    val (snapshot, queued) =
        if (keep.sameSession()) withContext(Dispatchers.IO) { ChatCache.read(id) to ChatOutbox.read(id) } else null to emptyList()
    if (id != crewId) return
    keep.checked = true
    // The sign-in may have ended while the file was read: what it held is another account's then.
    if (!keep.sameSession()) return
    if (snapshot != null) {
        keep.fromCache = true
        blocked = snapshot.blocked.toSet()
        apply(snapshot.toPage(), fresh = true, cached = true)
        loading = false
    }
    // What was written but not sent before the app closed: back on the screen, waiting its turn.
    restoreQueue(queued)
}

/**
 * The first read. With a kept chat showing it asks only for what came after it. A cursor ahead of
 * the server starts again, and so does too much to catch up on: the kept copy is dropped and the
 * newest page read. The page, and whether it is to be laid over what is held.
 */
internal suspend fun CrewChatViewModel.fetchFirst(): Pair<ApiChatPage, Boolean> {
    val page = Api.chat(crewId, since = cursor)
    if (!keep.fromCache || page.reset) return page to false
    if (!page.moreAfter) return page to true
    keep.forget(this)
    return Api.chat(crewId) to false
}

/** Messages in, from a page, an older page or an answer to a send: held, shown and (if [confirmed]) to be kept. */
internal fun CrewChatViewModel.take(
    incoming: List<ApiChatMessage>,
    reset: Boolean = false,
    confirmed: Boolean = true,
) {
    keep.wire = ChatCache.mergeWire(keep.wire, incoming, reset)
    lines = ChatThread.merge(lines, incoming.map { it.toLine(limits.pictureHours) }, reset).quotedFrom(keep.wire)
    // A message of ours the server now has (it timed out before the answer came): no second post.
    if (pending.isNotEmpty() && incoming.any { it.id in pending && it.id !in posting }) {
        incoming.forEach { if (it.id !in posting) settled(it.id) }
        persistQueue()
    }
    if (confirmed) keep.changed(this, fresh = reset, worth = incoming.isNotEmpty() || reset)
}

/** A reply shows the message it answers as that message now is, when it is held; else the preview it came with. */
private fun List<ChatLine>.quotedFrom(wire: List<ApiChatMessage>): List<ChatLine> {
    if (none { it.quote != null }) return this
    val byId = wire.associateBy { it.id }
    return map { line ->
        val quote = line.quote
        val source = if (quote == null || line.send != SendState.SENT) null else byId[quote.id]
        if (quote == null || source == null) line else line.copy(quote = quote.from(source))
    }
}

private fun ChatQuote.from(source: ApiChatMessage) =
    if (source.deleted || source.blocked || source.held) {
        copy(excerpt = "", picture = false, deleted = true)
    } else {
        val said = serverText(source.text, source.textKey, source.textArgs)
        copy(authorSeatId = source.authorSeatId, excerpt = said, picture = source.picture != null, deleted = false)
    }

/** A read answered: back online if it had been said to be offline, and what waits in the queue goes. */
internal fun CrewChatViewModel.pollOk() {
    failures = 0
    keep.offline = false
    drainQueue()
}

/** A poll failed: the chat is closed to the reader, or it counts toward the offline strip. */
internal fun CrewChatViewModel.pollFailed(e: Exception) {
    if (denied(e)) return
    failures++
    // With a kept chat showing, the first failed read says so at once; otherwise it takes a few in a row.
    if (failures >= ChatPolling.OFFLINE_AFTER || (keep.fromCache && !keep.ready)) keep.offline = true
}

/**
 * The first read failed. False when the loop should stop: the robot shows (with nothing kept to
 * show), or the chat is closed to the reader. True when a kept chat is showing and the phone is
 * offline: it stays up, and the first read is tried again.
 */
internal fun CrewChatViewModel.firstFailed(e: Exception): Boolean {
    if (denied(e)) return false
    if (keep.fromCache) {
        pollFailed(e)
        return true
    }
    loading = false
    failed = true
    return false
}

/**
 * The server says this reader may not read the chat (403, or 404 for a crew that is gone): the kept
 * copy and what is held are dropped, and the page shows its closed state (or the robot) rather than messages they may no longer see.
 */
internal fun CrewChatViewModel.denied(e: Exception): Boolean {
    val status = (e as? ApiError)?.status
    if (status != 403 && status != 404) return false
    closeChat(removed = status == 403)
    return true
}

/** The server said (on a send) that the reader is not in this crew any more. */
internal fun CrewChatViewModel.removedFromCrew() = closeChat(removed = true)

/**
 * The chat is closed to the reader: the kept copy, what is held and what waited to be sent go. A reader
 * who is out of the crew (403) sees the closed state; a crew that is gone (404) the robot.
 */
private fun CrewChatViewModel.closeChat(removed: Boolean) {
    keep.forget(this)
    keep.fromCache = false
    keep.ready = false
    keep.offline = false
    keep.wire = emptyList()
    lines = emptyList()
    loaded = false
    cursor = 0
    loading = false
    failed = !removed
    keep.removed = removed
    dropQueue()
}

/** Until the server answers, what the crew list says of the chat: open to write in, or closed with its reason. */
fun CrewChatViewModel.seed(crew: Crew?) {
    if (crew == null || crew.id != crewId || keep.ready || keep.fromCache || keep.removed) return
    state = crew.chatState.takeIf { it != ChatState.OFF } ?: ChatState.OPEN
    canPost = state == ChatState.OPEN
    whyNot = ""
}

/** The blocked list changed here: the kept copy is out of date until the chat is read in full again. */
internal fun CrewChatViewModel.blocksChanged() {
    blockedChanges++
    keep.outdated(this)
}

/** The crew list answered: only the chats of crews still lobbying or running stay kept. */
internal fun keepChatsOf(
    crews: List<Crew>,
    generation: Long,
) {
    val ids = crews.filter { it.phase == CrewPhase.LOBBY || it.phase == CrewPhase.RUN }.map { it.id }.toSet()
    AppScope.main.launch { writes.withLock { withContext(Dispatchers.IO) { ChatCache.keepOnly(ids, generation) } } }
}

private fun ChatLimits.toWire() =
    ApiChatLimits(
        messagesPerDay = messagesPerDay,
        picturesPerDay = picturesPerDay,
        pictureHours = pictureHours,
        maxLength = maxLength,
        maxMentions = maxMentions,
        pollSeconds = pollSeconds,
        pollMaxSeconds = pollMaxSeconds,
    )

private fun ChatPerson.toWire() =
    ApiChatPerson(
        seatId = seatId,
        userId = userId,
        ownerName = sentName,
        ownerNameKey = nameKey,
        ownerPhoto = photo,
        ownerEmail = email,
        appName = appName,
        icon = appIcon,
        packageName = packageName,
        day = day,
        inCrew = inCrew,
        mine = mine,
        volunteer = volunteer,
    )

/** The event the server sends on the reader's own channel when the whole chat must be read again. */
internal const val CHAT_REFRESH = "chat.refresh"

/**
 * The server says what this chat shows may have changed without a message moving (a block, a place
 * ended, a pause or a ban): the kept copy is dropped and the chat is read in full again. A chat that
 * was closed to the reader is tried again, since the access may be back.
 */
internal fun CrewChatViewModel.refreshAll() {
    keep.outdated(this)
    if (keep.removed || failed) {
        keep.removed = false
        retry()
    } else {
        rereadPending = true
        pollSoon()
    }
}

/** The sign-in as it is now, for a screen to note before it asks for the crews and hand to [keepChatsOf] with the answer. */
internal fun chatSession(): Long = ApiSession.generation
