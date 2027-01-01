package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Megaphone
import com.composables.icons.lucide.MessagesSquare
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.NoticeButton
import com.eazyverse.testtrack.domain.NoticeTarget
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.buttonOn
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.grouped
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.TapBox

/*
 * The cards that can stand at the top of a list: a notice from the team and the community, each with
 * its X in the top corner at the end side, and the free volunteer spot, a ticket with no X.
 *
 * Whether words wrap is measured before anything is drawn, so a card never changes shape after its
 * first frame. The pills take their 48dp of touch from the empty room around them.
 */

private val CardTitle = tileStyle(16f, 21f, FontWeight.SemiBold)
private val FromLine = TextStyles.SettingLine
private val NoticeText = TextStyles.DialogBody

/** The lines of a notice shown before "Show more". */
private const val NOTICE_LINES = 4

@Composable
internal fun TopCardFace(
    card: TopCard,
    onAct: () -> Unit,
    onClose: () -> Unit,
    /** The tab it stands on: a notice has no button that leads to the same one. */
    place: CardPlace = CardPlace.CIRCLE,
) = when (card) {
    is TopCard.Notice -> NoticeCard(card.notice, card.notice.buttonOn(place), onAct, onClose)
    TopCard.Community -> CommunityCard(onAct, onClose)
}

/** The width [text] takes on one line. */
@Composable
private fun widthOf(
    text: String,
    style: TextStyle,
): Dp {
    val measurer = rememberTextMeasurer()
    return with(LocalDensity.current) {
        measurer
            .measure(text, style, maxLines = 1, softWrap = false)
            .size.width
            .toDp()
    }
}

/** The room a [RowPill] takes with [label] on it. */
@Composable
private fun pillWidth(label: String): Dp = widthOf(label, MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) + 28.dp

@Composable
private fun CloseX(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = TapBox(34.dp, CircleShape, onClose, tr(R.string.common_close), modifier) {
    Icon(Lucide.X, null, Modifier.size(18.dp), tint = Tt.colors.text4)
}

/** The ticket's second line: how many spots, where that is more than one, and the nights left. */
private fun needLine(need: VolunteerNeed): String {
    val nights = trn(R.plurals.run_summary_nights_left, need.nights)
    if (need.free <= 1) return nights
    // It opens a line everywhere else, so some languages start it with a capital.
    val after = nights.replaceFirstChar { it.lowercase(Words.locale) }
    return tr(R.string.lobby_join_subtitle, trn(R.plurals.lobby_vol_spots, need.free), after)
}

/**
 * A free volunteer spot, as a ticket like the requests under it: the crew, what it needs, and what that
 * pays in all where our server says. The whole ticket opens the crew.
 */
@Composable
internal fun VolunteerTicket(
    need: VolunteerNeed,
    onSee: () -> Unit,
) {
    val t = Tt.colors
    WholeTicket(
        Modifier,
        onSee,
        stub = {
            TicketStubFigure(
                grouped(need.nightTix),
                trn(R.plurals.lobby_vol_card_pay, need.nightTix),
                word = tr(R.string.vset_a_night),
            )
        },
        role = Role.Button,
        clickLabel = tr(R.string.card_volunteer_see),
    ) {
        Column(Modifier.weight(1f).align(Alignment.CenterVertically).padding(12.dp)) {
            TicketLine(tr(R.string.lobby_join_title, crewShown(need.crew)), AppTileName, t.text) {
                Icon(Lucide.HandHeart, null, it.size(20.dp), tint = t.tileInk)
            }
            TicketLine(needLine(need), TextStyles.NoteLine, t.text3, Modifier.padding(top = 7.dp)) {
                Icon(Lucide.Moon, null, it.size(16.dp), tint = t.tileInk)
            }
            if (need.totalTix > 0) {
                TicketLine(trn(R.plurals.lobby_vol_up_to, need.totalTix), TextStyles.NoteLine, t.text3, Modifier.padding(top = 5.dp)) {
                    Image(rememberTicketMark(), null, it.size(16.dp))
                }
            }
        }
    }
}

/** One line of the ticket: its [icon] in a column of their own, level with the first line of [words]. */
@Composable
private fun TicketLine(
    words: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    icon: @Composable (Modifier) -> Unit,
) {
    // The middle of a capital letter, over the line the letters stand on.
    val middle = with(LocalDensity.current) { (style.fontSize * 0.35f).roundToPx() }
    Row(modifier) {
        Box(Modifier.width(20.dp).alignBy { it.measuredHeight / 2 + middle }, contentAlignment = Alignment.Center) { icon(Modifier) }
        Text(words, Modifier.padding(start = 10.dp).weight(1f).alignByBaseline(), style = style, color = color)
    }
}

@Composable
private fun CommunityCard(
    onJoin: () -> Unit,
    onClose: () -> Unit,
) {
    val title = tr(R.string.card_community_title)
    val join = tr(R.string.card_community_join)
    val pill: @Composable (Modifier) -> Unit = { RowPill(join, PillKind.SOFT, modifier = it, touchTarget = false, onClick = onJoin) }
    BoxWithConstraints(Modifier.fillMaxWidth().tileFrame()) {
        val oneLine = TileSide + widthOf(title, CardTitle) + 8.dp + pillWidth(join) + 56.dp <= maxWidth
        if (oneLine) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 10.dp, end = 56.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Lucide.MessagesSquare, 40.dp, glyph = 20.dp)
                Spacer(Modifier.width(12.dp))
                Text(title, Modifier.weight(1f), style = CardTitle, color = Tt.colors.text)
                pill(Modifier)
            }
            CloseX(onClose, Modifier.align(Alignment.CenterEnd))
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 48.dp, top = 9.dp, bottom = 12.dp)) {
                Row {
                    IconTile(Lucide.MessagesSquare, 40.dp, glyph = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.weight(1f).heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                        Text(title, style = CardTitle, color = Tt.colors.text)
                    }
                }
                Spacer(Modifier.height(4.dp))
                pill(Modifier.padding(start = TileSide - 10.dp))
            }
            CloseX(onClose, Modifier.align(Alignment.TopEnd))
        }
    }
}

/** A notice as the team wrote it: plain text, a long one cut with "…" until "Show more" is tapped. */
@Composable
private fun NoticeCard(
    notice: TeamNotice,
    button: NoticeButton?,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    val t = Tt.colors
    val bare = notice.text.isEmpty() && button == null
    Box(Modifier.fillMaxWidth().tileFrame()) {
        // "Show more" reaches past the text by its own padding, so the end is set line by line.
        Column(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = NoticeEnd - MorePad, top = 12.dp, bottom = if (bare) 12.dp else 14.dp),
        ) {
            Row(Modifier.padding(end = MorePad + 34.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(Lucide.Megaphone, 40.dp, glyph = 20.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr(R.string.chat_team_badge), style = FromLine, color = t.text3)
                    Text(notice.title, style = CardTitle, color = t.text)
                }
            }
            NoticeWords(notice, button, onOpen)
        }
        CloseX(onClose, Modifier.align(Alignment.TopEnd))
    }
}

/** The notice's text, then its button at the start and "Show more" or "Show less" at the end of one line. */
@Composable
private fun NoticeWords(
    notice: TeamNotice,
    button: NoticeButton?,
    onOpen: () -> Unit,
) {
    var open by rememberSaveable(notice.id) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().animateContentSize()) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth - with(LocalDensity.current) { MorePad.roundToPx() }
        val long =
            remember(notice.text, width, measurer) {
                measurer.measure(notice.text, NoticeText, constraints = Constraints(maxWidth = width)).lineCount > NOTICE_LINES
            }
        Column(Modifier.fillMaxWidth()) {
            if (notice.text.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    notice.text,
                    Modifier.padding(end = MorePad),
                    style = NoticeText,
                    color = Tt.colors.text2,
                    maxLines = if (open) Int.MAX_VALUE else NOTICE_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (button == null && !long) return@Column
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (button == null) Arrangement.End else Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (button != null) {
                    RowPill(button.label, PillKind.SOFT, modifier = Modifier.padding(top = 12.dp), touchTarget = false, onClick = onOpen)
                }
                if (long) {
                    // As tall as the pill beside it; the rest of its 48dp of touch is the card's own room.
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        InlineAction(
                            tr(if (open) R.string.apps_reports_show_less else R.string.card_notice_more),
                            Modifier.padding(top = 12.dp).heightIn(min = 34.dp),
                            words = MoreWords,
                        ) { open = !open }
                    }
                }
            }
        }
    }
}

private val MoreWords = tileStyle(13.5f, 19f, FontWeight.Bold)

/** The room a text button has either side of its words, and a notice's end padding. */
private val MorePad = 10.dp
private val NoticeEnd = 14.dp

/** From the card's edge to the words: the padding, the tile and the gap. */
private val TileSide = 62.dp

@Preview(name = "Light", widthDp = 360)
@Preview(name = "Dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun TopCardPreview() =
    TestTrackTheme {
        val need = VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20, totalTix = 240)
        val notice = TeamNotice("n1", "Short pause on Sunday")
        val button = NoticeButton("See the crews", NoticeTarget.Page(CardPlace.CREW))
        Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            VolunteerTicket(need) {}
            VolunteerTicket(need.copy(free = 2, totalTix = 0)) {}
            TopCardFace(TopCard.Notice(notice), {}, {})
            TopCardFace(TopCard.Notice(notice.copy(text = "The app may not load for a few minutes.", button = button)), {}, {})
            TopCardFace(TopCard.Community, {}, {})
        }
    }
