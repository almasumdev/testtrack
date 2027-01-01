package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleCheck
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular

/*
 * Tonight is done, on a running crew's page: the night's check and the day, the run as a grid of
 * its days with tonight lit, and what comes next. The day is the server's, this account's own
 * calendar, never the phone's date.
 */

/** A day's number: 12.5, in the app's figure face. */
private val DayFigure
    @Composable get() = TextStyles.SmallLine.tabular()

/** Seven days to a row, so a fortnight is two even rows. */
private const val PER_ROW = 7

@Composable
internal fun TonightDoneCard(
    crew: Crew,
    /** What comes next, such as the last night being over or when the next day begins. */
    line: String,
    /** The feedback still owed, at the card's foot. */
    foot: (@Composable () -> Unit)? = null,
) {
    FootedCard(foot) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Lucide.CircleCheck, null, Modifier.size(18.dp), tint = Status.posted)
            Spacer(Modifier.width(7.dp))
            Text(
                tr(R.string.cpage_done_title),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 22.sp),
                fontWeight = FontWeight.Bold,
            )
            StatusChip(tr(R.string.cpage_done_day, crew.ownDay, crew.ownNights), Tone.OK)
        }
        Spacer(Modifier.height(12.dp))
        DayGrid(crew.day, crew.firstNight, crew.runDays)
        Text(line, Modifier.padding(top = 10.dp), style = TextStyles.RowLine, color = Tt.colors.text3)
    }
}

/** Every day of the run as a square: those behind soft, tonight solid, the rest empty. */
@Composable
private fun DayGrid(
    today: Int,
    first: Int,
    total: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..total).chunked(PER_ROW).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { day -> DaySquare(day, today, first, Modifier.weight(1f)) }
                // A short last row keeps the same square size as the rows above it.
                repeat(PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DaySquare(
    day: Int,
    today: Int,
    first: Int,
    modifier: Modifier,
) {
    val t = Tt.colors
    val (ground, ink) =
        when {
            day == today -> Status.posted to t.inkOn(Status.posted)
            day < first -> t.track to t.text4.copy(alpha = 0.5f)
            day < today -> Status.postedSoft to Status.posted
            else -> t.track to t.text4
        }
    Box(
        modifier.heightIn(min = 30.dp).clip(RoundedCornerShape(8.dp)).background(ground),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$day",
            style = DayFigure,
            fontWeight = FontWeight.SemiBold,
            color = ink,
        )
    }
}
