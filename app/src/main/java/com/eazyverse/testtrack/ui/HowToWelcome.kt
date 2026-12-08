package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The how-to video's welcome popup, shown once when the app opens for somebody new (the checks that
 * decide that are in MainShell). The whole video's picture, one line of what it covers, the two
 * Watch buttons, and a footer bar with the two ways out: "Don't show again" and "Close".
 *
 * Close, Back and a tap outside all only snooze it for three days. Watching does the same, then opens
 * the video. Only "Don't show again" turns it off for good.
 */

/** [onClose] takes the popup down; whatever the viewer chose has already been remembered by then. */
@Composable
internal fun HowToWelcome(onClose: () -> Unit) {
    val context = LocalContext.current
    val t = Tt.colors
    val snooze = {
        HowToCards.snoozePopup(context)
        onClose()
    }
    val watchIt = { bangla: Boolean ->
        HowToCards.snoozePopup(context)
        onClose()
        watch(context, null, bangla, from = "popup")
    }
    Dialog(onDismissRequest = snooze, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(horizontal = 22.dp)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(t.sheet),
        ) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp),
            ) {
                HowToPicture { watchIt(false) }
                Spacer(Modifier.height(14.dp))
                Text("New here? See how TestTrack works", style = TextStyles.DialogTitle, color = t.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Every step, from adding your app to getting reviews.",
                    style = TextStyles.DialogBody,
                    color = t.text2,
                )
                Spacer(Modifier.height(14.dp))
                HowToPills(onWatch = watchIt)
                Spacer(Modifier.height(14.dp))
            }
            // The footer runs to the dialog's edges, so each cell's ripple fills it and the dialog's
            // own bottom corners clip it.
            Box(Modifier.fillMaxWidth().height(1.dp).background(t.cardLine))
            Row(Modifier.fillMaxWidth().height(48.dp)) {
                FooterCell(
                    "Don't show again",
                    t.text3,
                    FontWeight.SemiBold,
                    Modifier.weight(1f),
                ) {
                    HowToCards.neverPopup(context)
                    onClose()
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(t.cardLine))
                FooterCell("Close", t.accentInk, FontWeight.Bold, Modifier.weight(1f), snooze)
            }
        }
    }
}

/** One half of the footer bar: a word centred in a full-height tap area. */
@Composable
private fun FooterCell(
    label: String,
    color: Color,
    weight: FontWeight,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier.fillMaxHeight().clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = TextStyles.DialogBody, fontSize = 14.5.sp, fontWeight = weight, color = color, maxLines = 1)
    }
}
