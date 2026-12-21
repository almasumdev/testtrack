package com.eazyverse.testtrack.data

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * What the app says about itself once it is on somebody else's phone.
 *
 * Everything here is about the round, and nothing here is about the person. No uid, no address, no
 * package name of anything they have installed, no app they were testing. A cohort is people
 * checking on each other's work, and telemetry that named who did what would be a different
 * product to the one described in the README.
 *
 * Two halves, and they answer different questions:
 *
 *  - **Crashlytics** takes the failures the app swallows on purpose. Nearly every failure in a
 *    round is caught and turned into a sentence the tester can act on, which is right for them and
 *    leaves nobody any way to know it happened. A landscape crash lived through a whole release
 *    because the only person who saw it was the one it happened to.
 *  - **Analytics** takes a handful of events: enough to know whether rounds are being finished
 *    and which how-to videos get opened, and not enough to reconstruct anybody's evening.
 *
 * Both are off in debug builds. See the manifest.
 */
object Telemetry {
    /**
     * Analytics needs a context and this is an object, so it is handed one at startup rather than
     * reaching for a static. Null until then, which reads as "say nothing": the same answer a
     * disabled build gives, so there is one quiet path instead of two.
     */
    private var analytics: FirebaseAnalytics? = null

    fun init(context: Context) {
        if (analytics == null) {
            analytics =
                runCatching { FirebaseAnalytics.getInstance(context.applicationContext) }
                    .getOrNull()
        }
    }

    /**
     * Blocked as an emulator, and on which signs. Analytics adds the make and model, so a real phone
     * caught by mistake shows up here without anybody having to write in.
     */
    fun emulatorBlocked(signs: List<String>) {
        analytics?.logEvent(
            "emulator_blocked",
            Bundle().apply { putString("signs", signs.joinToString(", ").take(100)) },
        )
    }

    /**
     * One usage reading at the end of a visit.
     *
     * [source] is a fixed string from the caller ("review", "crew"). [ms] is what was counted,
     * [events] how many usage events the phone gave for the app, [access] whether usage access was
     * on, [retried] whether a second reading was needed. Analytics adds the phone's make and model,
     * so a phone that keeps reading short shows which of the known causes it is: no access, no
     * events at all, or events that did not add up.
     */
    fun usageRead(
        source: String,
        ms: Long,
        events: Int,
        access: Boolean,
        retried: Boolean,
    ) = log(
        "usage_read_$source",
        "ms" to ms,
        "events" to events.toLong(),
        "access" to if (access) 1L else 0L,
        "retried" to if (retried) 1L else 0L,
    )

    /**
     * A how-to video opened. [video] is a fixed id ("full", or a chapter's id such as "add_app");
     * [bangla] the language chosen; [from] where the tap was: "popup" (the welcome on opening),
     * "spot" (the tile on the screen the part explains) or "settings" (the sheet in Settings). That
     * says whether the popup and the tiles are doing their job.
     */
    fun howToOpened(
        video: String,
        bangla: Boolean,
        from: String,
    ) {
        val sink = analytics ?: return
        runCatching {
            sink.logEvent(
                "howto_open_$video",
                Bundle().apply {
                    putLong("bangla", if (bangla) 1L else 0L)
                    putString("from", from)
                },
            )
        }
    }

    /**
     * Something went wrong that the tester was told about in their own words and nobody else would
     * ever hear.
     *
     * [where] is a fixed string from the calling site, never a message and never a value, so
     * nothing about the person or their apps can be carried in on it by accident.
     */
    fun broke(
        where: String,
        cause: Throwable,
    ) {
        runCatching {
            FirebaseCrashlytics.getInstance().log(where)
            FirebaseCrashlytics.getInstance().recordException(cause)
        }
    }

    private fun log(
        event: String,
        vararg params: Pair<String, Long>,
    ) {
        val sink = analytics ?: return
        runCatching {
            sink.logEvent(
                event,
                Bundle().apply {
                    params.forEach { (key, value) -> putLong(key, value) }
                },
            )
        }
    }
}
