package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.AskFailure
import com.eazyverse.testtrack.viewmodel.SheetEdit

/**
 * The inside of a sheet that changes what testers were given: [fields], who hears of it and how
 * often it can still be changed today, why a save failed, and Save. With no change left today that
 * is said first, over fields that only show what they hold.
 */
@Composable
internal fun ColumnScope.TestersEditForm(
    edit: SheetEdit,
    busy: Boolean,
    /** Testers are told of a change; false while a crew is still filling. */
    told: Boolean,
    onSave: () -> Unit,
    fields: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
    ) {
        if (edit.locked) {
            EditLine(tr(R.string.common_edit_tomorrow))
            Spacer(Modifier.height(16.dp))
        }
        fields()
        if (!edit.locked) {
            editNotice(told, edit.left)?.let {
                Spacer(Modifier.height(12.dp))
                EditLine(it)
            }
        }
        edit.error?.let {
            Spacer(Modifier.height(12.dp))
            FailureLine(AskFailure(tr(R.string.apps_edit_failed), it))
        }
    }
    Spacer(Modifier.height(18.dp))
    Primary(tr(R.string.apps_save), Modifier.fillMaxWidth(), busy = busy, enabled = edit.canSave, onClick = onSave)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun EditLine(line: String) = Text(line, style = TextStyles.SmallBody, color = Tt.colors.text2)

/** "Your testers get a notification. 2 changes left today.", or the part of it that is true and known. */
internal fun editNotice(
    told: Boolean,
    left: Int?,
): String? {
    val notified = if (told) tr(R.string.common_edit_told) else null
    val changes = left?.let { trn(R.plurals.common_edits_left, it) }
    return if (notified != null && changes != null) tr(R.string.common_join_sentences, notified, changes) else notified ?: changes
}
