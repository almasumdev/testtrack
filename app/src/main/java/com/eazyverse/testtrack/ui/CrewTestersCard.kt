package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Smartphone
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * Your app during a run: how many of the others opened it tonight, as a strip of their faces that
 * opens the full list. The day is this account's own, from the server.
 */

/** A face's disc, and the ring of the band's own colour round it that cuts neighbours apart. */
private val StripFace = 22.dp
private val StripRing = 2.dp
private val StripOverlap = 9.dp
private val StripStep = StripFace + StripRing * 2 - StripOverlap

@Composable
internal fun TestersCard(
    crew: Crew,
    mine: CrewSeat,
    actions: CrewActions,
) {
    val t = Tt.colors
    val testers = crew.testers
    val opened = crew.openedMineTonight
    CrewCard(padding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppMark(mine.packageName, mine.appName, mine.icon, size = 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    mine.appName,
                    style = TextStyles.SeatName,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(tr(R.string.cpage_card_opened_tonight, opened, testers.size), style = TextStyles.RowLine, color = t.text3)
            }
        }
        if (mine.packageName.isNotBlank() && !actions.isInstalled(mine.packageName)) {
            Spacer(Modifier.height(12.dp))
            StatusLine(Lucide.Smartphone, tr(R.string.cpage_card_not_installed), band = true) {
                RowPill(tr(R.string.common_install), PillKind.SOFT) { actions.onInstall(mine) }
            }
        }
        Spacer(Modifier.height(12.dp))
        FacesBand(testers, actions.onMembers)
        DayLine(crew)
        SeatReports(mine, tr(R.string.cpage_card_reports), title = true)
    }
}

/** The others who test this app, lit when they opened it tonight, in a band that opens the list. */
@Composable
private fun FacesBand(
    testers: List<CrewMember>,
    onMembers: () -> Unit,
) {
    val t = Tt.colors
    val band = lerp(t.bg, t.text, 0.05f)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(band)
            .clickable(role = Role.Button, onClickLabel = tr(R.string.cpage_card_see_testers), onClick = onMembers)
            .heightIn(min = 36.dp)
            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxWithConstraints(Modifier.weight(1f)) {
            // As many as fit, those who opened it first; a crew is a fortnight's 14 at most, so this is only a guard.
            val room = ((maxWidth - (StripFace + StripRing * 2)) / StripStep).toInt() + 1
            Row(horizontalArrangement = Arrangement.spacedBy(-StripOverlap)) {
                testers.sortedByDescending { it.openedMineToday }.take(room.coerceAtLeast(0)).forEach { Tester(it, band) }
            }
        }
        Icon(Lucide.ChevronRight, null, Modifier.size(18.dp), tint = t.text4)
    }
}

@Composable
private fun Tester(
    member: CrewMember,
    ring: androidx.compose.ui.graphics.Color,
) {
    Box(
        Modifier
            .size(StripFace + StripRing * 2)
            .clip(CircleShape)
            .background(ring)
            .padding(StripRing),
    ) {
        Box(Modifier.size(StripFace).alpha(if (member.openedMineToday) 1f else 0.32f)) {
            Avatar(
                member.photo,
                initialOf(member.name),
                size = StripFace,
                letterStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
            )
        }
    }
}

/** The day on the left, and how many testers keep it counting on the right, with the (i) for why. */
@Composable
private fun DayLine(crew: Crew) {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr(R.string.cpage_card_day, crew.ownDay), Modifier.weight(1f), style = TextStyles.SmallLine, color = t.text4)
        Text(tr(R.string.cpage_card_keep_counting, CrewRules.FLOOR), style = TextStyles.SmallLine, color = t.text4)
        // The slot is 24dp but sits in a 16dp box, so the line keeps its height.
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            InfoDot(
                tr(R.string.cpage_card_counting_info),
                t.text3,
                Modifier.wrapContentSize(unbounded = true),
                iconInset = 5.dp,
                look = InfoDotLook.STILL,
                slot = 24.dp,
            ) {
                CalloutLine(
                    AnnotatedString(
                        tr(
                            R.string.cpage_card_google_asks,
                            trn(R.plurals.cpage_count_testers, CrewRules.FLOOR),
                            trn(R.plurals.cpage_card_google_asks_nights, crew.runDays),
                        ),
                    ),
                )
            }
        }
    }
}
