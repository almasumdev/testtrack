package com.eazyverse.testtrack.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.CircleDashed
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide

/*
 * One app in the seat sheet's list, in the app's own row. One that can go in is tapped; one that
 * can't is faded and says why, and does nothing.
 */

@Composable
internal fun SeatAppTile(
    app: AppEntry,
    line: String,
    mark: SeatMark,
    blocked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) = AppRow(
    app.name,
    app.pkg,
    app.icon,
    modifier,
    note = AnnotatedString(line),
    noteTone =
        when (mark) {
            SeatMark.READY -> Tone.OK
            SeatMark.TODO -> Tone.ACCENT
            SeatMark.LOCK, SeatMark.WAIT -> null
        },
    noteMark = markIcon(mark),
    onClick = onClick,
    dimmed = blocked,
    ownIcon = true,
)

private fun markIcon(mark: SeatMark): ImageVector =
    when (mark) {
        SeatMark.READY -> Lucide.CircleCheck
        SeatMark.TODO -> Lucide.CircleDashed
        SeatMark.LOCK -> Lucide.Lock
        SeatMark.WAIT -> Lucide.Hourglass
    }
