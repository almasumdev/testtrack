package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.labelLines
import com.eazyverse.testtrack.domain.lineFor
import com.eazyverse.testtrack.domain.wordsJoined
import com.eazyverse.testtrack.domain.wordsRightToLeft
import com.eazyverse.testtrack.domain.wordsUpright
import androidx.compose.material3.Text as MaterialText

/*
 * The app's Text. It is Material's, with the line made taller where the language of the words needs
 * it (domain/Script), so no style has to know about languages. In English every value passes through
 * as it was given. Use this one, not androidx.compose.material3.Text.
 */

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    style: TextStyle = LocalTextStyle.current,
) {
    MaterialText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = slantFor(fontStyle),
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = spacingFor(letterSpacing),
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = style.lineHeightFor(text, fontSize, lineHeight),
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        style = style,
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = mapOf(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) {
    MaterialText(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontStyle = slantFor(fontStyle),
        fontWeight = fontWeight,
        fontFamily = fontFamily,
        letterSpacing = spacingFor(letterSpacing),
        textDecoration = textDecoration,
        textAlign = textAlign,
        lineHeight = style.lineHeightFor(text, fontSize, lineHeight),
        overflow = overflow,
        softWrap = softWrap,
        maxLines = maxLines,
        minLines = minLines,
        inlineContent = inlineContent,
        onTextLayout = onTextLayout,
        style = style,
    )
}

/** Spacing would pull the joined letters of Arabic or Bangla apart, whatever the style asks for. */
private fun spacingFor(given: TextUnit): TextUnit = if (wordsJoined) 0.sp else given

private fun slantFor(given: FontStyle?): FontStyle? = if (wordsUpright) FontStyle.Normal else given

/** The line height to give a [text] in this style: [lineHeight] as it is, unless its letters need more. */
private fun TextStyle.lineHeightFor(
    text: CharSequence,
    fontSize: TextUnit,
    lineHeight: TextUnit,
): TextUnit {
    val size = if (fontSize.isSpecified) fontSize else this.fontSize
    val line = if (lineHeight.isSpecified) lineHeight else this.lineHeight
    if (!size.isSp || !line.isSp) return lineHeight
    val fit = lineFor(text, size.value, line.value)
    return if (fit == line.value) lineHeight else fit.sp
}

/** How tall one line of [text] is in this style, for what is lined up with it, such as a mark. */
internal fun TextStyle.lineOf(text: CharSequence): TextUnit =
    if (fontSize.isSp && lineHeight.isSp) lineFor(text, fontSize.value, lineHeight.value).sp else lineHeight

/**
 * For words a person typed (a message, feedback, a review): they read in the direction of their
 * own first letter, not the app's.
 */
internal fun TextStyle.typed(): TextStyle = copy(textDirection = TextDirection.Content)

/**
 * For an address, a user name or a password that can be typed or picked out and copied, where
 * [isolated]'s marks must not get in: it reads left to right, at the side the page starts from.
 */
internal fun TextStyle.asWritten(): TextStyle =
    if (wordsRightToLeft) copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Right) else this

/**
 * One line of the app's words in a narrow place that cannot grow, such as a ticket's stub. In
 * English at a usual text size it is a plain [Text]; in a translation, or at big text, the words shrink, to [least] of their size at the
 * smallest, until they fit with [inset] free at each end.
 */
@Composable
internal fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    inset: Dp = 0.dp,
    /** What English does with words that do not fit; a translation always ends in an ellipsis. */
    overflow: TextOverflow = TextOverflow.Clip,
    least: Float = 0.7f,
) {
    if (labelLines(1) == 1 && LocalDensity.current.fontScale <= 1.3f) {
        Text(text, modifier, style = style, fontWeight = fontWeight, color = color, overflow = overflow, maxLines = 1)
        return
    }
    val most = style.fontSize.value
    BasicText(
        text,
        modifier.padding(horizontal = inset),
        style =
            style.merge(
                color = color,
                fontWeight = fontWeight,
                letterSpacing = spacingFor(style.letterSpacing),
                lineHeight = style.lineOf(text),
            ),
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased((most * least).sp, most.sp, (most * 0.025f).sp),
    )
}
