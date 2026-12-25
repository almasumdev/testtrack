package com.eazyverse.testtrack.ui

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Lucide
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/**
 * One link in the About page's community grid. A brand mark is a [logo] drawable that keeps its own
 * colours; the app's own site is a [vector] drawn in the accent ink. [tintWithInk] is for the one
 * brand mark that is a single colour (GitHub), drawn in the page's text ink so it reads on both
 * grounds. The label says only where the link goes; [use] is what people do there, which picks the
 * line above the grid ([communityLine]).
 */
data class CommunityLink(
    @DrawableRes val logo: Int?,
    val vector: ImageVector?,
    val label: String,
    val url: String,
    val use: CommunityUse,
    val tintWithInk: Boolean = false,
)

/** What people do at a link. */
enum class CommunityUse { ASK, NEWS, VISIT, CODE, VIDEOS }

/* Each link is made when asked for, so its words are the current language's. */

private val whatsappGroupLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_whatsapp,
            null,
            tr(R.string.you_community_whatsapp_group),
            WHATSAPP_GROUP,
            CommunityUse.ASK,
        )
private val whatsappChannelLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_whatsapp_channel,
            null,
            tr(R.string.you_community_whatsapp_channel),
            WHATSAPP_CHANNEL,
            CommunityUse.NEWS,
        )
private val telegramLink
    get() = CommunityLink(R.drawable.ic_brand_telegram, null, "Telegram", TELEGRAM_GROUP, CommunityUse.ASK)
private val websiteLink
    get() =
        CommunityLink(
            null,
            Lucide.Globe,
            tr(R.string.you_community_website),
            APP_SITE,
            CommunityUse.VISIT,
        )
private val githubLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_github,
            null,
            "GitHub",
            SOURCE_REPO,
            CommunityUse.CODE,
            tintWithInk = true,
        )
private val youtubeLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_youtube,
            null,
            "YouTube",
            YOUTUBE,
            CommunityUse.VIDEOS,
        )

/** Defined, but not in [COMMUNITY] yet. */
@Suppress("ktlint:standard:property-naming")
internal val FACEBOOK_LINK: CommunityLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_facebook,
            null,
            tr(R.string.you_community_facebook_group),
            FACEBOOK_GROUP,
            CommunityUse.ASK,
        )

/** The grid's links, in order. A link with no address yet is left out. */
@Suppress("ktlint:standard:property-naming")
internal val COMMUNITY: List<CommunityLink>
    get() =
        listOf(whatsappGroupLink, whatsappChannelLink, telegramLink, websiteLink, githubLink, youtubeLink)
            .filter { it.url.isNotBlank() }

/**
 * The line above the grid, one whole sentence for what the [links] shown hold, so it never promises
 * one that is not there. A link given an address later needs its sentence here: until then the line
 * is empty, and CommunityLinksTest fails.
 */
internal fun communityLine(links: List<CommunityLink>): String =
    if (links.mapTo(mutableSetOf()) { it.use } == setOf(CommunityUse.ASK, CommunityUse.CODE)) {
        tr(R.string.you_community_line_ask_code)
    } else {
        ""
    }
