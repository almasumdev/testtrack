package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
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

/** One plain line of the review page, on the page gutter like every other line; wrapped lines run back to the edge. */
@Composable
internal fun ReviewBullet(
    lead: String = "",
    body: String,
    highlights: List<String> = emptyList(),
) {
    val strong = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.text)
    Text(
        buildAnnotatedString {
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
        },
        Modifier.fillMaxWidth(),
        style = TextStyles.PageLine,
        color = Tt.colors.text2,
    )
}

internal val ReviewSectionGap = 24.dp
internal val ReviewLineGap = 8.dp

private val ReviewHeadingStyle = TextStyles.HeadingStyle
