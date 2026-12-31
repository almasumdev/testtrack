package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.animation.animateContentSize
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Megaphone
import com.composables.icons.lucide.MessagesSquare
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.CardPlace
import com.eazyverse.testtrack.domain.NoticeButton
import com.eazyverse.testtrack.domain.NoticeTarget
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.domain.buttonOn
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import mkit.ui.TapBox

/*
 * The three cards that can stand at the top of a list: a free volunteer spot, a notice from the
 * team, and the community. Each has its X in the top corner at the end side.
 *
 * Whether words wrap is measured before anything is drawn, so a card never changes shape after its
 * first frame. The pills take their 48dp of touch from the empty room around them.
 */

private val EarnTitle = tileStyle(18f, 22f, FontWeight.Bold)
private val EarnLine = tileStyle(14f, 18f, FontWeight.SemiBold)
private val CardTitle = tileStyle(16f, 21f, FontWeight.SemiBold)
private val FromLine = TextStyles.SettingLine
private val NoticeText = TextStyles.DialogBody

/** From this text size on, the robot is small beside the title and the rest goes under them. */
private const val BIG_TEXT = 1.25f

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
    is TopCard.Volunteer -> VolunteerCard(card.need, onAct, onClose)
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

/** The one line under the title: the crew, how many it needs where that is more than one, and the nights left. */
private fun needLine(need: VolunteerNeed): String {
    val crew = crewShown(need.crew)
    return if (need.free > 1) {
        trn(R.plurals.card_volunteer_line_places, need.nights, crew, need.nights, need.free)
    } else {
        trn(R.plurals.card_volunteer_line, need.nights, crew, need.nights)
    }
}

@Composable
private fun VolunteerCard(
    need: VolunteerNeed,
    onSee: () -> Unit,
    onClose: () -> Unit,
) {
    val t = Tt.colors
    val title = tr(R.string.card_volunteer_title, need.nightTix)
    val see: @Composable () -> Unit = {
        RowPill(tr(R.string.card_volunteer_see), PillKind.SOLID, touchTarget = false, onClick = onSee)
    }
    Box(Modifier.fillMaxWidth().tileFrame(fill = t.leafAccentSoft, line = t.glassBorder)) {
        if (LocalDensity.current.fontScale >= BIG_TEXT) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TicketRobot(need.nightTix, 64.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(title, Modifier.weight(1f).padding(end = TitleEnd), style = EarnTitle, color = t.text)
                }
                Spacer(Modifier.height(10.dp))
                Text(needLine(need), style = EarnLine, color = t.text2)
                Spacer(Modifier.height(8.dp))
                see()
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(14.dp)) {
                val wraps = widthOf(title, EarnTitle) > maxWidth - RobotWidth - 14.dp - TitleEnd
                Row(verticalAlignment = if (wraps) Alignment.Top else Alignment.CenterVertically) {
                    TicketRobot(need.nightTix, RobotWidth)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, Modifier.padding(end = TitleEnd), style = EarnTitle, color = t.text)
                        Text(needLine(need), style = EarnLine, color = t.text2)
                        Spacer(Modifier.height(8.dp))
                        see()
                    }
                }
            }
        }
        CloseX(onClose, Modifier.align(Alignment.TopEnd))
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

/** A notice as the team wrote it: plain text, cut at a whole line until "Show more" is tapped. */
@Composable
private fun NoticeCard(
    notice: TeamNotice,
    button: NoticeButton?,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    val t = Tt.colors
    val bare = notice.text.isEmpty() && button == null
    Box(Modifier.fillMaxWidth().tileFrame(fill = t.glass, line = t.glassBorder)) {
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

/** The notice's text, then its button at the start and "Show more" at the end of one line. */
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
                    overflow = TextOverflow.Clip,
                )
            }
            val more = long && !open
            if (button == null && !more) return@Column
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = if (button == null) Arrangement.End else Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (button != null) {
                    RowPill(button.label, PillKind.SOFT, modifier = Modifier.padding(top = 12.dp), touchTarget = false, onClick = onOpen)
                }
                if (more) {
                    // As tall as the pill beside it; the rest of its 48dp of touch is the card's own room.
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        InlineAction(
                            tr(R.string.card_notice_more),
                            Modifier.padding(top = 12.dp).heightIn(min = 34.dp),
                            words = MoreWords,
                        ) { open = true }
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

private val RobotWidth = 96.dp

/** The room the X takes beside a title, past the card's own padding. */
private val TitleEnd = 26.dp

/** From the card's edge to the words: the padding, the tile and the gap. */
private val TileSide = 62.dp

@Preview(name = "Light", widthDp = 360)
@Preview(name = "Dark", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun TopCardPreview() =
    TestTrackTheme {
        val need = VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20)
        val notice = TeamNotice("n1", "Short pause on Sunday")
        val button = NoticeButton("See the crews", NoticeTarget.Page(CardPlace.CREW))
        Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopCardFace(TopCard.Volunteer(need), {}, {})
            TopCardFace(TopCard.Volunteer(need.copy(free = 2)), {}, {})
            TopCardFace(TopCard.Notice(notice), {}, {})
            TopCardFace(TopCard.Notice(notice.copy(text = "The app may not load for a few minutes.", button = button)), {}, {})
            TopCardFace(TopCard.Community, {}, {})
        }
    }
