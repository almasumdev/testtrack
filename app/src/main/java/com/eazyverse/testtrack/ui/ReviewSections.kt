package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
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
        IconTile(icon, 28.dp, corner = 9.dp, glyph = 14.dp, tint = Tone.ACCENT.ink())
        Spacer(Modifier.width(10.dp))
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
    val strong = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.text)
    return buildAnnotatedString {
        if (lead.isNotBlank()) {
            withStyle(strong) { append(lead) }
            append(" ")
        }
        val bodyStart = length
        append(body)
        highlights.filter { it.isNotBlank() }.distinct().forEach { phrase ->
            var at = body.indexOf(phrase)
            while (at >= 0) {
                addStyle(strong, bodyStart + at, bodyStart + at + phrase.length)
                at = body.indexOf(phrase, at + phrase.length)
            }
        }
    }
}

/** One plain line of the review page, on the page gutter like every other line; wrapped lines run back to the edge. */
@Composable
internal fun ReviewBullet(
    lead: String = "",
    body: String,
    highlights: List<String> = emptyList(),
) {
    Text(
        reviewText(lead, body, highlights),
        Modifier.fillMaxWidth(),
        style = TextStyles.PageLine,
        color = Tt.colors.text2,
    )
}

/** A review line led by an inline [icon] in the [tone]'s ink; wrapped lines run back to the edge. */
@Composable
internal fun ReviewIconLine(
    icon: ImageVector,
    tone: Tone,
    body: String,
    highlights: List<String> = emptyList(),
    lead: String = "",
) {
    IconLine(
        icon,
        if (tone == Tone.QUIET) Tt.colors.text3 else tone.ink(),
        reviewText(lead, body, highlights),
        TextStyles.PageLine,
        Tt.colors.text2,
        Modifier.fillMaxWidth(),
        iconSize = 14.dp,
        gap = 6.dp,
    )
}

/**
 * One numbered step: a small tile-coloured circle with [number] as the first glyph, then the words;
 * wrapped lines run back to the edge. With [info] the line ends on an (i) holding the rest.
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
    // As tall as one 18sp line, so the circle grows with the font size.
    val size = with(LocalDensity.current) { 18.sp.toDp() }
    MarkedLine(
        lead = {
            Box(Modifier.size(size).background(t.tile, CircleShape), contentAlignment = Alignment.Center) {
                Text("$number", style = StepNumber, color = t.tileInk, textAlign = TextAlign.Center)
            }
        },
        leadWidth = size + 8.dp,
        leadHeight = size,
        text = reviewText("", body, highlights),
        style = TextStyles.PageLine,
        color = t.text2,
        modifier = Modifier.fillMaxWidth(),
        trailing = info?.let { more -> { InfoDot(infoTitle, t.text3) { CalloutLine(more) } } },
        trailingWidth = 26.dp,
    )
}

private val StepNumber = tileStyle(11.5f, 14f, FontWeight.Bold).copy(fontFeatureSettings = "tnum")

internal val ReviewSectionGap = 24.dp
internal val ReviewLineGap = 8.dp

private val ReviewHeadingStyle = TextStyles.HeadingStyle
