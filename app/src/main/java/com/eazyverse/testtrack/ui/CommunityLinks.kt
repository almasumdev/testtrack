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

/* Each link is made when asked for, so its words are the current language's. */

/** Every group's use, so two groups are said once. */
private val askUse get() = tr(R.string.you_community_use_ask)
private val askUseFirst get() = tr(R.string.you_community_use_ask_first)

private val whatsappGroupLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_whatsapp,
            null,
            tr(R.string.you_community_whatsapp_group),
            WHATSAPP_GROUP,
            askUse,
            askUseFirst,
        )
private val whatsappChannelLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_whatsapp_channel,
            null,
            tr(R.string.you_community_whatsapp_channel),
            WHATSAPP_CHANNEL,
            tr(R.string.you_community_use_news),
            tr(R.string.you_community_use_news_first),
        )
private val telegramLink
    get() = CommunityLink(R.drawable.ic_brand_telegram, null, "Telegram", TELEGRAM_GROUP, askUse, askUseFirst)
private val websiteLink
    get() =
        CommunityLink(
            null,
            Lucide.Globe,
            tr(R.string.you_community_website),
            APP_SITE,
            tr(R.string.you_community_use_visit),
            tr(R.string.you_community_use_visit_first),
        )
private val githubLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_github,
            null,
            "GitHub",
            SOURCE_REPO,
            tr(R.string.you_community_use_code),
            tr(R.string.you_community_use_code_first),
            tintWithInk = true,
        )
private val youtubeLink
    get() =
        CommunityLink(
            R.drawable.ic_brand_youtube,
            null,
            "YouTube",
            YOUTUBE,
            tr(R.string.you_community_use_videos),
            tr(R.string.you_community_use_videos_first),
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
            askUse,
            askUseFirst,
        )

/** The grid's links, in order. A link with no address yet is left out. */
@Suppress("ktlint:standard:property-naming")
internal val COMMUNITY: List<CommunityLink>
    get() =
        listOf(whatsappGroupLink, whatsappChannelLink, telegramLink, websiteLink, githubLink, youtubeLink)
            .filter { it.url.isNotBlank() }

/**
 * The line above the grid, made from the [links] shown, so it never promises one that is not there:
 * "Ask other members or read the code."
 */
internal fun communityLine(links: List<CommunityLink>): String {
    val told = links.distinctBy { it.use }
    val uses = told.mapIndexed { i, link -> if (i == 0) link.useFirst else link.use }
    return when (uses.size) {
        0 -> ""
        1 -> tr(R.string.you_community_line_one, uses[0])
        2 -> tr(R.string.you_community_line_two, uses[0], uses[1])
        else ->
            tr(
                R.string.you_community_line_more,
                uses.dropLast(1).reduce { said, next -> tr(R.string.common_list_sep, said, next) },
                uses.last(),
            )
    }
}
