package com.eazyverse.testtrack

/**
 * Deployment-specific configuration.
 *
 * Every value comes from `local.properties` (or an environment variable) via BuildConfig, so
 * nothing here is committed. A missing key arrives as an empty string rather than a wrong value
 * See [isConfigured].
 */
object Config {
    /** OAuth *Web* client ID. The TestTrack API checks the ID token's `aud` against it. */
    val WEB_CLIENT_ID: String = BuildConfig.WEB_CLIENT_ID

    /** False when local.properties was not filled in, so the app can say so plainly. */
    val isConfigured: Boolean
        get() = WEB_CLIENT_ID.isNotBlank()
}
