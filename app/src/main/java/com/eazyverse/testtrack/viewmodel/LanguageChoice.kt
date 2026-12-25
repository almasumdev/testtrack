package com.eazyverse.testtrack.viewmodel

import android.app.Activity
import android.content.Context
import com.eazyverse.testtrack.data.AppLanguage
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.domain.Words
import java.util.Locale

/** The app's language, for the You page. What it does and where it is kept is [AppLanguage]'s. */
object LanguageChoice {
    /** As it stands now. The phone's own settings can change it too, so ask again on every return. */
    fun setting(context: Context) =
        LanguageSetting(
            all = AppLanguage.all(context),
            chosen = AppLanguage.chosen(context)?.let { AppLanguage.named(context, it) },
            phone = AppLanguage.phones(context),
        )

    /** Speak [language], or the phone's when null. The activity is made again where it was. */
    fun choose(
        activity: Activity,
        language: Language?,
    ) = AppLanguage.choose(activity, language?.tag)

    /** One line for a mail to the team, in English whatever the app speaks. */
    fun mailLine(context: Context): String {
        val app = Words.locale.getDisplayLanguage(Locale.ENGLISH)
        val phone = AppLanguage.phoneLocales(context)[0].getDisplayName(Locale.ENGLISH)
        return "App language: $app, phone language: $phone"
    }
}
