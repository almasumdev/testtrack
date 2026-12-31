package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.RequestNoteEdit
import com.eazyverse.testtrack.viewmodel.RequestNoteViewModel

/*
 * A request's text for testers: the box it is typed in, on Ask for feedback and in the sheet that
 * changes it, and its card on the owner's page of the request.
 */

/** What its owner wrote for testers; empty where an older server put its own words instead. */
internal val Request.testersNote: String get() = ask.takeUnless { it.trim() == GENERAL_ASK }.orEmpty()

/** The optional text for testers, up to 200 characters. */
@Composable
internal fun TestersNoteField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
) = OutlinedField(
    value = value,
    onValueChange = { onValueChange(it.take(FeedRules.ASK_MAX)) },
    label = tr(R.string.circle_ask_look_label),
    placeholder = tr(R.string.circle_ask_look_example),
    singleLine = false,
    minLines = 3,
    maxLines = 6,
    maxLength = FeedRules.ASK_MAX,
    enabled = enabled,
)

/** The text as testers see it, with Edit, or Add where there is none. A closed one only shows it. */
@Composable
internal fun RequestNoteCard(
    note: String,
    modifier: Modifier = Modifier,
    /** Null once the request is closed. */
    onEdit: (() -> Unit)?,
) {
    val none = note.isBlank()
    if (none && onEdit == null) return
    CrewCard(modifier) {
        ToolRow(
            Lucide.MessageSquareText,
            tr(R.string.circle_ask_for_testers),
            tr(if (none) R.string.circle_note_none else R.string.seat_signin_edit_seen),
        ) {
            if (onEdit != null) {
                RowPill(tr(if (none) R.string.seat_signin_edit_add else R.string.seat_signin_edit_change), PillKind.SOFT, onClick = onEdit)
            }
        }
        if (!none) {
            Spacer(Modifier.height(8.dp))
            SelectionContainer {
                Text(note, style = MaterialTheme.typography.bodySmall.typed(), color = Tt.colors.text)
            }
        }
    }
}

/** The sheet for the text being changed, over the request's page. */
@Composable
internal fun RequestNoteHost(
    notes: RequestNoteViewModel,
    feed: FeedViewModel,
) {
    val context = LocalContext.current.applicationContext
    val edit = notes.edit ?: return
    RequestNoteSheet(edit, notes.busy, onSave = { notes.save(context, feed) }, onDismiss = notes::close)
}

@Composable
internal fun RequestNoteSheet(
    edit: RequestNoteEdit,
    busy: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val request = edit.request
    PickerSheet(
        title = tr(R.string.circle_ask_for_testers),
        subtitle = request.appName,
        onDismiss = onDismiss,
        skipHalf = true,
        fitMax = 0.92f,
        leading = { AppMark(request.packageName, request.appName, request.icon, size = 44.dp) },
    ) { close ->
        // From here rather than the save itself: a save can end after the phone was turned.
        LaunchedEffect(edit.saved) { if (edit.saved) close {} }
        RequestNoteForm(edit, busy, onSave)
    }
}

@Composable
private fun ColumnScope.RequestNoteForm(
    edit: RequestNoteEdit,
    busy: Boolean,
    onSave: () -> Unit,
) = TestersEditForm(edit, busy, told = true, onSave) {
    // Room for the label, which sits on the box's top line.
    Spacer(Modifier.height(6.dp))
    TestersNoteField(edit.text, edit::type, enabled = !busy && !edit.locked)
}

@Composable
private fun RequestNotePreview(
    dark: Boolean,
    left: Int = 2,
) = TestTrackTheme(darkTheme = dark) {
    val request =
        Request(
            "r1",
            "Pocket Budget",
            "com.example.budget",
            ask = "Sign in as test@example.com / budget-demo",
            askChangesLeft = left,
        )
    Surface {
        Column(Modifier.padding(16.dp)) {
            RequestNoteCard(request.testersNote) {}
            Spacer(Modifier.height(16.dp))
            RequestNoteForm(RequestNoteEdit(request), busy = false) {}
        }
    }
}

@Preview(name = "For testers, 360dp", widthDp = 360)
@Composable
private fun RequestNoteLight() = RequestNotePreview(dark = false)

@Preview(name = "For testers, font 1.5, none left", widthDp = 360, fontScale = 1.5f)
@Composable
private fun RequestNoteBig() = RequestNotePreview(dark = false, left = 0)

@Preview(name = "For testers, dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RequestNoteDark() = RequestNotePreview(dark = true)
