package com.eazyverse.testtrack.domain

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant

/*
 * Sync with Play: what a look at Play found different, and what its owner does with it. The server
 * does the looking and keeps what it saw; the phone only says which fields to write.
 */

/** What a sync may change, in the order the sheet lists it. [wire] is the server's name for it. */
enum class SyncField(
    val wire: String,
) {
    ICON("icon"),
    NAME("name"),
    SHORT("short_description"),
    FULL("full_description"),
    DEVELOPER("developer"),
    ;

    companion object {
        fun of(wire: String): SyncField? = entries.firstOrNull { it.wire == wire }
    }
}

/** One field Play shows differently: the app's own [now], and [play]'s. */
@Serializable
data class SyncChange(
    val field: SyncField,
    val now: String,
    val play: String,
)

/** What one look at Play said. [nowPublic]: an app held as closed has a public page now. */
data class SyncLook(
    val changes: List<SyncChange>,
    val nowPublic: Boolean = false,
)

/**
 * The changes of [appId] its owner chooses from. All are ticked at first. [open] is false while the
 * owner has not seen them yet, or closed the sheet over a save still running. [problem] is why the
 * last save did not happen, said over the button. [renewed]: Play had changed again by then, so these
 * are newer changes than the ones that were saved.
 */
@Serializable
data class SyncSheet(
    val appId: String,
    val changes: List<SyncChange>,
    val ticked: Set<SyncField> = changes.map { it.field }.toSet(),
    val nowPublic: Boolean = false,
    val open: Boolean = false,
    val saving: Boolean = false,
    val problem: String? = null,
    val renewed: Boolean = false,
) {
    /** The ticked changes, to write. */
    val fields: List<SyncField> get() = changes.map { it.field }.filter { it in ticked }

    /** The listed ones left unticked: the owner keeps their own, and is not asked again until Play changes. */
    val kept: List<SyncField> get() = changes.map { it.field }.filterNot { it in ticked }

    /** Nothing ticked: the button says Keep mine. */
    val keepsAll: Boolean get() = fields.isEmpty()

    /** [field] ticked or unticked. A choice made after a failed save is a new one, so the failure goes. */
    fun toggled(field: SyncField): SyncSheet =
        if (saving) this else copy(ticked = if (field in ticked) ticked - field else ticked + field, problem = null, renewed = false)

    /** The same choice over a newer [look]: ticks stay where they were, and what is new comes ticked. */
    fun renewed(look: SyncLook): SyncSheet {
        val listed = changes.map { it.field }.toSet()
        return copy(
            changes = look.changes,
            ticked =
                look.changes
                    .map { it.field }
                    .filter { it in ticked || it !in listed }
                    .toSet(),
            nowPublic = look.nowPublic,
            saving = false,
            problem = null,
            renewed = true,
        )
    }
}

/**
 * Whole minutes from [now] to the server's [nextAt], rounded up, so the wait said is never too short;
 * null when it named no time. At least 1.
 */
fun minutesUntil(
    nextAt: String?,
    now: Instant = Instant.now(),
    ahead: Duration = ServerClock.ahead,
): Int? {
    val at = instantOf(nextAt)?.let { ServerClock.onPhone(it, ahead) } ?: return null
    val seconds = Duration.between(now, at).seconds
    return ((seconds + 59) / 60).coerceAtLeast(1).toInt()
}
