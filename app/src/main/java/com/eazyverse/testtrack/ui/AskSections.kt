package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.Tt

/** The line under a price's total: what there is to pay it from. Shared with the seat page's price. */
internal val PriceLine = TextStyles.DeveloperStyle
internal val PriceLineBold = tileStyle(12.5f, 14f, FontWeight.SemiBold)

@Composable
internal fun AskAvailability(
    isLive: Boolean,
    onChange: (Boolean) -> Unit,
) = TwoChoice(
    tr(R.string.circle_ask_where),
    tr(R.string.circle_ask_where_live),
    tr(R.string.circle_ask_where_closed),
    isLive,
    onChange = onChange,
)

/** A question with two answers side by side, the one chosen filled. True is the first answer. */
@Composable
internal fun TwoChoice(
    question: String,
    first: String,
    second: String,
    firstChosen: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Text(
        question,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = Tt.colors.text,
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true to first, false to second).forEach { (isFirst, label) ->
            val selected = firstChosen == isFirst
            Box(
                Modifier
                    .weight(1f)
                    .choiceTile(
                        selected,
                        enabled = enabled,
                        shape = RoundedCornerShape(10.dp),
                        fill = Color.Transparent,
                        line = Tt.colors.glassBorderStrong,
                        chosenFill = Tt.colors.tile,
                        chosenLine = Tt.colors.tileInk,
                    ) { onChange(isFirst) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) Tt.colors.text else Tt.colors.text2)
            }
        }
    }
}

/**
 * The app a request is for, as the seat page's head without the rename: its icon with where it is
 * found on the corner, its name on up to two lines and its developer.
 */
@Composable
internal fun AskAppHead(app: AppEntry) {
    val t = Tt.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SourcedAppMark(app.pkg, app.name, app.icon, app.live, ownIcon = true)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.name.isolated(), style = AppTileName, color = t.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(
                app.developer.ifBlank { app.pkg }.isolated(),
                style = TextStyles.DeveloperStyle,
                color = t.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * What testers do with the app, said before anything is posted. A live app adds the part an owner
 * should decide knowingly: Google does not allow rewarding reviews. An app nothing has verified
 * says so in amber, with the way to the testers group's steps.
 */
@Composable
internal fun AskTrackLines(
    live: Boolean,
    verified: Boolean,
) {
    val t = Tt.colors
    var how by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (live) {
            InfoLine(
                tr(
                    R.string.circle_track_live,
                    trn(R.plurals.circle_hours, FeedRules.LIVE_AGAIN_HOURS),
                    trn(R.plurals.circle_hours, FeedRules.LIVE_OPEN_HOURS),
                ),
                icon = Lucide.Star,
            )
            InfoLine(
                AnnotatedString(tr(R.string.circle_track_google_warning)),
                tone = Tone.WARN,
                icon = Lucide.TriangleAlert,
                info = strong(R.string.circle_track_slow_info),
                infoTitle = tr(R.string.circle_track_slow_title),
                infoLook = InfoDotLook.ACCENT,
            )
        } else {
            InfoLine(
                trn(R.plurals.circle_track_closed, FeedRules.CLOSED_USE_SECONDS / 60),
                icon = Lucide.MessageSquare,
            )
        }
        if (!verified && live) {
            InfoLine(
                tr(R.string.circle_track_waiting_play),
                tone = Tone.WARN,
                icon = Lucide.CircleAlert,
                info = tr(R.string.circle_track_waiting_info),
                infoTitle = tr(R.string.circle_track_waiting_title),
                infoLook = InfoDotLook.ACCENT,
            )
        } else if (!verified) {
            // The words then the way to the steps, in one line, so the page keeps its height.
            InfoLine(
                styled(
                    R.string.circle_track_unchecked,
                    a = SpanStyle(color = t.accentInk, fontWeight = FontWeight.Bold),
                    onA = { how = true },
                ),
                tone = Tone.WARN,
                icon = Lucide.CircleAlert,
            )
        }
    }
    if (how) GroupHowToDialog(onDismiss = { how = false })
}

/**
 * What the request costs and what there is to pay it from, laid out as the seat page's price: the
 * coins tile, the total, and the balance under it, amber with Circle one tap away when it is short.
 * The balance is a skeleton until it is read. Then the rule about paying now.
 */
@Composable
internal fun AskPrice(
    reviews: Int,
    cost: Int,
    tix: Int?,
    onOpenCircle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    val short = tix != null && cost > tix
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(Lucide.Coins, 40.dp, glyph = 20.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr(R.string.circle_price_total, trn(R.plurals.common_reviews, reviews), trn(R.plurals.common_tix, cost)),
                style = AppTileName,
                color = t.text,
                maxLines = labelLines(1),
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(if (tix == null) 3.dp else 2.dp))
            when {
                tix == null -> Skeleton(width = 110.dp, height = 12.dp)
                short ->
                    Text(
                        trn(R.plurals.circle_price_short, cost - tix, trn(R.plurals.common_tix, tix), cost - tix),
                        style = PriceLineBold,
                        color = t.warn,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                else ->
                    Text(
                        trn(R.plurals.circle_price_have, tix),
                        style = PriceLine,
                        color = t.text3,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
            }
        }
        if (short) {
            Spacer(Modifier.width(8.dp))
            RowPill(tr(R.string.circle_open_circle), PillKind.SOFT, size = PillSize.SMALL, touchTarget = false, onClick = onOpenCircle)
        }
    }
    val offer = rememberVolunteerOffer()
    if (short && offer != null) {
        Spacer(Modifier.height(12.dp))
        VolunteerRow(offer)
    }
    Spacer(Modifier.height(14.dp))
    // The page's rule as drawn: a 4dp dot in text3, 10dp before the words.
    Row(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(t.text3),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            tr(R.string.circle_price_paid_now),
            Modifier.weight(1f),
            style = TextStyles.PageLine,
            color = t.text2,
        )
    }
}

/** The line over the button while something stops the request, centred; a tap goes to it. */
@Composable
internal fun AskHint(
    block: AskBlock,
    shortBy: Int,
    onSpot: () -> Unit,
) {
    val t = Tt.colors
    val (icon, tone, text) =
        when (block) {
            AskBlock.GROUP -> Triple(Lucide.TriangleAlert, t.warn, tr(R.string.seat_hint_move))
            AskBlock.SHORT -> Triple(Lucide.TriangleAlert, t.warn, trn(R.plurals.circle_hint_short, shortBy))
            AskBlock.READY -> Triple(Lucide.CircleAlert, t.accentInk, tr(R.string.circle_hint_ready))
        }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 20.dp)
            .clickable(role = Role.Button, onClick = onSpot),
        contentAlignment = Alignment.Center,
    ) {
        IconLine(icon, tone, AnnotatedString(text), TextStyles.HintStyle, tone, textAlign = TextAlign.Center, maxLines = labelLines(1))
    }
}
