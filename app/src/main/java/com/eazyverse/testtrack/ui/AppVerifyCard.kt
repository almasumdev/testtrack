package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.AskFailure
import com.eazyverse.testtrack.viewmodel.actionFailure

/**
 * An app nothing has verified, as a plain card: what to do in one line, with the other ways it gets
 * verified behind the (i). A closed test gets the group's address and the steps; a live app only
 * waits for Play, so it has neither. Verify now asks Play again at once.
 *
 * With [move] the same card is for a verified closed app still on an older group: it says there is
 * a new one, with its address to add beside the old one.
 */
@Composable
internal fun AppVerifyCard(
    live: Boolean,
    busy: Boolean,
    move: Boolean = false,
    onVerify: () -> Unit,
) {
    var how by remember { mutableStateOf(false) }
    val t = Tt.colors
    CrewCard(padding = PaddingValues(16.dp)) {
        Text(
            when {
                live -> tr(R.string.apps_waiting_play)
                move -> tr(R.string.apps_verify_move_title)
                else -> tr(R.string.apps_verify_add_group)
            },
            style = tileStyle(18f, 23f, FontWeight.SemiBold),
            color = t.text,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                when {
                    live -> tr(R.string.apps_verify_live_body)
                    move -> tr(R.string.apps_verify_move_body)
                    else -> tr(R.string.apps_verify_closed_body)
                },
                Modifier.weight(1f, fill = false),
                style = TextStyles.PageLine,
                color = t.text2,
            )
            // The (i) in a 24dp slot, 2dp after the words, its round 22dp. The other ways verify an
            // app; they do not move one, so a move has none.
            if (!move) {
                InfoDot(
                    tr(R.string.apps_verify_other_title),
                    t.text3,
                    Modifier.padding(start = 2.dp),
                    iconInset = 5.dp,
                    look = InfoDotLook.ACCENT,
                    round = 22.dp,
                    slot = 24.dp,
                ) {
                    Text(tr(R.string.apps_verify_other_body), style = TextStyles.PageLine, color = t.text2)
                }
            }
        }
        if (!live) {
            Spacer(Modifier.height(12.dp))
            SeatAddressRow()
            Spacer(Modifier.height(4.dp))
            InlineAction(tr(R.string.apps_how_to_add), Modifier.offset(x = (-8).dp)) { how = true }
        }
        Spacer(Modifier.height(if (live) 16.dp else 10.dp))
        Primary(tr(R.string.apps_verify_now), busy = busy, onClick = onVerify)
    }
    if (how) GroupHowToDialog(onDismiss = { how = false })
}

/**
 * [AppVerifyCard] for an app that has to be given our new testers group before it can go on, on the
 * pages that wait for it. [failure] is why the last Verify now did not do it.
 */
@Composable
internal fun GroupMoveCard(
    busy: Boolean,
    failure: AskFailure?,
    modifier: Modifier = Modifier,
    onVerify: () -> Unit,
) {
    Column(modifier) {
        AppVerifyCard(live = false, busy = busy, move = true, onVerify = onVerify)
        failure?.let {
            Spacer(Modifier.height(10.dp))
            FailureLine(it)
        }
    }
}

/** Why the last Verify now failed, as the card says it; null when nothing did. */
internal fun AppsViewModel.verifyFailure(): AskFailure? =
    actionError?.let { actionFailure(tr(R.string.apps_action_failed), it, actionErrorKey) }
