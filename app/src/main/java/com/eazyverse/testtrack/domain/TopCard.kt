package com.eazyverse.testtrack.domain

import kotlinx.serialization.Serializable
import java.net.URI
import java.time.Instant

/*
 * The one card at the top of a tab's list, and what the phone remembers about it for one account:
 * which notices were closed, how often the community was asked about, and when the volunteer card
 * may come back.
 */

/** Where a card can stand. */
enum class CardPlace { CIRCLE, CREW, APPS }

/** The card at the top of the list. */
sealed interface TopCard {
    data class Notice(
        val notice: TeamNotice,
    ) : TopCard

    data class Volunteer(
        val need: VolunteerNeed,
    ) : TopCard

    data object Community : TopCard
}

/** A notice from the team, its words as they were written. */
data class TeamNotice(
    val id: String,
    val title: String,
    val text: String = "",
    val button: NoticeButton? = null,
    val endsAt: Instant? = null,
)

data class NoticeButton(
    val label: String,
    val target: NoticeTarget,
)

/** What a notice's button opens: a page of the app, or a link. */
sealed interface NoticeTarget {
    data class Page(
        val place: CardPlace,
    ) : NoticeTarget

    data class Link(
        val url: String,
    ) : NoticeTarget
}

/** The pages a notice can open, by the names our server gives them. */
private val PAGES = mapOf("circle" to CardPlace.CIRCLE, "crew" to CardPlace.CREW, "apps" to CardPlace.APPS)

/** What [target] opens; null for a page this build does not know and for anything but an https link. */
fun noticeTarget(target: String): NoticeTarget? {
    PAGES[target]?.let { return NoticeTarget.Page(it) }
    val link = runCatching { URI(target) }.getOrNull() ?: return null
    return if (link.scheme.equals("https", ignoreCase = true) && !link.host.isNullOrBlank()) NoticeTarget.Link(target) else null
}

/** The button the notice shows on [place]: none that opens the tab it is on. */
fun TeamNotice.buttonOn(place: CardPlace): NoticeButton? = button?.takeIf { it.target != NoticeTarget.Page(place) }

/**
 * The newest notice to show: not past its end [now], and not in [closed], which is what was closed
 * here and what waits for the next open.
 */
fun List<TeamNotice>.toShow(
    closed: Collection<String>,
    now: Instant,
): TeamNotice? = firstOrNull { it.id !in closed && (it.endsAt == null || it.endsAt > now) }

/** A running crew with a free volunteer spot this account can take. */
data class VolunteerNeed(
    val crewId: String,
    val crew: String,
    /** Nights left to volunteer in. */
    val nights: Int,
    val nightTix: Int,
    val free: Int = 1,
)

/** What the phone remembers about the cards and the community dialog, for one account. */
@Serializable
data class TopCardMemory(
    /** Notices closed here, the latest last. Our server is told too; this is for before it has heard. */
    val closedNotices: List<String> = emptyList(),
    val community: CommunityMemory = CommunityMemory(),
    val volunteer: VolunteerMemory = VolunteerMemory(),
    /** The offer of notifications had to stand back for a card: the next open is kept free for it. */
    val offerWaits: Boolean = false,
) {
    fun closeNotice(id: String): TopCardMemory = copy(closedNotices = (closedNotices - id + id).takeLast(KEPT_IDS))
}

/** How often the community was asked about. */
@Serializable
data class CommunityMemory(
    /** When this account was first seen on this phone; 0 before that. */
    val since: Long = 0,
    /** How many times the dialog has come, and when it last did. */
    val asks: Int = 0,
    val askedAt: Long = 0,
    /** A place was opened, or "Don't show again" was tapped: nothing asks again. */
    val over: Boolean = false,
    /** The card has had its one open. */
    val carded: Boolean = false,
) {
    /** The dialog has come for the last time. */
    val lastAsk: Boolean get() = asks >= MOST_ASKS

    fun dialogDue(now: Long): Boolean =
        !over &&
            when {
                since == 0L -> false
                // The first open that has room for it, so an update brings it at once.
                asks == 0 -> true
                asks < MOST_ASKS -> passed(askedAt, now, if (asks == 1) SECOND_ASK_MS else THIRD_ASK_MS)
                else -> false
            }

    val cardDue: Boolean get() = !over && lastAsk && !carded

    fun asked(now: Long): CommunityMemory = copy(asks = asks + 1, askedAt = now)

    companion object {
        const val MOST_ASKS = 3
        private const val SECOND_ASK_MS = 3 * DAY_MS
        private const val THIRD_ASK_MS = 7 * DAY_MS
    }
}

/** The volunteer cards closed so far. */
@Serializable
data class VolunteerMemory(
    /** The crews whose card was closed. It never comes back for one of them. */
    val crews: List<String> = emptyList(),
    val closes: Int = 0,
    val closedAt: Long = 0,
) {
    fun due(
        crewId: String,
        now: Long,
    ): Boolean = crewId !in crews && (closes == 0 || passed(closedAt, now, if (closes >= MANY_CLOSES) MONTH_MS else WEEK_MS))

    fun close(
        crewId: String,
        now: Long,
    ): VolunteerMemory = VolunteerMemory((crews - crewId + crewId).takeLast(KEPT_IDS), closes + 1, now)

    private companion object {
        const val MANY_CLOSES = 3
        const val WEEK_MS = 7 * DAY_MS
        const val MONTH_MS = 30 * DAY_MS
    }
}

private const val DAY_MS = 24 * 60 * 60_000L

/** The latest ids kept, so the memory does not grow for good. */
private const val KEPT_IDS = 40

/** Whether [wait] has gone by since [from]. With the clock turned back since then, it has not. */
private fun passed(
    from: Long,
    now: Long,
    wait: Long,
): Boolean = now - from >= wait
