package com.eazyverse.testtrack.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.User
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt

// The pieces the testers group sheet is built from, kept apart from the sheet (GroupSheet.kt),
// which decides which of them each state shows.

/** Which group the sheet is about, under the line that says why. Nothing while its address is not known. */
@Composable
internal fun GroupAddress(address: String) {
    if (address.isEmpty()) return
    Text(
        address.isolated(),
        Modifier.padding(top = 8.dp),
        style = TextStyles.BodyLine,
        fontWeight = FontWeight.SemiBold,
        color = Tt.colors.text,
    )
}

/**
 * The account the check is about, in the same place in every state so the eye has an anchor.
 * 64 high, one hairline, the initial in a ringed circle, and under the address where things
 * stand. While [running] a thin line moves along the foot of the row.
 */
@Composable
internal fun GroupAccountRow(
    email: String,
    status: String,
    tone: Color,
    icon: ImageVector?,
    running: Boolean,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(TileRadius)
    val name = email.ifBlank { tr(R.string.sys_group_this_account) }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .border(1.dp, t.cardLine, shape),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).border(1.dp, t.ring, CircleShape)) {
                Avatar(
                    photo = "",
                    letter = initialOf(name),
                    size = 36.dp,
                    letterStyle = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.isolated(),
                    style = TextStyles.BodyLine,
                    fontWeight = FontWeight.SemiBold,
                    color = t.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) {
                        Icon(icon, null, Modifier.size(13.dp), tint = tone)
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        status,
                        style = TextStyles.RowLine,
                        color = tone,
                        maxLines = labelLines(1),
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (running) {
            ThinBar(Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The three steps of joining. After the group was opened the first is ticked and the second is the one to do. */
@Composable
internal fun GroupSteps(opened: Boolean) {
    val t = Tt.colors
    Column(Modifier.fillMaxWidth()) {
        StepRow(1, tr(R.string.sys_group_step_open), now = !opened, done = opened)
        StepRow(2, strong(R.string.sys_group_step_join), now = opened)
        Text(
            tr(R.string.sys_group_step_join_note),
            Modifier.padding(start = 34.dp).offset(y = (-5).dp),
            style = TextStyles.QuietLine,
            color = t.text3,
        )
        StepRow(3, tr(R.string.sys_group_step_return), now = false)
    }
}

/** What to check after a second no: one plain row, no card. */
@Composable
internal fun GroupHints() {
    HintRow(
        Lucide.User,
        tr(R.string.sys_group_hint_account),
        AnnotatedString(tr(R.string.sys_group_hint_account_answer)),
    )
}

@Composable
private fun HintRow(
    icon: ImageVector,
    ask: String,
    answer: AnnotatedString,
) {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, size = 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ask,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 17.sp),
                fontWeight = FontWeight.SemiBold,
                color = t.text,
            )
            Text(
                answer,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 15.sp),
                color = t.text3,
            )
        }
    }
}
