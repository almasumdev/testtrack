package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.data.AuthRepo
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.domain.PLAY_PACKAGE
import com.eazyverse.testtrack.domain.inviteLink
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.domain.inviteShareText
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.InviteInfo
import com.eazyverse.testtrack.net.invite
import com.eazyverse.testtrack.ui.DebugLooks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long a tap on the invite row waits for the link before it says it did not load. */
private const val LINK_WAIT_MS = 5_000L

/** Sample numbers for the debug-only invite preview ([DebugLooks.showInvitePreview]). */
private val PREVIEW_INFO =
    InviteInfo(
        code = "D2KYDAES",
        rewardNew = 100,
        rewardInviter = 100,
        startDays = 60,
        crewDays = 14,
        // The sample list in DebugLooks has eight people.
        invited = 8,
        waiting = 1,
        inCrew = 1,
        earned = 300,
    )

/**
 * The invite row on the You page. The link and its terms come from the server, and a failure here is
 * quiet: the row falls back to the plain share, which needs no account.
 */
class InviteViewModel : ViewModel() {
    /** What the server said, and whose it is: a link must never outlive the account it was made for. */
    private class Cached(
        val uid: String,
        val info: InviteInfo,
    )

    private var cached by mutableStateOf<Cached?>(null)

    /** The signed-in account's invite info, or null for anybody else's or before the server answered. */
    val info: InviteInfo?
        get() = if (DebugLooks.showInvitePreview) PREVIEW_INFO else cached?.takeIf { it.uid == AuthRepo.uid }?.info

    /** The row's line and the page's terms, or null while signed out or before the server has answered. */
    val row: InviteRow?
        get() =
            info?.let { inviteRow(it.rewardNew, it.startDays) }

    fun load(context: Context) {
        val uid = AuthRepo.uid
        if (cached?.uid != uid) cached = null
        if (uid == null) return
        viewModelScope.launch { fetchFor(context, uid) }
    }

    /**
     * What the share sheet carries. Signed out it is the plain listing link; signed in it is the
     * member's own link, loaded now if it has not been. Null when the signed-in link did not load.
     */
    suspend fun shareText(
        context: Context,
        signedIn: Boolean,
    ): String? {
        if (!signedIn && !DebugLooks.showInvitePreview) {
            cached = null
            return inviteShareText(inviteLink(PLAY_PACKAGE, null), null)
        }
        val uid = AuthRepo.uid ?: if (DebugLooks.showInvitePreview) "" else return null
        val mine = info ?: withTimeoutOrNull(LINK_WAIT_MS) { fetchFor(context, uid) }
        if (mine == null || mine.code.isBlank()) return null
        // The release package, never the debug one, so a test build shares a link that works.
        return inviteShareText(inviteLink(PLAY_PACKAGE, mine.code), mine.rewardNew.takeIf { it > 0 })
    }

    /** Fetch for [uid] and keep it, unless the account or its session changed while the call was out. */
    private suspend fun fetchFor(
        context: Context,
        uid: String,
    ): InviteInfo? {
        if (!ApiAuth.ensureIfPossible(context)) return null
        val generation = ApiSession.generation
        val fresh = fetch() ?: return null
        if (AuthRepo.uid != uid || ApiSession.generation != generation) return null
        cached = Cached(uid, fresh)
        return fresh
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
