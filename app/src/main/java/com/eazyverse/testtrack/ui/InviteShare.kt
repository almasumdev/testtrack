package com.eazyverse.testtrack.ui

import android.content.Context
import com.eazyverse.testtrack.viewmodel.InviteViewModel

/**
 * Opens the share sheet with the invite text: the plain listing link signed out, the member's own
 * link signed in. When that link did not load, says so in the red message instead.
 */
internal suspend fun shareInviteLink(
    context: Context,
    invite: InviteViewModel,
    signedIn: Boolean,
) {
    val text = invite.shareText(context, signedIn)
    if (text == null) {
        Snacks.show(Snack("Your invite link didn't load. Try again.", SnackTone.ERROR))
    } else {
        shareText(context, "Invite a developer", text)
    }
}
