package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.net.Live
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * A screen fetching again while it shows, when the server says something on it changed.
 *
 * [matters] picks the events that concern this screen out of everything on the shared socket, and
 * a burst of them is one fetch. [every] adds a plain refresh on a timer, a safety net for a
 * screen whose changes the server may not announce (none by default). Start on resume, stop on pause: a screen
 * nobody is looking at has no reason to hold a socket open.
 */
class LiveReload(
    private val who: String,
    private val scope: CoroutineScope,
    private val every: Long? = null,
    private val matters: (Live.Event) -> Boolean,
) {
    companion object {
        /** How often a screen reads again with no news, for a server that does not announce everything. */
        const val SAFETY_NET_MS = 5 * 60_000L
    }

    private var job: Job? = null
    private var channels: Set<String> = emptySet()

    fun start(reload: () -> Unit) = startBatched { reload() }

    /**
     * Like [start], but hands over the events of the window that ended in this reload, so the
     * screen can fetch only what they touched. The timer's reload comes with no events, which
     * means "anything may have changed".
     */
    fun startBatched(reload: (List<Live.Event>) -> Unit) {
        job?.cancel()
        job =
            scope.launch {
                var pending: Job? = null
                val window = mutableListOf<Live.Event>()
                launch {
                    Live.events.filter { it.reconcile || matters(it) }.collect { event ->
                        window += event
                        pending?.cancel()
                        pending =
                            launch {
                                delay(700)
                                val batch = window.toList()
                                window.clear()
                                reload(batch)
                            }
                    }
                }
                every?.let {
                    launch {
                        while (true) {
                            delay(it)
                            reload(emptyList())
                        }
                    }
                }
            }
        Live.watch(who, channels)
    }

    /** Which channels beyond your own and the feed's, kept for the next start if not showing. */
    fun channels(wanted: Set<String>) {
        channels = wanted
        if (job?.isActive == true) Live.watch(who, wanted)
    }

    fun stop() {
        job?.cancel()
        job = null
        Live.stop(who)
    }
}
