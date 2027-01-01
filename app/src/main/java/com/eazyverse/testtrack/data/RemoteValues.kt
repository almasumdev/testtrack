package com.eazyverse.testtrack.data

import com.eazyverse.testtrack.domain.HowToVideo
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings

/**
 * Firebase Remote Config, the app's one instance and the one list of its defaults: setting defaults
 * replaces all of them, so every key is here. What is read is what was last fetched and put in use:
 * nothing waits for an answer, and a phone that never had one gets the defaults.
 */
object RemoteValues {
    /** The rating ask's limits (viewmodel/ReviewMoment.kt) and the how-to video. */
    private val defaults: Map<String, Any> =
        mapOf(
            "review_enabled" to true,
            "review_min_sessions" to 5L,
            "review_min_days_installed" to 3L,
            // One is enough: every value moment (a finished crew, a full refund, an accepted review) is
            // a real one, and there is no Remote Config template, so this default is what users get.
            "review_min_value_events" to 1L,
            "review_cooldown_days" to 120L,
            "review_max_per_year" to 2L,
            HowToVideo.KEY to HowToVideo.DEFAULT_JSON,
        )

    private val config: FirebaseRemoteConfig? by lazy {
        runCatching {
            FirebaseRemoteConfig.getInstance().apply {
                setConfigSettingsAsync(remoteConfigSettings { minimumFetchIntervalInSeconds = 12 * 60 * 60 })
                setDefaultsAsync(defaults)
            }
        }.getOrNull()
    }

    fun flag(key: String): Boolean = config?.getBoolean(key) ?: (defaults[key] as Boolean)

    fun number(key: String): Long = config?.getLong(key) ?: (defaults[key] as Long)

    fun text(key: String): String = config?.getString(key) ?: (defaults[key] as String)

    /** Once per process start. */
    fun refresh() {
        runCatching { config?.fetchAndActivate() }
    }
}
