package com.eazyverse.testtrack.data

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.WordSource
import java.util.Locale

/**
 * The words of the string resources [context] sees.
 *
 * The language is read from the words themselves (app_language_tag), not from the phone. A phone in
 * a language the app does not have shows English words, and then the dates, the figures and the
 * plural forms have to be English too: with the phone's own, "1 night" would read "1 nights".
 */
class AppWords(
    context: Context,
) : WordSource {
    override val locale: Locale = Locale.forLanguageTag(context.resources.getString(R.string.app_language_tag))

    /** Resources set to [locale] and nothing else, so the plural forms are chosen by its rules. */
    private val resources: Resources =
        context
            .createConfigurationContext(
                Configuration().apply {
                    fontScale = 0f
                    setLocale(locale)
                },
            ).resources

    override fun text(id: Int): String = resources.getString(id)

    override fun quantity(
        id: Int,
        count: Int,
    ): String = resources.getQuantityString(id, count)
}
