package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Calendar
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Ticket
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.PrivateTest

/*
 * An owner asked the reader to test their app: a row over every Crew tab until it is answered,
 * and the sheet that answers it. The app's name and icon are all an invite shows; its package and
 * sign-in come with yes.
 */

/** The invites waiting for an answer, one row each, over whichever tab shows. */
@Composable
internal fun PrivateInviteRows(
    invites: List<PrivateTest>,
    onOpen: (PrivateTest) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (invites.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(AppRowGap)) {
        invites.forEach { invite ->
            val see = { onOpen(invite) }
            AppRow(
                tr(R.string.lobby_invite_from, invite.ownerName),
                invite.packageName,
                invite.icon,
                note = AnnotatedString(tr(R.string.lobby_invite_row_line, invite.appName)),
                end = AppEnd.Pill(tr(R.string.lobby_invite_see), onClick = see),
                onClick = see,
                opens = false,
                iconName = invite.appName,
            )
        }
    }
}

/** Accept or decline one invite. [onAccept] and [onDecline] get a way to close the sheet. */
@Composable
internal fun PrivateInviteSheet(
    invite: PrivateTest,
    busy: Boolean,
    onAccept: (close: () -> Unit) -> Unit,
    onDecline: (close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    PickerSheet(
        title = tr(R.string.lobby_invite_title, invite.appName),
        onDismiss = onDismiss,
        subtitle = tr(R.string.lobby_invite_subtitle_from, invite.ownerName),
        subtitleSingleLine = true,
        skipHalf = true,
        leading = { AppMark(invite.packageName, invite.appName, invite.icon) },
    ) { close ->
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SheetLine(Lucide.Play, AnnotatedString(tr(R.string.lobby_invite_open_when)))
                SheetLine(Lucide.Eye, strong(R.string.lobby_invite_only_owner, invite.ownerName))
                SheetLine(Lucide.Ticket, AnnotatedString(tr(R.string.lobby_invite_no_rules)))
                SheetLine(Lucide.Calendar, AnnotatedString(tr(R.string.lobby_invite_ends_when, crewShown(invite.crewName))))
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Secondary(tr(R.string.lobby_invite_decline), Modifier.weight(1f), enabled = !busy) { onDecline { close {} } }
                Primary(tr(R.string.lobby_invite_accept), Modifier.weight(1f), busy = busy) { onAccept { close {} } }
            }
        }
    }
}
