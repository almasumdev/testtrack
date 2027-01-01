package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import java.time.Instant

/*
 * What a volunteer setup asks before it does something that can't be taken back: reporting an app
 * that won't install, and giving the spot away.
 */

/** Why [appName] won't install. A fourth report ends the setup, which [last] says before Send. */
@Composable
internal fun SetupReportSheet(
    appName: String,
    last: Boolean,
    busy: Boolean,
    onSend: (reason: String, note: String, close: () -> Unit) -> Unit,
    onDismiss: () -> Unit,
    /** The setup is over: the sheet slides away by itself. */
    leaving: Boolean = false,
) {
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    val other = reason == "other"
    val ready = reason != null && (!other || note.trim().length >= INSTALL_NOTE_MIN)
    PickerSheet(
        title = tr(R.string.apps_report_title, appName),
        onDismiss = onDismiss,
        footer = { close ->
            // The warning stands with the button, read before Send however far the reasons are scrolled.
            Column(Modifier.fillMaxWidth()) {
                if (last) SetupWarn(tr(R.string.vset_fourth), Modifier.padding(bottom = 10.dp))
                Primary(tr(R.string.apps_report_send), busy = busy, enabled = ready) {
                    reason?.let { onSend(it, note.trim()) { close {} } }
                }
            }
        },
    ) {
        SheetLeaves(leaving)
        Column(Modifier.fillMaxWidth()) {
            // Takes the focus a sheet gives its first place, so the note is not open for typing unasked.
            Column(Modifier.focusable().selectableGroup()) {
                installReasons.forEach { (code, words) -> ChoiceRow(words, code == reason) { reason = code } }
            }
            // Big text breaks the field's label in two, and half of it stands over the field.
            Spacer(Modifier.height(if (LocalDensity.current.fontScale > 1.5f) 26.dp else 10.dp))
            OutlinedField(
                value = note,
                onValueChange = { note = it.take(INSTALL_NOTE_MAX) },
                label = tr(if (other) R.string.apps_report_note else R.string.vset_note),
                singleLine = false,
                minLines = 3,
                maxLines = 6,
                maxLength = INSTALL_NOTE_MAX,
                hint = if (other) tr(R.string.apps_report_say_what) else null,
                imeAction = ImeAction.Default,
            )
        }
    }
}

/** An amber line with its mark, for the one rule that costs the spot. */
@Composable
internal fun SetupWarn(
    text: String,
    modifier: Modifier = Modifier,
    center: Boolean = false,
) {
    val warn = Tt.colors.warn
    IconLine(
        Lucide.TriangleAlert,
        warn,
        AnnotatedString(text),
        TextStyles.DialogBody.copy(fontWeight = FontWeight.SemiBold),
        warn,
        modifier,
        iconSize = 15.dp,
        textAlign = if (center) TextAlign.Center else null,
    )
}

/**
 * One choice of a few in a sheet: a ring and its words, the picked one on the soft ground across the
 * whole sheet. The ground and the press run past the gutter to the sheet's edges.
 */
@Composable
internal fun ChoiceRow(
    text: String,
    picked: Boolean,
    onPick: () -> Unit,
) {
    val t = Tt.colors
    Row(
        Modifier
            .toSheetEdges()
            .heightIn(min = 48.dp)
            .background(if (picked) t.leafAccentSoft else Color.Transparent)
            .selectable(picked, role = Role.RadioButton, onClick = onPick)
            .padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(20.dp).border(
                if (picked) 6.dp else 1.5.dp,
                if (picked) t.accent else t.text4,
                CircleShape,
            ),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text,
            Modifier.weight(1f),
            style = TextStyles.PageLine,
            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
            color = if (picked) t.text else t.text2,
        )
    }
}

/** As wide as the sheet itself, over the gutter its content stands in. */
private fun Modifier.toSheetEdges(): Modifier =
    layout { measurable, constraints ->
        val more = Gutter.roundToPx() * 2
        val wide = constraints.maxWidth + more
        val row = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
        layout(constraints.maxWidth, row.height) { row.place(-more / 2, 0) }
    }

/** Letting the spot go: who gets it, and when this crew takes them again if not at once. */
@Composable
internal fun GiveBackAsk(
    setup: VolunteerSetup,
    busy: Boolean,
    onGiveBack: () -> Unit,
    onDismiss: () -> Unit,
    now: Instant = Instant.now(),
) {
    val line = tr(R.string.vset_give_line)
    val wait = setup.giveBackWait?.takeIf { it.isAfter(now) }
    Ask(
        title = tr(R.string.vset_give_title),
        body = if (wait == null) line else sentences(line, waitLine(crewShown(setup.crewName), wait, false, now, phoneHour24())),
        confirm = tr(R.string.vset_give_yes),
        onConfirm = onGiveBack,
        busy = busy,
        dismiss = tr(R.string.vset_give_keep),
        onDismiss = onDismiss,
    )
}
