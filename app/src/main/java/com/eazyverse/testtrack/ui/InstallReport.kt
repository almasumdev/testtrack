package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/*
 * An app a tester cannot install, said once and in a form the developer can act on.
 *
 * The reasons are the server's own codes, so they are the same list in the app, the admin panel
 * and the developer's message. "Something else" asks for a sentence instead; any other reason may
 * carry an optional note. The developer's side of this is in InstallReportBlock.kt.
 */

/**
 * The reasons, as the server takes them, in the words the tester picks from. The server still
 * takes the old "not_available", which this list no longer offers; what the owner reads comes
 * with its words from the server, so old reports keep reading as they did.
 */
val installReasons: List<Pair<String, String>>
    get() =
        listOf(
            "not_in_group" to tr(R.string.apps_report_not_in_group),
            "no_install_button" to tr(R.string.apps_report_no_install_button),
            "not_in_country" to tr(R.string.apps_report_not_in_country),
            "not_for_phone" to tr(R.string.apps_report_not_for_phone),
            "not_found" to tr(R.string.apps_report_not_found),
            "device" to tr(R.string.apps_report_old_android),
            "stuck_install" to tr(R.string.apps_report_stuck),
            "crashes" to tr(R.string.apps_report_crashes),
            "sign_in" to tr(R.string.common_reason_sign_in),
            "other" to tr(R.string.common_reason_other),
        )

internal const val INSTALL_NOTE_MIN = 10
internal const val INSTALL_NOTE_MAX = 280

/**
 * Pick why it would not install, and add a note if it helps. "Something else" needs the note, in the
 * tester's words. The server's own message, such as the one for a third report, comes back as a snack.
 */
@Composable
fun InstallReportDialog(
    appName: String,
    onSend: (reason: String, note: String) -> Unit,
    onDismiss: () -> Unit,
    /** A slot is held for the tester, and reporting lets it go. */
    slotHeld: Boolean = false,
) {
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    val other = reason == "other"
    val ready = reason != null && (!other || note.trim().length >= INSTALL_NOTE_MIN)
    Ask(
        title = tr(R.string.apps_report_title, appName),
        body = if (slotHeld) tr(R.string.apps_report_body_slot) else tr(R.string.apps_report_body_time),
        confirm = tr(R.string.apps_report_send),
        confirmEnabled = ready,
        onConfirm = { reason?.let { onSend(it, note.trim()) } },
        onDismiss = onDismiss,
    ) {
        DropdownField(tr(R.string.apps_report_why), installReasons, reason, onPick = { reason = it })
        Spacer(Modifier.height(14.dp))
        OutlinedField(
            value = note,
            onValueChange = { note = it.take(INSTALL_NOTE_MAX) },
            label = tr(R.string.apps_report_note),
            placeholder = tr(R.string.apps_report_note_example),
            singleLine = false,
            minLines = 3,
            maxLines = 6,
            maxLength = INSTALL_NOTE_MAX,
            hint = if (other) tr(R.string.apps_report_say_what) else tr(R.string.apps_optional),
            imeAction = ImeAction.Default,
        )
    }
}
