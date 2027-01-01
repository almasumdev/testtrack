package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquareText
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.AskLook
import com.eazyverse.testtrack.domain.FeedbackTime
import com.eazyverse.testtrack.domain.NightAsk
import com.eazyverse.testtrack.domain.crewShown
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/*
 * The private feedback a member still owes on Google Play, asked for at the foot of the card about
 * tonight: on the Run tab and on a crew's page, the same one. How loudly is [NightAsk.look]'s to say.
 */

private val AskTitle = tileStyle(17f, 22f, FontWeight.Bold)
private val AskTitleQuiet = tileStyle(14.5f, 19f, FontWeight.SemiBold)
private val AskLine = tileStyle(13.5f, 19f, FontWeight.Normal)

/** The ask of [night], or nothing when no app can be written for. Its button starts the run over all of them. */
internal fun feedbackFoot(
    night: Night,
    actions: CrewActions,
): (@Composable () -> Unit)? {
    val ask = night.step.ask ?: return null
    return { FeedbackAsk(ask, night.stops, night.askCrew) { actions.onFeedbackRun(night.stops) } }
}

/** It reaches the card's edges: a band of the card, not a card in it. */
@Composable
internal fun FeedbackAsk(
    ask: NightAsk,
    stops: List<FeedbackStop>,
    /** Whose nights are counted, for somebody in more than one crew. */
    crewName: String?,
    onStart: () -> Unit,
) {
    val only = stops.singleOrNull()
    val title = if (only != null) tr(R.string.night_ask_need_one, only.label) else trn(R.plurals.night_ask_need, ask.count)
    if (ask.look == AskLook.QUIET) {
        QuietAsk(title, quietLine(ask, crewName), if (only != null) R.string.run_action_write else R.string.cpage_feedback_start, onStart)
        return
    }
    val t = Tt.colors
    val warm = ask.look != AskLook.CLEAR
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (warm) t.warnBg else softBand())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
            if (ask.look == AskLook.LATE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Lucide.MessageSquareText, 32.dp, Tone.WARN, filled = true, corner = 10.dp, glyph = 17.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(title, Modifier.weight(1f), style = AskTitle, color = t.warn)
                }
                Spacer(Modifier.height(8.dp))
            } else {
                val ink = if (warm) t.warn else t.accentInk
                IconLine(Lucide.MessageSquareText, ink, AnnotatedString(title), AskTitle, t.text, iconSize = 18.dp, gap = 8.dp)
                Spacer(Modifier.height(3.dp))
            }
            Text(askLine(ask, crewName), style = AskLine, color = t.text2)
        }
        if (only == null) {
            Spacer(Modifier.height(12.dp))
            AskIcons(stops)
        }
        Spacer(Modifier.height(14.dp))
        val words = tr(if (only != null) R.string.night_ask_write else R.string.night_ask_start)
        if (ask.main) Primary(words, onClick = onStart) else Outlined(words, Modifier.fillMaxWidth(), onTint = true, onClick = onStart)
    }
}

/** One row under tonight's tests: how many, by when, and a small button, which goes under the words at large text. */
@Composable
private fun QuietAsk(
    title: String,
    line: String,
    button: Int,
    onStart: () -> Unit,
) {
    val t = Tt.colors
    val large = LocalDensity.current.fontScale > 1.3f
    val words = @Composable { modifier: Modifier ->
        Column(modifier.semantics(mergeDescendants = true) {}) {
            IconLine(Lucide.MessageSquareText, t.accentInk, AnnotatedString(title), AskTitleQuiet, t.text, iconSize = 16.dp, gap = 8.dp)
            Text(line, Modifier.padding(top = 1.dp), style = TextStyles.RowLine, color = t.text3)
        }
    }
    val pill = @Composable { RowPill(tr(button), PillKind.SOFT, onClick = onStart) }
    val band = Modifier.fillMaxWidth().background(softBand()).heightIn(min = 60.dp)
    if (large) {
        Column(band.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
            words(Modifier.fillMaxWidth())
            pill()
        }
    } else {
        Row(
            band.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            words(Modifier.weight(1f))
            pill()
        }
    }
}

/** The apps to write for, in the run's order and always on one line: past eight the last place counts the rest. */
@Composable
private fun AskIcons(stops: List<FeedbackStop>) {
    val shown = if (stops.size > SEATS_IN_ROW) stops.take(SEATS_IN_ROW - 1) else stops
    val more = stops.size - shown.size
    val said = stops.map { it.label }.reduce { all, next -> tr(R.string.common_list_sep, all, next) }
    CrewAppIconStrip(shown.size + if (more > 0) 1 else 0, said) { side ->
        shown.forEach { stop -> key(stop.seatId) { AppMark(stop.packageName, stop.label, stop.iconUrl.orEmpty(), size = side) } }
        if (more > 0) MoreApps(more, side)
    }
}

/** How many more there are, in an app's place: the figure fits the place, whatever the text size. */
@Composable
private fun MoreApps(
    count: Int,
    side: Dp,
) {
    val shape = RoundedCornerShape(appIconCorner(side))
    val size = with(LocalDensity.current) { (side * 0.39f).toSp() }
    Box(
        Modifier
            .size(side)
            .clip(shape)
            .background(Tt.colors.bg)
            .border(1.dp, Tt.colors.cardLine, shape),
        contentAlignment = Alignment.Center,
    ) {
        // The mark keeps the plus before the figure in Arabic too.
        val style = tileStyle(13f, 14f, FontWeight.Bold).copy(fontSize = size, lineHeight = size)
        Text("\u200E+$count", style = style, color = Tt.colors.text2)
    }
}

/** The soft band inside a card: the page's ground with a breath of its ink. */
@Composable
private fun softBand() = lerp(Tt.colors.bg, Tt.colors.text, 0.05f)

private fun quietLine(
    ask: NightAsk,
    crewName: String?,
): String =
    when {
        ask.time == FeedbackTime.RUN_END -> tr(R.string.night_ask_before_end)
        crewName != null -> tr(R.string.night_ask_by_in, ask.night, crewShown(crewName))
        else -> tr(R.string.night_ask_by, ask.night)
    }

private fun askLine(
    ask: NightAsk,
    crewName: String?,
): String =
    when (ask.time) {
        FeedbackTime.LATE ->
            if (ask.late < ask.count) trn(R.plurals.night_ask_late_some, ask.late) else tr(R.string.night_ask_late)
        FeedbackTime.TONIGHT -> tr(R.string.night_ask_send_tonight)
        FeedbackTime.TOMORROW -> tr(R.string.night_ask_send_tomorrow)
        FeedbackTime.LATER ->
            if (crewName != null) {
                tr(R.string.night_ask_send_by_in, ask.night, crewShown(crewName))
            } else {
                tr(R.string.night_ask_send_by, ask.night)
            }
        FeedbackTime.RUN_END -> tr(R.string.night_ask_send_before_end)
    }

// ------------------------------------------------------------------ previews

@Composable
private fun FeedbackAskSamples() {
    fun stops(count: Int) = List(count) { FeedbackStop("$it", "crew", "App $it", "com.example.a$it", null) }

    fun ask(
        look: AskLook,
        time: FeedbackTime,
        count: Int,
        late: Int = 0,
        main: Boolean = false,
    ) = NightAsk(look, count, late, time, 7, "crew", main)
    Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            ask(AskLook.QUIET, FeedbackTime.LATER, 14),
            ask(AskLook.CLEAR, FeedbackTime.LATER, 8, main = true),
            ask(AskLook.SOON, FeedbackTime.TOMORROW, 9),
            ask(AskLook.LATE, FeedbackTime.LATE, 1, late = 1, main = true),
        ).forEach { FeedbackAsk(it, stops(it.count), null) {} }
    }
}

@Preview(name = "Feedback ask, 360dp", widthDp = 360)
@Preview(name = "Feedback ask, font 1.5", widthDp = 360, fontScale = 1.5f)
@Composable
private fun FeedbackAskPreview() = TestTrackTheme(darkTheme = false) { FeedbackAskSamples() }

@Preview(name = "Feedback ask, dark", widthDp = 360)
@Composable
private fun FeedbackAskDarkPreview() = TestTrackTheme(darkTheme = true) { FeedbackAskSamples() }
