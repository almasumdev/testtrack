package com.eazyverse.testtrack.ui

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.filled
import com.eazyverse.testtrack.ui.theme.Tt

/*
 * A whole sentence from one resource with parts of it styled, so a translator sees the sentence and
 * can put its words in any order. In the resource, [b]..[/b] marks strong words, [a]..[/a] a link,
 * and [i] is where an inline icon goes.
 */

private val MARKER = Regex("""\[(?:b|/b|a|/a|i)]""")

/** The strongest ink, the way the design bolds a figure. */
@Composable
internal fun strongInk(): SpanStyle = SpanStyle(fontWeight = FontWeight.SemiBold, color = Tt.colors.text)

/** [strong] for a sentence resource that marks its own strong words with [b]. */
@Composable
internal fun strong(
    id: Int,
    vararg args: Any,
): AnnotatedString = styled(id, *args, b = strongInk())

/**
 * The string [id] with its markers drawn: [b] in [b], a link in [a] that runs [onA] when tapped,
 * and the inline content named [inline] where [i] stands, read out as [alt], which is never empty.
 */
internal fun styled(
    id: Int,
    vararg args: Any,
    b: SpanStyle? = null,
    a: SpanStyle? = null,
    onA: (() -> Unit)? = null,
    inline: String? = null,
    alt: String = " ",
): AnnotatedString = marked(Words.need().text(id), args, b, a, onA, inline, alt)

/** [styled] for a sentence already filled in, its markers still in it. Only for one with no typed names in it. */
internal fun styledSaid(
    said: String,
    b: SpanStyle,
): AnnotatedString = marked(said, emptyArray(), b, null, null, null, " ")

/** [styled] for a plural. With no [args], the count is the only one filled in. */
internal fun styledN(
    id: Int,
    count: Int,
    vararg args: Any,
    b: SpanStyle? = null,
    a: SpanStyle? = null,
    onA: (() -> Unit)? = null,
    inline: String? = null,
    alt: String = " ",
): AnnotatedString = marked(Words.need().quantity(id, count), if (args.isEmpty()) arrayOf<Any>(count) else args, b, a, onA, inline, alt)

/**
 * The template is cut at its markers first and each piece filled in after, so a person's or an
 * app's name with brackets in it is shown as it is and never read as a marker.
 */
private fun marked(
    raw: String,
    args: Array<out Any>,
    b: SpanStyle?,
    a: SpanStyle?,
    onA: (() -> Unit)?,
    inline: String?,
    alt: String,
): AnnotatedString =
    buildAnnotatedString {
        var from = 0
        var open = 0
        MARKER.findAll(raw).forEach { marker ->
            append(filled(raw.substring(from, marker.range.first), args))
            from = marker.range.last + 1
            when (marker.value) {
                "[b]" -> {
                    pushStyle(b ?: SpanStyle())
                    open++
                }
                "[a]" -> {
                    if (onA == null) {
                        pushStyle(a ?: SpanStyle())
                    } else {
                        pushLink(LinkAnnotation.Clickable("a", TextLinkStyles(a)) { onA() })
                    }
                    open++
                }
                "[i]" -> inline?.let { appendInlineContent(it, alt) }
                // A closing marker with nothing open is a slip in a translation, not a crash.
                else ->
                    if (open > 0) {
                        pop()
                        open--
                    }
            }
        }
        append(filled(raw.substring(from), args))
    }
