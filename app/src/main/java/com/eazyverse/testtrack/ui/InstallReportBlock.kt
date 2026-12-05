package com.eazyverse.testtrack.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.pluralOf
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * What testers told the developer about an app that would not install, on the request's page.
 *
 * One card, folded to a status row that says how many testers cannot install it, and open to the
 * reasons as chips, what the testers wrote, the group address to copy (closed tests only) and a
 * Fixed it pill. Amber while open, red once it is paused; a paused request leaves Fixed it to the
 * page's foot. Only open reports are listed, so a fix starts the list clean.
 */

/** What the (i) on the group address says. Only closed tests show the address, since only they need the group. */
private const val ADDRESS_INFO = "Check this address is on your closed test's testers and a release is rolled out."

/**
 * The card for [request]'s open reports; nothing when there are none and it is not paused. [onFixed]
 * asks the page to confirm that it is fixed.
 */
@Composable
internal fun InstallReports(
    request: Request,
    busy: Boolean,
    onFixed: () -> Unit,
) {
    if (!request.unlisted && request.openReports <= 0) return
    val t = Tt.colors
    val tone = if (request.unlisted) Tone.BAD else Tone.WARN
    var open by rememberSaveable(request.unlisted) { mutableStateOf(request.unlisted) }
    val count = request.openReports
    val title =
        "$count ${pluralOf(count, "tester")} can't install it"
            .let { if (request.unlisted) "Paused: $it" else it }
    CrewCard(padding = PaddingValues(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide the reasons" else "Show the reasons") { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Lucide.TriangleAlert, null, Modifier.size(18.dp), tint = tone.ink())
            Spacer(Modifier.width(8.dp))
            Text(title, Modifier.weight(1f), style = tileStyle(15f, 20f, FontWeight.Bold), color = t.text)
            Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(18.dp), tint = t.text3)
        }
        AnimatedVisibility(open) { Details(request, busy, onFixed) }
    }
}

/** The opened card: why, in the testers' own words, where to check, and the way to say it is fixed. */
@Composable
private fun Details(
    request: Request,
    busy: Boolean,
    onFixed: () -> Unit,
) {
    val t = Tt.colors
    val reports = request.openReportList
    val notes = reports.map { it.note.trim() }.filter { it.isNotEmpty() }
    val cleared = request.reports.size - reports.size
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(t.cardLine))
        Spacer(Modifier.height(12.dp))
        if (request.unlisted) {
            Text("New testers can't take it until you fix it.", style = TextStyles.PageLine, color = t.text3)
            Spacer(Modifier.height(8.dp))
        }
        ChipRow {
            reports.map { it.shortLabel }.distinct().forEach { StatusChip(it, Tone.QUIET) }
        }
        if (notes.isNotEmpty()) {
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                notes.forEach { Text("\"$it\"", style = TextStyles.PageLine.copy(fontStyle = FontStyle.Italic), color = t.text3) }
            }
        }
        if (!request.isLive) {
            Spacer(Modifier.height(8.dp))
            SeatAddressRow(info = ADDRESS_INFO)
        }
        if (cleared > 0) {
            Text(
                "$cleared earlier ${pluralOf(cleared, "report")} cleared.",
                Modifier.padding(top = 8.dp),
                style = TextStyles.PageLine,
                color = t.text4,
            )
        }
        if (!request.unlisted && request.canFix) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End) {
                RowPill("Fixed it", PillKind.SOLID, busy = busy, onClick = onFixed)
            }
        }
        Spacer(Modifier.height(if (request.unlisted || !request.canFix) 16.dp else 10.dp))
    }
}
