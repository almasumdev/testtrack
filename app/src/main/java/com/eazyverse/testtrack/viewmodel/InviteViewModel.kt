package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.domain.PLAY_PACKAGE
import com.eazyverse.testtrack.domain.inviteLink
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.domain.inviteShareText
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.InviteInfo
import com.eazyverse.testtrack.net.invite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long a tap on the invite row waits for the link before it says it did not load. */
private const val LINK_WAIT_MS = 5_000L

/**
 * The You page's invite row. The link and its terms come from the server, and a failure here is
 * quiet: the row falls back to the plain share, which needs no account.
 */
class InviteViewModel : ViewModel() {
    var info by mutableStateOf<InviteInfo?>(null)
        private set

    /** The row's line and terms, or null while signed out or before the server has answered. */
    val row: InviteRow?
        get() =
            info?.let {
                inviteRow(it.rewardNew, it.rewardInviter, it.monthlyCap, it.paidRecent, it.capDays, it.startDays)
            }

    fun load(context: Context) {
        viewModelScope.launch {
            if (!ApiAuth.ensureIfPossible(context)) return@launch
            info = fetch() ?: info
        }
    }

    /**
     * What the share sheet carries. Signed out it is the plain listing link; signed in it is the
     * member's own link, loaded now if it has not been. Null when the signed-in link did not load.
     */
    suspend fun shareText(
        context: Context,
        signedIn: Boolean,
    ): String? {
        if (!signedIn) return inviteShareText(inviteLink(PLAY_PACKAGE, null), null)
        val mine =
            info ?: withTimeoutOrNull(LINK_WAIT_MS) {
                if (ApiAuth.ensureIfPossible(context)) fetch() else null
            }?.also { info = it }
        if (mine == null || mine.code.isBlank()) return null
        // The release package, never the debug one, so a test build shares a link that works.
        return inviteShareText(inviteLink(PLAY_PACKAGE, mine.code), mine.rewardNew.takeIf { it > 0 })
    }

    private suspend fun fetch(): InviteInfo? =
        try {
            Api.invite()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}
