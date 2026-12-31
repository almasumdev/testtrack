package com.eazyverse.testtrack.viewmodel

import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.minutesUntil
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackAction
import com.eazyverse.testtrack.ui.SnackTone
import com.eazyverse.testtrack.ui.Snacks
import java.io.InterruptedIOException

/*
 * What a sync with Play says. Every line shares one key, so each takes the place of the one before,
 * the "Checking Play" that waits included.
 */

internal const val PLAY_SYNC_KEY = "play_sync"

private fun line(
    text: String,
    tone: SnackTone = SnackTone.DONE,
    action: SnackAction? = null,
) = Snack(text, tone, action, key = PLAY_SYNC_KEY)

/** Stays until Play answers. */
internal fun checkingPlay() = Snack(tr(R.string.sync_checking), sticky = true, key = PLAY_SYNC_KEY)

/** The answer came while its owner was elsewhere, or busy with something else on the page. */
internal fun playHasChanges(onSee: () -> Unit) =
    line(tr(R.string.sync_has_changes), SnackTone.INFO, SnackAction(tr(R.string.sync_see), onSee))

internal fun upToDate() = line(tr(R.string.sync_up_to_date))

/** A closed test with a public page now. [updated]: said after an update, in the same breath. */
internal fun publicNow(
    updated: Boolean = false,
    onMarkLive: () -> Unit,
) = line(
    tr(if (updated) R.string.sync_updated_public else R.string.sync_public_now),
    action = SnackAction(tr(R.string.sync_mark_live), onMarkLive),
)

internal fun synced(keptAll: Boolean) = line(tr(if (keptAll) R.string.sync_kept else R.string.sync_updated))

internal fun syncFailed(
    text: String,
    onRetry: (() -> Unit)? = null,
) = line(text, SnackTone.ERROR, onRetry?.let { SnackAction(Snacks.TRY_AGAIN, it) })

/** The app is not the owner's to sync any more: gone, taken over, or no longer verified. */
internal val ApiError.endsSync: Boolean
    get() = isAuth || status == 403 || code == "not_found" || code == "not_verified"

/** Why a look at Play did not happen. */
internal fun lookRefused(
    error: Exception,
    onRetry: () -> Unit,
    onHowTo: () -> Unit,
): Snack {
    // Out of time, a socket's or the whole call's: we were reached, and it is Play that is slow.
    if (error is InterruptedIOException) return syncFailed(tr(R.string.sync_no_answer), onRetry)
    if (error !is ApiError) return syncFailed(Snacks.OFFLINE_LINE, onRetry)
    return when (error.code) {
        "listing_not_visible" ->
            line(tr(R.string.sync_not_visible), SnackTone.ERROR, SnackAction(tr(R.string.sync_how_to_fix), onHowTo))
        "listing_not_found" -> line(tr(R.string.sync_not_on_play), SnackTone.INFO)
        "listing_unavailable" ->
            if (error.details["reason"] == "checks_paused") {
                waiting(tr(R.string.sync_paused))
            } else {
                syncFailed(tr(R.string.sync_no_answer), onRetry)
            }
        // A minute between looks at one app is the server's own sentence; the hour's limit is ours, with the time in it.
        "rate_limited" -> waiting(if (error.details["reason"] == "sync_wait") error.message else limitLine(error))
        else -> syncFailed(error.message, onRetry.takeUnless { error.endsSync })
    }
}

private fun waiting(text: String) = line(text, SnackTone.INFO).copy(icon = Lucide.Clock)

private fun limitLine(error: ApiError): String {
    val minutes = minutesUntil(error.details["next_at"]) ?: return error.message
    return if (minutes >= 60) tr(R.string.sync_limit_hour) else trn(R.plurals.sync_limit_minutes, minutes, minutes)
}
