package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.ui.theme.Tt

/** Open sections on the page ground, with one shared icon and type treatment. */
@Composable
internal fun ReviewSectionTitle(
    icon: ImageVector,
    title: String,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, RuleMarkSlot, corner = 9.dp, glyph = 14.dp, tint = Tone.ACCENT.ink())
        Spacer(Modifier.width(RuleMarkGap))
        Text(title, style = ReviewHeadingStyle, color = Tt.colors.text)
    }
}

/** The words of one review line: an optional bold lead, then the body with each highlight in bold. */
@Composable
private fun reviewText(
    lead: String,
    body: String,
    highlights: List<String>,
): AnnotatedString {
    val strong = strongInk()
    val marked =
        buildAnnotatedString {
            append(body)
            highlights.filter { it.isNotBlank() }.distinct().forEach { phrase ->
                var at = body.indexOf(phrase)
                while (at >= 0) {
                    addStyle(strong, at, at + phrase.length)
                    at = body.indexOf(phrase, at + phrase.length)
                }
            }
        }
    return reviewText(lead, marked)
}

/** The same, for a body that is already styled. */
@Composable
private fun reviewText(
    lead: String,
    body: AnnotatedString,
): AnnotatedString {
    val strong = strongInk()
    return buildAnnotatedString {
        if (lead.isNotBlank()) {
            withStyle(strong) { append(lead) }
            append(" ")
        }
        append(body)
    }
}

/**
 * One plain line of the review page, on the page gutter like every other line; wrapped lines run back
 * to the edge. With [info] the line ends on an (i) holding the rest.
 */
@Composable
internal fun ReviewBullet(
    lead: String = "",
    body: String,
    highlights: List<String> = emptyList(),
    info: AnnotatedString? = null,
    infoTitle: String = "More about this",
) = RuleWords(reviewText(lead, body, highlights), info, infoTitle, Modifier.fillMaxWidth())

/** [ReviewBullet] for words already styled, as [strong] or [styled] give them. */
@Composable
internal fun ReviewBullet(
    body: AnnotatedString,
    lead: String = "",
    info: AnnotatedString? = null,
    infoTitle: String = "More about this",
) = RuleWords(reviewText(lead, body), info, infoTitle, Modifier.fillMaxWidth())

/**
 * A review line led by an [icon] in the [tone]'s ink; wrapped lines hang under the text.
 * The icon is centred in the shared [RuleMarkSlot], so it sits under the heading icon's centre.
 */
@Composable
internal fun ReviewIconLine(
    icon: ImageVector,
    tone: Tone,
    body: String,
    highlights: List<String> = emptyList(),
    lead: String = "",
) {
    val tint = if (tone == Tone.QUIET) Tt.colors.text3 else tone.ink()
    RuleMarkedLine(
        mark = { Icon(icon, null, Modifier.size(RuleMarkSize), tint = tint) },
        text = reviewText(lead, body, highlights),
        info = null,
        infoTitle = "",
    )
}

/**
 * One numbered step: a small tile-coloured circle with [number] as the first glyph, then the words;
 * wrapped lines hang under the text. With [info] the line ends on an (i) holding the rest.
 */
@Composable
internal fun ReviewStep(
    number: Int,
    body: String,
    highlights: List<String> = emptyList(),
    info: AnnotatedString? = null,
    infoTitle: String = "More about this",
) {
    val t = Tt.colors
    // The circle grows with the font (capped) so the digit never outgrows it; 16dp at 1.0x.
    val base = TextStyles.StepNumber
    val fontScale = with(LocalDensity.current) { base.fontSize.toDp().value / base.fontSize.value }
    val grow = fontScale.coerceIn(1f, STEP_SCALE_CAP)
    val ratio = grow / fontScale
    val digit = base.copy(fontSize = (base.fontSize.value * ratio).sp, lineHeight = (base.lineHeight.value * ratio).sp)
    RuleMarkedLine(
        mark = {
            Box(Modifier.requiredSize(RuleMarkSize * grow).background(t.tile, CircleShape), contentAlignment = Alignment.Center) {
                Text("$number", style = digit, color = t.tileInk, textAlign = TextAlign.Center)
            }
        },
        text = reviewText("", body, highlights),
        info = info,
        infoTitle = infoTitle,
    )
}

/**
 * One line of the rule blocks as a hanging indent: [mark] centred in the shared slot on the first
 * text line, then the same gap, then the words. Wrapped lines start under the text, not the mark.
 * With [info] the (i) is set inline after the last word.
 */
@Composable
private fun RuleMarkedLine(
    mark: @Composable () -> Unit,
    text: AnnotatedString,
    info: AnnotatedString?,
    infoTitle: String,
) {
    val firstLine = with(LocalDensity.current) { TextStyles.PageLine.lineHeight.toDp() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(RuleMarkSlot).height(firstLine), contentAlignment = Alignment.Center) { mark() }
        Spacer(Modifier.width(RuleMarkGap))
        RuleWords(text, info, infoTitle, Modifier.weight(1f))
    }
}

/** A line's words, and with [info] the (i) set inline after the last one. */
@Composable
private fun RuleWords(
    text: AnnotatedString,
    info: AnnotatedString?,
    infoTitle: String,
    modifier: Modifier,
) {
    val t = Tt.colors
    val density = LocalDensity.current
    val tail =
        info?.let { more ->
            val wide = with(density) { InfoSlotWidth.toSp() }
            val tall = with(density) { InfoSlotHeight.toSp() }
            INFO_TAIL to
                InlineTextContent(Placeholder(wide, tall, PlaceholderVerticalAlign.TextCenter)) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InfoDot(infoTitle, t.text3) { CalloutLine(more) }
                    }
                }
        }
    Text(
        buildAnnotatedString {
            append(text)
            // The word joiner glues the (i) to the last word, so it never wraps onto a line of its own.
            if (tail != null) {
                append(WORD_JOINER)
                appendInlineContent(INFO_TAIL, " ")
            }
        },
        modifier,
        style = TextStyles.PageLine,
        color = t.text2,
        inlineContent = listOfNotNull(tail).toMap(),
    )
}

private const val INFO_TAIL = "info"
private const val WORD_JOINER = "⁠"
private val InfoSlotWidth = 26.dp
private val InfoSlotHeight = 18.dp
private const val STEP_SCALE_CAP = 1.3f

/** Width of the one mark column in the rule blocks: the heading icon tile, so every mark centres under it. */
internal val RuleMarkSlot = 28.dp

/** Space between the mark column and the text, on the heading and on every line. */
internal val RuleMarkGap = 10.dp

/** Visual size of every number circle and icon in the mark column. */
internal val RuleMarkSize = 16.dp

internal val ReviewSectionGap = 24.dp
internal val ReviewLineGap = 8.dp

private val ReviewHeadingStyle = TextStyles.HeadingStyle
