package com.eazyverse.testtrack.ui

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R

/**
 * One link in the About page's community grid. A brand mark is a [logo] drawable that keeps its own
 * colours; the app's own site is a [vector] drawn in the accent ink. [tintWithInk] is for the one
 * brand mark that is a single colour (GitHub), drawn in the page's text ink so it reads on both
 * grounds. The label says only where the link goes; [use] is what people do there, said in the line
 * above the grid ([communityLine]).
 */
data class CommunityLink(
    @DrawableRes val logo: Int?,
    val vector: ImageVector?,
    val label: String,
    val url: String,
    /** What it is for, as it stands inside the line: "read the code". */
    val use: String,
    /** [use] where it opens the line: "Read the code". */
    val useFirst: String,
    val tintWithInk: Boolean = false,
)

/** Every group's use, so two groups are said once. */
private const val ASK = "ask other members"
private const val ASK_FIRST = "Ask other members"

private val WHATSAPP_GROUP_LINK =
    CommunityLink(R.drawable.ic_brand_whatsapp, null, "WhatsApp group", WHATSAPP_GROUP, ASK, ASK_FIRST)
private val WHATSAPP_CHANNEL_LINK =
    CommunityLink(
        R.drawable.ic_brand_whatsapp_channel,
        null,
        "WhatsApp channel",
        WHATSAPP_CHANNEL,
        "get news from the channel",
        "Get news from the channel",
    )
private val TELEGRAM_LINK = CommunityLink(R.drawable.ic_brand_telegram, null, "Telegram", TELEGRAM_GROUP, ASK, ASK_FIRST)
private val WEBSITE_LINK = CommunityLink(null, Lucide.Globe, "Website", APP_SITE, "visit the website", "Visit the website")
private val GITHUB_LINK =
    CommunityLink(R.drawable.ic_brand_github, null, "GitHub", SOURCE_REPO, "read the code", "Read the code", tintWithInk = true)
private val YOUTUBE_LINK =
    CommunityLink(R.drawable.ic_brand_youtube, null, "YouTube", YOUTUBE, "watch the videos", "Watch the videos")

/** Defined, but not in [COMMUNITY] yet. */
internal val FACEBOOK_LINK =
    CommunityLink(R.drawable.ic_brand_facebook, null, "Facebook group", FACEBOOK_GROUP, ASK, ASK_FIRST)

/** The grid's links, in order. A link with no address yet is left out. */
internal val COMMUNITY: List<CommunityLink> =
    listOf(WHATSAPP_GROUP_LINK, WHATSAPP_CHANNEL_LINK, TELEGRAM_LINK, WEBSITE_LINK, GITHUB_LINK, YOUTUBE_LINK)
        .filter { it.url.isNotBlank() }

/**
 * The line above the grid, made from the [links] shown, so it never promises one that is not there:
 * "Ask other members or read the code."
 */
internal fun communityLine(links: List<CommunityLink>): String {
    val told = links.distinctBy { it.use }
    val uses = told.mapIndexed { i, link -> if (i == 0) link.useFirst else link.use }
    val said = if (uses.size < 3) uses.joinToString(" or ") else uses.dropLast(1).joinToString(", ") + ", or " + uses.last()
    return "$said."
}
