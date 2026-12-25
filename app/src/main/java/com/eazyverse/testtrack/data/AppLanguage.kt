package com.eazyverse.testtrack.data

import android.app.Activity
import android.app.LocaleManager
import android.app.NotificationManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.view.ContextThemeWrapper
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.Words
import java.util.Locale

/**
 * The language the app speaks: the phone's own, or one chosen for this app.
 *
 * From Android 13 the system keeps the choice and hands it to every context of the app. Before 13
 * it is kept here, and each context that shows or measures anything is given it: [wrap] for the
 * application and the services, [applyTo] for the activity, [dress] for a floating window.
 */
object AppLanguage {
    private const val PREFS = "testtrack.language"
    private const val KEY = "language"

    /** Called when the words changed language. Set by App, since data does not call up into screens. */
    var onChanged: ((Context) -> Unit)? = null

    /** A choice has been put on a context in this process, so going back to the phone's language must too. */
    private var applied = false

    /** Every language the app speaks, English first. The one list of them is values/languages.xml. */
    fun all(context: Context): List<Language> =
        context.resources.getStringArray(R.array.app_languages).map { Language(it.substringBefore('|'), it.substringAfter('|')) }

    /**
     * The app's language that [tag] is, whatever region or digits it carries: the phone's settings
     * may hand back "ko-KR" for "ko". Null for a language the app does not speak.
     */
    fun named(
        context: Context,
        tag: String,
    ): Language? {
        val all = all(context)
        val language = Locale.forLanguageTag(tag).language
        return all.firstOrNull { it.tag == tag } ?: all.firstOrNull { Locale.forLanguageTag(it.tag).language == language }
    }

    /** The language the app speaks when it follows the phone: what the words themselves come out as. */
    fun phones(context: Context): Language {
        val words = context.createConfigurationContext(override(phoneLocales(context)))
        return named(context, words.resources.getString(R.string.app_language_tag)) ?: all(context).first()
    }

    /** The phone's own languages, in its order, whatever was chosen for the app. Never empty. */
    fun phoneLocales(context: Context): LocaleList =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager(context).systemLocales
        } else {
            Resources.getSystem().configuration.locales
        }

    /** The chosen language's tag, such as "ko" or "pt-BR"; null for the phone's language. */
    fun chosen(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager(context).applicationLocales.let { if (it.isEmpty) null else it[0].toLanguageTag() }
        } else {
            saved(context)
        }

    /**
     * Speak [tag], or the phone's language when null. The activity is made again in it: by the
     * system from Android 13, here before that. Both are the same as a turn of the phone, so the
     * tab, the scroll and everything loaded are still there.
     */
    fun choose(
        activity: Activity,
        tag: String?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager(activity).applicationLocales = tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
            return
        }
        if (tag == saved(activity)) return
        prefs(activity).edit { if (tag == null) remove(KEY) else putString(KEY, tag) }
        install(activity.applicationContext)
        activity.recreate()
    }

    /** A phone that moved to Android 13 with a language chosen here: the system keeps it from now on. */
    fun handOver(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val tag = saved(context) ?: return
        val manager = manager(context)
        // A choice made since in the system's settings wins.
        if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(tag)
        prefs(context).edit { remove(KEY) }
    }

    /** Words in the language [context] should be in. Called wherever that may have changed. */
    fun install(context: Context) {
        val before = Words.source?.locale
        val words = AppWords(wrap(context))
        Words.source = words
        if (before != null && before != words.locale) onChanged?.invoke(context)
    }

    /** [context] in the chosen language, for attachBaseContext. Itself when there is nothing to change. */
    fun wrap(context: Context): Context {
        val locales = locales(context) ?: return context
        return context.createConfigurationContext(override(locales))
    }

    /** For an activity's attachBaseContext: the language on top, the activity's context kept. */
    fun applyTo(
        activity: Activity,
        base: Context,
    ) {
        val locales = locales(base) ?: return
        activity.applyOverrideConfiguration(override(locales))
    }

    /**
     * [context] speaking the app's language while staying the same window context underneath, so a
     * floating window still follows the display and lays out the right way round.
     */
    fun dress(context: Context): Context {
        val locales = locales(context) ?: return context
        return ContextThemeWrapper(context, context.theme).apply { applyOverrideConfiguration(override(locales)) }
    }

    /**
     * Names the notification channels again in the words now in use. Only those the phone already
     * has, so none shows up in system settings sooner than it would have.
     */
    fun renameChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        fun has(id: String) = manager.getNotificationChannel(id) != null
        // The crews channel brings the two chat channels with it.
        if (has(PushRepo.CHANNEL_REMINDERS)) PushRepo.ensureChannel(context)
        if (has(FeedbackWatch.CHANNEL)) FeedbackWatch.ensureChannel(context)
        if (has(VisitCameraService.CHANNEL)) VisitCameraService.ensureChannel(context)
        if (has(ReviewCaptureService.CHANNEL)) ReviewCaptureService.ensureChannel(context)
    }

    /** The languages to put on a context before Android 13; null when it is right as it is. */
    private fun locales(context: Context): LocaleList? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return null
        val tag = saved(context)
        if (tag != null) {
            applied = true
            return LocaleList.forLanguageTags(tag)
        }
        // Back to the phone's language, in a process where some context still holds the old choice.
        return if (applied) Resources.getSystem().configuration.locales else null
    }

    private fun override(locales: LocaleList) =
        Configuration().apply {
            // Zero leaves the person's text size alone. A new Configuration says 1.
            fontScale = 0f
            setLocales(locales)
        }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun manager(context: Context): LocaleManager = context.getSystemService(LocaleManager::class.java)

    private fun saved(context: Context): String? = prefs(context).getString(KEY, null)

    // Not applicationContext: in attachBaseContext there is none yet.
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
