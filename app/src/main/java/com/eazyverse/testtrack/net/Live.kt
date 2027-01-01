package com.eazyverse.testtrack.net

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.putJsonArray
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.random.Random

/**
 * The server's live events, for whichever screen is showing.
 *
 * One socket, shared. Each screen that is showing says which channels it wants with [watch], under
 * its own name, and lets go with [stop]; the socket carries all of them together and closes when
 * nobody is left. Everything that arrives comes out of [events] to every screen, and each decides
 * what concerns it, which today is always "fetch again". The event carries the change, but a
 * refetch is the one answer that cannot drift from what the server holds.
 *
 * The server keeps a connection while it hears from it, so this sends a ping frame every half
 * minute, and comes back after a drop with a growing pause rather than hammering. Your own channel
 * and the feed's are added by the server, so a screen that only needs those watches no channels.
 */
object Live {
    /** One event: which channel, what happened on it, and the id of what it happened to, if any. */
    data class Event(
        val channel: String,
        val type: String,
        val ref: String? = null,
        val seq: Long? = null,
        val reconcile: Boolean = false,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flow = MutableSharedFlow<Event>(extraBufferCapacity = 32)

    val events: SharedFlow<Event> = flow.asSharedFlow()

    private var socket: WebSocket? = null
    private val wants = mutableMapOf<String, Set<String>>()
    private var wanted: Set<String> = emptySet()
    private var running: Job? = null
    private val sequences = mutableMapOf<String, Long>()

    // Told apart so that a drop we did not ask for is the only thing that makes screens read again.
    // Closing our own socket to change channels or sign out is not a loss: nothing was missed. That
    // is kept by [socket] alone: a callback from any socket but the current one is ignored, so the
    // server's late answer to a close of ours can never count as a drop of the new socket.
    @Volatile private var lostUnexpectedly = false

    // The server refused the token the last socket opened with (close 4401, or a refused upgrade):
    // the next one swaps the pair first, however long the token should still have had.
    @Volatile private var authRefused = false

    /** The close code the server uses for a token it will not take. */
    internal const val AUTH_CLOSE = 4401

    /** Close code: what this account may see changed. The token is fine, so reconnect with it as it is. */
    internal const val ACCESS_CHANGED_CLOSE = 4403

    /** Close code: too many sockets for this account. Opening another at once only repeats it. */
    internal const val TOO_MANY_CLOSE = 4429

    /** The shortest pause before a reconnect, and the longest a growing one reaches. */
    internal const val MIN_PAUSE_MS = 2_000L
    internal const val MAX_PAUSE_MS = 60_000L

    /** Up to this much is added to every reconnect pause, so a server restart does not bring every phone back at once. */
    internal const val JITTER_MS = 1_000L

    /** A socket that stayed subscribed this long was healthy, so the pause after it starts over. */
    internal const val HEALTHY_MS = 30_000L

    /**
     * How long to wait before the next socket. [pause] is the growing one; it starts over only when
     * the socket that just ended had been subscribed for [HEALTHY_MS] or more ([subscribedForMs],
     * null if it never was), so a server that accepts and then closes at once is not hammered. A
     * "too many sockets" close waits the longest pause whatever came before.
     */
    internal fun pauseAfter(
        pause: Long,
        subscribedForMs: Long?,
        code: Int?,
    ): Long {
        val base = if (subscribedForMs != null && subscribedForMs >= HEALTHY_MS) MIN_PAUSE_MS else pause
        return if (code == TOO_MANY_CLOSE) maxOf(base, MAX_PAUSE_MS) else base
    }

    /** Whether the socket ended because the token was refused: that close code, or a refused upgrade. */
    internal fun refusedToken(
        code: Int?,
        httpStatus: Int?,
    ): Boolean = code == AUTH_CLOSE || httpStatus == 401 || httpStatus == 403

    @Synchronized
    fun reset() {
        running?.cancel()
        running = null
        lostUnexpectedly = false
        socket?.close(1000, null)
        socket = null
        sequences.clear()
        flow.tryEmit(Event("", "live.reset", reconcile = true))
    }

    /** Another account signed in without a sign-out: the socket is opened again as that one, and every screen reads again. */
    @Synchronized
    fun switched() {
        reset()
        if (wants.isNotEmpty()) connect()
    }

    /** [who] listens to these channels until [stop]. Asking again with the same set changes nothing. */
    @Synchronized
    fun watch(
        who: String,
        channels: Set<String> = emptySet(),
    ) {
        wants[who] = channels
        connect()
    }

    /** [who] is done; the socket closes once nobody is watching. */
    @Synchronized
    fun stop(who: String) {
        if (wants.remove(who) == null) return
        if (wants.isNotEmpty()) {
            connect()
            return
        }
        wanted = emptySet()
        running?.cancel()
        running = null
        socket?.close(1000, null)
        socket = null
    }

    /** Open the socket for everybody's channels together; reopened only when that set changes. */
    private fun connect() {
        val all = wants.values.flatten().toSet()
        if (all == wanted && running?.isActive == true) return
        wanted = all
        running?.cancel()
        socket?.close(1000, null)
        socket = null
        running = scope.launch { stay() }
    }

    // A sign-in after the socket gave up for want of a token: the screens already watching are
    // not asked again, so the socket opens here, on the moment a session appears.
    init {
        scope.launch {
            ApiSession.signedInState.collect { signedIn ->
                if (signedIn) synchronized(this@Live) { if (wants.isNotEmpty() && running?.isActive != true) connect() }
            }
        }
    }

    /** Connect, and connect again after a drop, for as long as somebody is watching. */
    private suspend fun stay() {
        var pause = MIN_PAUSE_MS
        val me = currentCoroutineContext().job
        // Ends by cancellation: [stop] and [watch] cancel this job, and every wait below is one.
        while (true) {
            val refused = authRefused
            authRefused = false
            val token = freshToken(refused)
            if (token == null) {
                // No session. The slot is freed under the lock the sign-in observer takes, and the session
                // is looked at again there: a sign-in that landed while the token was being read is not lost.
                synchronized(this@Live) {
                    if (running === me) running = null
                    if (me.isActive && ApiSession.signedIn && wants.isNotEmpty()) connect()
                }
                return
            }
            val closed = Job()
            // Per socket: when the server confirmed the subscription, and the code it closed with.
            var subscribedAt = 0L
            var closeCode: Int? = null
            // The token in a header, not the address: an address is written into every access log.
            val request =
                Request
                    .Builder()
                    .url(Api.url("/ws").replaceFirst("http", "ws"))
                    .header("Authorization", "Bearer $token")
                    .build()
            val listener =
                object : WebSocketListener() {
                    override fun onOpen(
                        webSocket: WebSocket,
                        response: Response,
                    ) {
                        if (!isCurrent(webSocket)) return
                        val hello =
                            buildJsonObject {
                                putJsonArray("channels") { wanted.forEach { add(JsonPrimitive(it)) } }
                            }
                        webSocket.send(hello.toString())
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String,
                    ) {
                        if (!isCurrent(webSocket)) return
                        val event = runCatching { Api.json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                        val type = event.text("type") ?: return
                        if (type == "subscribed") {
                            subscribedAt = SystemClock.elapsedRealtime()
                            synchronized(this@Live) { sequences.clear() }
                            // Only a socket that came back from a drop has missed anything.
                            if (lostUnexpectedly) {
                                lostUnexpectedly = false
                                flow.tryEmit(Event("", "live.reconnected", reconcile = true))
                            }
                            return
                        }
                        val channel = event.text("ch").orEmpty()
                        val seq = event.text("seq")?.toLongOrNull()
                        val gap =
                            synchronized(this@Live) {
                                val previous = sequences[channel]
                                if (seq != null) sequences[channel] = seq
                                seq != null && previous != null && seq != previous + 1
                            }
                        val ref = (event["data"] as? JsonObject)?.text("id")
                        flow.tryEmit(Event(channel, type, ref, seq, reconcile = gap))
                    }

                    // The server closes when the token it was opened with runs out. Answering at
                    // once ends it now, so the next socket opens with a fresh token, rather than
                    // after the server gives up waiting and events in between are missed.
                    override fun onClosing(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        webSocket.close(1000, null)
                        if (!isCurrent(webSocket)) return
                        lostUnexpectedly = true
                        closeCode = code
                        if (refusedToken(code, null)) authRefused = true
                        closed.complete()
                    }

                    override fun onClosed(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        if (!isCurrent(webSocket)) return
                        if (closeCode == null) closeCode = code
                        closed.complete()
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        if (!isCurrent(webSocket)) return
                        lostUnexpectedly = true
                        if (refusedToken(null, response?.code)) authRefused = true
                        closed.complete()
                    }
                }
            // Set under the lock the callbacks take, so none can run before it is the current one. A
            // cancelled stay (stop or a changed set ran meanwhile) must not open a socket nobody owns.
            val opened =
                synchronized(this@Live) {
                    me.ensureActive()
                    Api.http.newWebSocket(request, listener).also { socket = it }
                }
            val pinger =
                scope.launch {
                    while (isActive) {
                        delay(30_000)
                        opened.send("ping")
                    }
                }
            try {
                closed.join()
            } finally {
                // Cancelled or ended: nothing of this socket outlives its stay.
                pinger.cancel()
                synchronized(this@Live) { if (socket === opened) socket = null }
                opened.cancel()
            }
            val stayed = if (subscribedAt > 0) SystemClock.elapsedRealtime() - subscribedAt else null
            val wait = pauseAfter(pause, stayed, closeCode)
            delay(wait + Random.nextLong(JITTER_MS))
            pause = (wait * 2).coerceAtMost(MAX_PAUSE_MS)
        }
    }

    /** The current access token, refreshed first if it has lapsed. Null when nobody is signed in. */
    private suspend fun freshToken(refused: Boolean): String? =
        withContext(Dispatchers.IO) {
            val used = ApiSession.access ?: return@withContext null
            // Swap the pair if the access token is about to lapse, or its lifetime is not known
            // (an older install), or the server just refused it; the socket itself cannot tell, since
            // it only learns that from a refusal. Only the token that was used is swapped, so a
            // request that refreshed meanwhile is not followed by a second swap.
            if (ApiRefresh.socketDue(ApiSession.expiresAt, System.currentTimeMillis(), refused)) ApiRefresh.quietly(used)
            ApiSession.access
        }

    /** Whether [webSocket] is the one we are listening to; a socket we closed or replaced is not. */
    private fun isCurrent(webSocket: WebSocket): Boolean = synchronized(this) { webSocket === socket }

    private fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull
}
