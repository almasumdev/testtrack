package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.RefreshCw
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * The owner's own card on a running crew's page, from docs/crew.md: tell the crew a newer version
 * is out, which only works from a copy Play put on their phone, and mark the app down tonight.
 *
 * Each part is its own row and shows only when it can be used. Update appears once this phone has
 * a Play copy newer than what the crew has (or the crew has none told yet); Down tonight stays,
 * and says when it is already on.
 */

/**
 * The owner's Update and Down tonight, under their Your app card.
 *
 * [canMarkDown] is false once the owner's own nights are over (the crew is still on its last
 * night): the server only takes a down night between day 1 and the last day. With neither part
 * to show, the card is not drawn at all.
 */
@Composable
internal fun OwnerToolsCard(
    mine: CrewSeat,
    actions: CrewActions,
    canMarkDown: Boolean = true,
) {
    // With no version told to the crew yet any Play copy is allowed: the first tap sets it.
    val crewHas = mine.versionCode
    val canUpdate = actions.updateBlocked(mine) == null
    if (!canUpdate && !canMarkDown) return
    val left = tr(R.string.run_tools_downs_left, mine.downsLeft, CrewRules.DOWN_NIGHTS)
    Box(Modifier.padding(top = 8.dp)) {
        CrewCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.run_tools_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                ToolsInfo(canUpdate)
            }
            if (canUpdate) {
                val phone =
                    actions.localVersionName(mine.packageName).ifBlank { actions.localVersion(mine.packageName)?.toString().orEmpty() }
                val line =
                    when {
                        phone.isBlank() -> tr(R.string.run_tools_new_version)
                        crewHas == null -> tr(R.string.run_tools_play_has, phone)
                        else -> tr(R.string.run_tools_play_and_crew, phone, mine.versionName.ifBlank { crewHas.toString() })
                    }
                ToolRow(Lucide.RefreshCw, tr(R.string.run_tools_update), line, Modifier.padding(top = 10.dp)) {
                    RowPill(tr(R.string.run_tools_notify), PillKind.SOLID, busy = actions.telling) { actions.onTellUpdate(mine) }
                }
            }
            if (canMarkDown) {
                ToolRow(Lucide.Moon, tr(R.string.run_tools_down), left, Modifier.padding(top = if (canUpdate) 12.dp else 10.dp)) {
                    when {
                        mine.offTonight -> StatusChip(tr(R.string.run_tools_down_on), Tone.OK, Lucide.Check)
                        mine.downsLeft <= 0 -> StatusChip(tr(R.string.run_tools_down_none), Tone.QUIET)
                        else ->
                            RowPill(tr(R.string.run_tools_down_turn_on), PillKind.SOFT, busy = actions.marking) { actions.onMarkDown(mine) }
                    }
                }
            }
        }
    }
}

/** One action of the card: its tile, its name over a quiet line (up to two), and what to tap or read at the end. */
@Composable
internal fun ToolRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    line: String,
    modifier: Modifier = Modifier,
    end: @Composable () -> Unit,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyles.SettingTitle, color = Tt.colors.text, maxLines = labelLines(1), overflow = TextOverflow.Ellipsis)
            Text(line, style = TextStyles.RowLine, color = Tt.colors.text3, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        end()
    }
}

/** The (i) after the card's title: what the two parts do. */
@Composable
private fun ToolsInfo(update: Boolean) {
    // A 24dp slot in a 16dp box, so the (i) is no taller than the title it follows.
    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
        InfoDot(
            tr(R.string.run_tools_title),
            Tt.colors.text3,
            Modifier.wrapContentSize(unbounded = true),
            iconInset = 5.dp,
            look = InfoDotLook.STILL,
            slot = 24.dp,
        ) {
            if (update) {
                CalloutLine(AnnotatedString(tr(R.string.run_tools_update_explain)))
            }
            CalloutLine(AnnotatedString(trn(R.plurals.run_tools_down_explain, CrewRules.DOWN_NIGHTS)))
        }
    }
}
