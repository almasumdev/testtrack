package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserPlus
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.ui.theme.Tt

/**
 * What an invite pays and when, said before the share sheet opens: the opening line, then each rule
 * on its own line. Handed the [row] so it is drawn the same whatever the server's numbers are.
 */
@Composable
internal fun InviteSheet(
    row: InviteRow,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
) {
    val t = Tt.colors
    PickerSheet(
        title = "Invite a developer",
        onDismiss = onDismiss,
        leading = { IconTile(Lucide.UserPlus) },
        containerColor = t.sheet,
        topLine = t.sheetLine,
        handleGap = 16.dp,
        headerGap = 12.dp,
        skipHalf = true,
        fitMax = 0.9f,
    ) { close ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            row.terms.firstOrNull()?.let { Why(it) }
            Spacer(Modifier.height(12.dp))
            row.terms.drop(1).forEach {
                ReviewBullet(body = it)
                Spacer(Modifier.height(8.dp))
            }
            Actions { Primary("Share my link") { close(onShare) } }
        }
    }
}
