package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AskFailure
import com.eazyverse.testtrack.viewmodel.SheetEdit

/**
 * What testers were given, as they see it, with Edit, or Add where there is nothing. Changed as
 * often as today allows, it says so instead. Its icon stands under and over those of the [AskRow]s
 * around it.
 */
@Composable
internal fun TestersEditCard(
    icon: ImageVector,
    title: String,
    /** The line under the title while there is nothing; null once testers have something. */
    none: String?,
    /** How often it can still be changed today; null when the server does not say. */
    left: Int?,
    modifier: Modifier = Modifier,
    /** Null where it can only be read. */
    onEdit: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val spent = onEdit != null && left != null && left <= 0
    CrewCard(modifier, padding = PaddingValues(start = 10.dp, end = 10.dp, top = 9.dp, bottom = if (none == null) 12.dp else 9.dp)) {
        ToolRow(
            icon,
            title,
            if (spent) tr(R.string.common_edit_tomorrow) else none ?: tr(R.string.seat_signin_edit_seen),
            tile = 40.dp,
        ) {
            if (onEdit != null && !spent) {
                val label = if (none == null) R.string.seat_signin_edit_change else R.string.seat_signin_edit_add
                RowPill(tr(label), PillKind.SOFT, onClick = onEdit)
            }
        }
        if (none == null) Box(Modifier.padding(start = 6.dp, top = 6.dp)) { content() }
    }
}

/**
 * The sheet that changes what testers were given: the app it is about, the [fields] and Save, which
 * stays in view with why the last save failed. It closes itself once [edit] is saved.
 */
@Composable
internal fun TestersEditSheet(
    title: String,
    appName: String,
    edit: SheetEdit,
    busy: Boolean,
    /** Who is told of a change; null when nobody is. */
    notified: String?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    leading: @Composable () -> Unit,
    fields: @Composable ColumnScope.() -> Unit,
) {
    PickerSheet(
        title = title,
        subtitle = appName,
        onDismiss = onDismiss,
        leading = leading,
        footer = { close ->
            // From here rather than the save itself: a save can end after the phone was turned.
            LaunchedEffect(edit.saved) { if (edit.saved) close {} }
            Column {
                edit.error?.let {
                    FailureLine(AskFailure(tr(R.string.apps_edit_failed), it))
                    Spacer(Modifier.height(12.dp))
                }
                Primary(tr(R.string.apps_save), Modifier.fillMaxWidth(), busy = busy, enabled = edit.canSave, onClick = onSave)
            }
        },
    ) { TestersEditFields(notified, edit.left, fields) }
}

/** Who hears of a change and how often there can still be one today, over the [fields]. */
@Composable
internal fun ColumnScope.TestersEditFields(
    notified: String?,
    left: Int?,
    fields: @Composable ColumnScope.() -> Unit,
) {
    editNotice(notified, left)?.let {
        Text(it, style = TextStyles.SmallBody, color = Tt.colors.text2)
        Spacer(Modifier.height(12.dp))
    }
    fields()
}

/** "Your testers get a notification. 2 changes left today.", or the part of it that is true and known. */
internal fun editNotice(
    notified: String?,
    left: Int?,
): String? {
    val changes = left?.let { trn(R.plurals.common_edits_left, it) }
    return if (notified != null && changes != null) tr(R.string.common_join_sentences, notified, changes) else notified ?: changes
}
