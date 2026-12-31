package com.eazyverse.testtrack.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.PLAY_PACKAGE
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.viewmodel.LanguageChoice

/*
 * Where the About page and the Support rows send people: Play, the studio, the source, and a mail.
 * Every one hands the reader to an app this one does not own, so every one fails in silence.
 */

private const val DEVELOPER_ID = "5795337481821127926"
private const val STUDIO_MAIL = "hello@eazyverse.com"
internal const val STUDIO_SITE = "https://eazyverse.com"
internal const val STUDIO_TERMS = "https://eazyverse.com/terms"
internal const val APP_PRIVACY = "https://eazyverse.com/apps/testtrack/privacy"
internal const val PORTFOLIO = "https://almasum.dev"
internal const val SOURCE_REPO = "https://github.com/almasumdev/testtrack"

/*
 * The community's places, each an address on our own website that sends people on to the real one, so
 * a place can move without an app update. Never put a place's own invite here. Until a place exists
 * the website shows the page that lists them all.
 */
private const val COMMUNITY_SITE = "$STUDIO_SITE/testtrack/community"
internal const val COMMUNITY_WHATSAPP = "$COMMUNITY_SITE/whatsapp"
internal const val COMMUNITY_TELEGRAM = "$COMMUNITY_SITE/telegram"
internal const val COMMUNITY_FACEBOOK = "$COMMUNITY_SITE/facebook"

// Links with no address yet. A blank one is left out of the About page's grid.
internal const val WHATSAPP_CHANNEL = ""
internal const val APP_SITE = ""
internal const val YOUTUBE = ""

/** Google Play, as Android names it. */
internal const val PLAY_STORE = "com.android.vending"

/**
 * Where a store link is tried, in order, as (address, the app that must open it). A phone's own
 * store claims market:// and Play's web addresses too (Samsung's, Xiaomi's, Oppo's), and has none
 * of these apps, so Play is asked for by name. Only a phone with no Play gets the web page, from
 * whatever can open it.
 */
internal fun storeAttempts(
    market: String,
    web: String,
): List<Pair<String, String?>> = listOf(market to PLAY_STORE, web to PLAY_STORE, web to null)

/** Opens a store link in Google Play; false when nothing on the phone could. */
internal fun openStoreLink(
    context: Context,
    market: String,
    web: String,
): Boolean =
    storeAttempts(market, web).any { (url, app) ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

/** An app's listing on Google Play. */
internal fun openPlayListingOf(
    context: Context,
    packageName: String,
): Boolean =
    openStoreLink(
        context,
        "market://details?id=$packageName",
        "https://play.google.com/store/apps/details?id=$packageName",
    )

/** The app's own listing: Play first, the web second, nothing if the phone has neither. */
internal fun openPlayListing(context: Context) {
    openPlayListingOf(context, PLAY_PACKAGE)
}

internal fun openDeveloperPage(context: Context) {
    openStoreLink(context, "market://dev?id=$DEVELOPER_ID", "https://play.google.com/store/apps/dev?id=$DEVELOPER_ID")
}

/**
 * The feedback mail, the same from every door: to the studio, the app
 * named, a blank line to write in, then the four facts we would otherwise have to ask for, and the
 * star that was tapped when it came from a low one. Nothing else: no logs, no account details.
 */
internal fun sendFeedback(
    context: Context,
    stars: Int? = null,
) {
    val body =
        buildString {
            append("\n\n---\n")
            append("TestTrack ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n")
            append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
            append("${LanguageChoice.mailLine(context)}\n")
            append("${Build.MANUFACTURER} ${Build.MODEL}")
            stars?.let { append("\nRating tapped: $it/5") }
        }
    mail(context, "TestTrack feedback", body)
}

/** Whether anything on the phone can write an email; needs the manifest's mailto query. */
internal fun canMail(context: Context): Boolean =
    Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).resolveActivity(context.packageManager) != null

/**
 * A mail to the studio, through the chooser every time. Handed straight to the system it goes to
 * whatever default was saved, usually Gmail and usually not the account somebody meant to write
 * from; the mailto filter keeps the sheet to mail apps only, and the extras survive it.
 */
internal fun mail(
    context: Context,
    subject: String,
    body: String? = null,
) {
    val write =
        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$STUDIO_MAIL")).apply {
            putExtra(Intent.EXTRA_SUBJECT, subject)
            body?.let { putExtra(Intent.EXTRA_TEXT, it) }
        }
    runCatching {
        context.startActivity(Intent.createChooser(write, tr(R.string.you_mail_chooser)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/**
 * The system share sheet with [text], through the chooser every time. Fails in silence like the
 * other doors out of the app: a phone with nothing to share to just does nothing.
 */
internal fun shareText(
    context: Context,
    chooserTitle: String,
    text: String,
) {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
    runCatching {
        context.startActivity(Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** False when nothing on the phone can open it; the caller decides whether there is a fallback. */
internal fun openUrl(
    context: Context,
    url: String,
): Boolean =
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
