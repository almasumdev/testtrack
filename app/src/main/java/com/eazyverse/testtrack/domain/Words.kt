package com.eazyverse.testtrack.domain

import com.eazyverse.testtrack.R
import java.util.Locale

/*
 * The app's words, for everything that needs a plain String: view models, services, workers, enums
 * and pure rules, as well as screens. Installed when the process starts (data/AppLanguage), and by
 * EnglishWords in tests that run without Android.
 */

/** Where the words come from: the string resources of one language. */
interface WordSource {
    /** The language of the words themselves, which dates and figures follow. */
    val locale: Locale

    /** The raw text of a string resource, nothing filled in. */
    fun text(id: Int): String

    /** The raw text of the plural form of [id] that [count] takes. */
    fun quantity(
        id: Int,
        count: Int,
    ): String
}

object Words {
    @Volatile var source: WordSource? = null

    /** The language of the words in use. Never Locale.getDefault(): before Android 13 the system resets it. */
    val locale: Locale get() = need().locale

    fun need(): WordSource = source ?: error("Words not installed")
}

/** The string [id], with [args] filled into its %1$s places. */
fun tr(
    id: Int,
    vararg args: Any,
): String = filled(Words.need().text(id), args)

/** The plural [id] for [count]. With no [args], the count is the only one filled in. */
fun trn(
    id: Int,
    count: Int,
    vararg args: Any,
): String = filled(Words.need().quantity(id, count), if (args.isEmpty()) arrayOf<Any>(count) else args)

/**
 * [raw] as it stands when there is nothing to fill in, otherwise formatted in the words' language.
 * Never Android's getString with arguments, which would give Arabic digits.
 */
internal fun filled(
    raw: String,
    args: Array<out Any>,
): String = if (args.isEmpty()) raw else String.format(Words.locale, raw, *args)

/** "a", "a and b", "a, b and c": several names read as one phrase. */
fun listed(items: List<String>): String =
    when (items.size) {
        0 -> ""
        1 -> items[0]
        2 -> tr(R.string.common_list_pair, items[0], items[1])
        else ->
            tr(
                R.string.common_list_end,
                items.dropLast(1).reduce { said, next -> tr(R.string.common_list_sep, said, next) },
                items.last(),
            )
    }
