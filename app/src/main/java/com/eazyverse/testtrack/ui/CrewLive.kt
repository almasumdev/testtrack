package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.viewmodel.LiveReload
import com.eazyverse.testtrack.viewmodel.MidnightReload
import kotlinx.coroutines.CoroutineScope

internal const val OPEN_CHANGED = "open.changed"

/**
 * Whether an event concerns the crew screen: anything on one of its crews' channels, the reader's
 * own news about their seats, and the feed's "open.changed" for a crew of theirs still filling,
 * for the open crew the screen shows (its seats moved, or it filled), or, with no open crew on
 * screen, for any crew (a new one opened).
 */
internal fun crewNews(
    channel: String,
    type: String,
    ref: String?,
    crews: List<Crew>,
    openId: String? = null,
): Boolean =
    channel.startsWith("crew:") ||
        type in CREW_LIVE_TYPES ||
        (channel == "feed" && type == OPEN_CHANGED && (openId == null || ref == openId || crews.any { it.id == ref }))

/**
 * The crew screen's listening while it shows: the news that concerns it, a five-minute read as a
 * safety net, and one read just after the next local midnight (the days turn with no news).
 */
internal class CrewLiveWatch(
    scope: CoroutineScope,
    private val crews: () -> List<Crew>,
    private val open: () -> String?,
) {
    private val live =
        LiveReload("crew", scope, every = LiveReload.SAFETY_NET_MS) { crewNews(it.channel, it.type, it.ref, crews(), open()) }
    private val midnight = MidnightReload(scope)

    fun start(reload: () -> Unit) {
        live.start(reload)
        midnight.arm(reload)
    }

    fun channels(wanted: Set<String>) = live.channels(wanted)

    fun stop() {
        live.stop()
        midnight.cancel()
    }
}
