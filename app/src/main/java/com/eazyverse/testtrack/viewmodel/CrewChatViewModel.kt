package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.ChatNotifications
import com.eazyverse.testtrack.domain.ChatAllowance
import com.eazyverse.testtrack.domain.ChatDraft
import com.eazyverse.testtrack.domain.ChatLimits
import com.eazyverse.testtrack.domain.ChatLine
import com.eazyverse.testtrack.domain.ChatPerson
import com.eazyverse.testtrack.domain.ChatPolling
import com.eazyverse.testtrack.domain.ChatQuote
import com.eazyverse.testtrack.domain.ChatSignals
import com.eazyverse.testtrack.domain.ChatState
import com.eazyverse.testtrack.domain.ChatThread
import com.eazyverse.testtrack.domain.DraftProblem
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiChatLeft
import com.eazyverse.testtrack.net.ApiChatPage
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.Live
import com.eazyverse.testtrack.net.chat
import com.eazyverse.testtrack.net.muteChat
import com.eazyverse.testtrack.ui.Snacks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One crew's chat: what is held of it, the poll that keeps it current while it is on screen, and
 * what is being written.
 *
 * Polled by a cursor: the first read takes the newest page, and each poll after asks only for what
 * changed since the last `rev`. The poll runs only while the chat is on screen ([start] on resume,
 * [stop] on pause), one request at a time, and slows down while nothing changes. A push for this
 * crew, or the live socket saying the chat changed, wakes it at once. Sending, deleting and pictures are in CrewChatSend.kt.
 */
class CrewChatViewModel : ViewModel() {
    var crewId by mutableStateOf("")
        private set

    /** The first read has not answered yet. */
    var loading by mutableStateOf(true)
        internal set

    /** The first read failed with nothing kept to show: the chat shows the robot and Try again. */
    var failed by mutableStateOf(false)
        internal set

    var state by mutableStateOf(ChatState.OPEN)
        internal set

    /** True until the server says otherwise: the field is open to type in, and sending waits on [ready]. */
    var canPost by mutableStateOf(true)
        internal set

    /** Why posting is closed: blank, ended, out or paused. */
    var whyNot by mutableStateOf("")
        internal set
    var lines by mutableStateOf<List<ChatLine>>(emptyList())
        internal set
    var people by mutableStateOf<Map<String, ChatPerson>>(emptyMap())
        private set
    var muted by mutableStateOf(false)
        private set
    var messagesLeft by mutableStateOf(ChatLimits().messagesPerDay)
        internal set
    var picturesLeft by mutableStateOf(ChatLimits().picturesPerDay)
        internal set
    var limits by mutableStateOf(ChatLimits())
        internal set

    /** The bot's name as the server says it, blank until it has: the screen then says its own. */
    var botName by mutableStateOf("")
        private set

    /** Older messages wait on the server. */
    var moreBefore by mutableStateOf(false)
        private set
    var loadingOlder by mutableStateOf(false)
        private set

    /** Older pages are being read to find a message a tapped quote points at. */
    var seeking by mutableStateOf(false)
        private set

    /**
     * Where the "new" line goes and what it counts: what was unread as the chat was opened, from the
     * read mark to the newest then. Kept while it is open, so it does not grow as the reader watches.
     */
    var newFromRev by mutableStateOf<Long?>(null)
        private set
    var newToRev by mutableStateOf(Long.MAX_VALUE)
        private set

    /** The user ids of the members this reader blocked, loaded when the chat opens. */
    var blocked by mutableStateOf<Set<String>>(emptySet())
        internal set

    /** Counts block and unblock made here, so an older read of the list does not overwrite a newer change. */
    internal var blockedChanges = 0

    /** A changed blocked list is held but the chat was not read again yet: tried on each resume and poll. */
    internal var rereadPending = false

    /** Counts reads of the blocked list, so only the latest one is applied. */
    internal var blockedReads = 0

    /** The reader has not agreed to the chat rules yet. A send then asks first. */
    var rulesNeeded by mutableStateOf(false)
        internal set

    /** The rules version the server asks for; 0 until it says. */
    internal var rulesVersion = 0

    /** The rules dialog should be showing: [acceptRules] or [declineRules] answers it. */
    var rulesAsk by mutableStateOf(false)
        internal set

    /** What goes ahead once the rules are agreed, and what happens to a send they were asked for if not. */
    internal var afterRules: (() -> Unit)? = null
    internal var rulesDeclined: (() -> Unit)? = null

    var draft by mutableStateOf(ChatDraft())
        private set

    /** The message being answered, shown over the field. */
    var replyTo by mutableStateOf<ChatLine?>(null)
        private set

    /** This account's seat in the crew, which its messages are sent as. */
    val mySeat: String? get() = people.values.firstOrNull { it.mine }?.seatId

    /** The crew's own apps, which may be named by package without counting as links. */
    val packages: Set<String> get() = people.values.mapNotNull { it.packageName.ifBlank { null } }.toSet()

    /** What is wrong with the message as written, if anything. */
    val problem: DraftProblem get() = ChatAllowance.problem(draft, limits, packages)

    /** What a line still unsent needs to be tried again, by its id. */
    internal val pending = mutableMapOf<String, ChatPending>()

    /** Ids with a send in flight, so one line never has two posts at once. */
    internal val posting = mutableSetOf<String>()

    /** The queue is being sent, oldest first: see CrewChatQueue.kt. */
    internal var draining = false

    /** Counts binds: a send or a queue drain started under an earlier one stops where it is. */
    internal var binding = 0

    /** The app, for a queued picture sent after a restart. Set when the chat comes on screen. */
    internal var app: Context? = null

    /** Where the read mark stands and should go: see ChatReadMark.kt. */
    internal val read = ChatReadMark()

    /** What is kept on the phone of this chat, and whether the server has answered: see CrewChatCache.kt. */
    internal val keep = ChatKeep()
    val cacheChecked: Boolean get() = keep.checked
    val fromCache: Boolean get() = keep.fromCache

    /** Reads are failing: the strip says so, and what is written waits in the queue. */
    val offline: Boolean get() = keep.offline

    /** The reader is no longer in this crew: the chat shows a closed state, not the robot. */
    val removed: Boolean get() = keep.removed

    /** The server has answered this time: until then what shows may be old, so nothing can be sent. */
    val ready: Boolean get() = keep.ready

    /** Sending is on: the server answered, or a kept chat stands in and a send waits in the queue if it cannot go. */
    val canSendNow: Boolean get() = keep.ready || keep.fromCache

    internal var cursor = 0L
    internal var loaded = false
    private var emptyPolls = 0
    internal var failures = 0
    private var poller: Job? = null
    private var pushWake: Job? = null
    private val wake = Channel<Unit>(Channel.CONFLATED)

    // The server says "chat.changed" on the crew's channel: that wakes the poll, which still backs it up.
    private val live = LiveReload("chat", viewModelScope, every = null) { it.channel == "crew:$crewId" && it.type != "crew.visit" }

    /** Which crew. Changing it starts over. */
    fun bind(id: String) {
        if (id == crewId) return
        stop()
        read.bind(id)
        keep.bind()
        crewId = id
        // Nothing of the last crew's sends is carried over: what waits for this one comes back from its outbox.
        binding++
        pending.clear()
        posting.clear()
        draining = false
        loading = true
        failed = false
        state = ChatState.OPEN
        canPost = true
        whyNot = ""
        left(ApiChatLeft())
        lines = emptyList()
        people = emptyMap()
        draft = ChatDraft()
        replyTo = null
        blocked = emptySet()
        blockedChanges++
        rereadPending = false
        rulesAsk = false
        afterRules = null
        rulesDeclined = null
        cursor = 0
        loaded = false
        newFromRev = null
        newToRev = Long.MAX_VALUE
    }

    /** On screen: read, then keep reading. A push for this crew is not drawn meanwhile. */
    fun start(
        context: Context,
        id: String,
    ) {
        bind(id)
        if (crewId.isBlank()) return
        app = context.applicationContext
        ChatSignals.openCrew = crewId
        ChatNotifications.cancel(context.applicationContext, crewId)
        if (poller?.isActive == true) return
        // Back on screen: Blocked members may have unblocked someone since. The first read does its own.
        if (loaded) {
            loadBlocked(rereadIfChanged = true)
            // Back on screen: poll at once rather than after a wait grown long while it was away.
            emptyPolls = 0
            wake.trySend(Unit)
        }
        // Its own job, not under the poller: the poller ends when the first read fails, and start must retry then.
        pushWake?.cancel()
        pushWake =
            viewModelScope.launch {
                launch { ChatSignals.news.filter { it == crewId }.collect { pollSoon() } }
                // "chat.refresh" on the reader's own channel: a block, a place ended, a pause or a ban changed what this chat shows.
                launch { Live.events.filter { it.type == CHAT_REFRESH && it.channel.startsWith("user:") }.collect { refreshAll() } }
            }
        live.channels(setOf("crew:$crewId"))
        live.start { pollSoon() }
        poller = viewModelScope.launch { loop() }
    }

    /** Off screen: no polls, and pushes for this crew are drawn again. */
    fun stop() {
        keep.flush(this)
        poller?.cancel()
        poller = null
        pushWake?.cancel()
        pushWake = null
        live.stop()
        if (ChatSignals.openCrew == crewId) ChatSignals.openCrew = null
    }

    /** After a failed first read. */
    fun retry() {
        failed = false
        loading = true
        poller?.cancel()
        poller = viewModelScope.launch { loop() }
    }

    /** Poll now rather than when the wait is up: after a send, or a push for this crew. */
    internal fun pollSoon() {
        emptyPolls = 0
        wake.trySend(Unit)
    }

    private suspend fun loop() {
        // What was kept shows first; the server's answer then brings what changed since.
        if (!keep.checked) restoreCache()
        if (!loaded && !first()) return
        while (state != ChatState.GONE && !failed) {
            val wait = ChatPolling.nextDelayMs(limits.pollSeconds, limits.pollMaxSeconds, emptyPolls, failures)
            withTimeoutOrNull(wait) { wake.receive() }
            // Offline with a kept chat showing: the first read is tried again, not a poll.
            if (loaded) {
                poll()
            } else if (!first()) {
                return
            }
        }
    }

    /** The first read. False when it failed and the loop should stop; true too when a kept chat shows and the phone is offline. */
    private suspend fun first(): Boolean =
        try {
            val before = read.changes
            val (page, merge) = fetchFirst()
            apply(page, fresh = true, merge = merge)
            loaded = true
            loading = false
            failed = false
            keep.ready = true
            pollOk()
            read.page(page.readRev, before, earned = page.rev > page.readRev, cursor, lines)
            loadBlocked(rereadIfChanged = keep.fromCache)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            firstFailed(e)
        }

    private suspend fun poll() {
        try {
            val before = read.changes
            val page = Api.chat(crewId, since = cursor)
            val brought = page.messages.isNotEmpty() || page.reset
            apply(page, fresh = page.reset)
            pollOk()
            rereadPendingChat()
            emptyPolls = if (brought || page.moreAfter) 0 else emptyPolls + 1
            if (page.moreAfter) wake.trySend(Unit)
            // Team posts count too, and so does an empty poll: the mark is sent again while it is behind.
            val earned = page.messages.any { !it.mine && (it.kind != "bot" || it.event.isBlank()) }
            read.page(page.readRev, before, earned, cursor, lines)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            pollFailed(e)
        }
    }

    /**
     * Takes [page] in. [fresh] is the whole chat (the allowance and the rules as the server says them);
     * with [merge] its messages are laid over what is held, as the first read after a kept chat does.
     * [cached] is a kept chat, not an answer: it is not written back, and the "new" line waits for the server.
     */
    internal fun apply(
        page: ApiChatPage,
        fresh: Boolean,
        merge: Boolean = false,
        cached: Boolean = false,
    ) {
        if (page.people.isNotEmpty()) people = page.people.associate { it.seatId to it.toPerson() }
        adoptSeat()
        state = ChatState.of(page.state).takeIf { it != ChatState.OFF } ?: ChatState.OPEN
        canPost = page.canPost
        whyNot = page.whyNot
        muted = page.muted
        limits = page.limits.toLimits()
        // A poll that leaves the allowance out keeps what is held rather than resetting it.
        if (fresh || page.left.messages >= 0) left(page.left)
        val named = serverText(page.bot.name, page.bot.nameKey)
        if (named.isNotBlank()) {
            botName = named
            keep.bot = page.bot
        }
        // A short poll may leave the rules out: it can ask for them, never take the ask back.
        if (fresh || page.rulesNeeded) rulesNeeded = page.rulesNeeded
        if (page.rulesVersion > 0) rulesVersion = page.rulesVersion
        take(page.messages, reset = fresh && !merge, confirmed = !cached)
        if (page.rev > 0) cursor = page.rev
        if (fresh && !merge) moreBefore = page.moreBefore
        if (fresh && !cached && newFromRev == null) {
            newFromRev = page.readRev
            newToRev = page.rev
        }
    }

    /** What is left today; a server that does not say leaves the whole day's allowance. */
    internal fun left(left: ApiChatLeft) {
        left.resetsAt?.let { keep.resets = it }
        messagesLeft = if (left.messages < 0) limits.messagesPerDay else left.messages
        picturesLeft = if (left.pictures < 0) limits.picturesPerDay else left.pictures
    }

    /** The reader scrolled: [upTo] is the newest message in view, or null at the bottom. */
    fun seen(upTo: Long?) = read.see(upTo, cursor, lines)

    /** The read mark the reader has earned, for [leave] to send. */
    internal fun owedRead(): Long = read.owed(cursor, lines)

    /** The page before the oldest held, when the list is scrolled up to it. */
    fun loadOlder() {
        if (ChatThread.oldest(lines) == null || !moreBefore || loadingOlder) return
        loadingOlder = true
        viewModelScope.launch {
            try {
                older()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Tried again on the next scroll to the top.
            } finally {
                loadingOlder = false
            }
        }
    }

    /** Reads the page before the oldest held into [lines]. False with nothing held to read before. */
    private suspend fun older(): Boolean {
        val before = ChatThread.oldest(lines) ?: return false
        val page = Api.chat(crewId, before = before)
        if (page.people.isNotEmpty()) people = people + page.people.associate { it.seatId to it.toPerson() }
        take(page.messages)
        moreBefore = page.moreBefore
        return true
    }

    /**
     * Finds the message [quote] points at for [onFound], reading older pages until it is held. One
     * deleted, or no longer on the server (the chat keeps only so much), gets a line saying so.
     */
    fun seek(
        quote: ChatQuote,
        onFound: (String) -> Unit,
    ) {
        if (seeking) return
        val held = lines.firstOrNull { it.id == quote.id }
        when {
            quote.deleted || held?.deleted == true -> sayGone()
            held != null -> onFound(held.id)
            !moreBefore -> sayGone()
            else -> {
                seeking = true
                loadingOlder = true
                viewModelScope.launch {
                    try {
                        while (lines.none { it.id == quote.id } && moreBefore) {
                            if (!older()) break
                        }
                        val found = lines.firstOrNull { it.id == quote.id }
                        if (found == null || found.deleted) sayGone() else onFound(found.id)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Snacks.offline { seek(quote, onFound) }
                    } finally {
                        seeking = false
                        loadingOlder = false
                    }
                }
            }
        }
    }

    /** A tapped quote's message was deleted, or is no longer kept. */
    private fun sayGone() = Snacks.info(tr(R.string.chat_gone_message))

    /** Mute or unmute. Shown at once, and put back if the server says no. */
    fun toggleMute() {
        val want = !muted
        muted = want
        viewModelScope.launch {
            try {
                val done = Api.muteChat(crewId, want)
                muted = done.muted
                limits = done.limits.toLimits()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                muted = !want
                if (e is ApiError) Snacks.error(e.message) else Snacks.offline(::toggleMute)
            }
        }
    }

    fun edit(next: ChatDraft) {
        draft = next
    }

    fun reply(line: ChatLine) {
        if (!line.deleted) replyTo = line
    }

    fun clearReply() {
        replyTo = null
    }

    internal fun clearDraft() {
        draft = ChatDraft()
        replyTo = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
