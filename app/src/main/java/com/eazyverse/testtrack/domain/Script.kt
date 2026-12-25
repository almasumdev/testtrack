package com.eazyverse.testtrack.domain

/*
 * What the script of the words asks of the screens: Arabic reads the other way, Arabic and Bangla
 * join their letters, and Arabic, Bangla, Vietnamese, Japanese and Korean stand taller than the
 * Latin the app's lines were measured for. In every other language each of these gives back what it
 * was given.
 */

private val RIGHT_TO_LEFT = setOf("ar", "fa", "he", "iw", "ur")

/** The least a line is, as a share of its text's size, in a language whose letters need the room. */
private val LEAST_LINE = mapOf("ar" to 1.4f, "bn" to 1.45f, "vi" to 1.3f, "ja" to 1.35f, "ko" to 1.35f)

/** Written without a slant: these scripts have none, and one made by leaning the letters reads badly. */
private val UPRIGHT = setOf("ar", "fa", "he", "iw", "ur", "bn", "ja", "ko")

/** The language of the words in use, or null before there are any (a preview, a test). */
private val language: String? get() = Words.source?.locale?.language

/** Whether the words read right to left. */
val wordsRightToLeft: Boolean get() = language in RIGHT_TO_LEFT

/** Whether the words' letters are joined, so that spacing them out would pull a word apart. */
val wordsJoined: Boolean get() = wordsRightToLeft || language == "bn"

/** Whether the words' script has no slanted letters. */
val wordsUpright: Boolean get() = language in UPRIGHT

/**
 * How tall a line of [text] is at [size], where the design says [line]: [line], or more when the
 * words' language is a tall one and [text] has its letters in it. A figure or a Latin name keeps
 * the design's line in every language.
 */
fun lineFor(
    text: CharSequence,
    size: Float,
    line: Float,
): Float {
    val least = size * (LEAST_LINE[language] ?: return line)
    return if (least > line && text.any { it.code >= FIRST_TALL && it.isLetter() }) least else line
}

/** The first letter with a mark over it. Nothing before it is taller than a plain capital. */
private const val FIRST_TALL = 0xC0

/**
 * This text as it is drawn inside words that read right to left: kept whole, in its own direction,
 * so a package, an address, a password, a name or "+15" does not have its ends moved about.
 * Only for the screen. The marks it adds must never be copied, sent or compared.
 */
fun String.isolated(): String = if (wordsRightToLeft && isNotBlank()) "\u2068$this\u2069" else this

/**
 * How many lines a label of the app's own words may take where English was given [designed]: one
 * more in a translation, whose words are longer, so they wrap rather than lose their end.
 */
fun labelLines(designed: Int): Int = if (language == null || language == "en") designed else designed + 1
