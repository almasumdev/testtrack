package com.eazyverse.testtrack.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.noteCommunityOpened
import mkit.ui.AboutApp
import mkit.ui.AboutFooter
import mkit.ui.AboutRating
import mkit.ui.AboutStudio
import java.util.Calendar
import mkit.ui.AboutScreen as KitAboutScreen

/**
 * What TestTrack is, who made it, and how to reach them: the studio's shared About page
 * (mkit.ui.AboutScreen, words from `mkit guide about`), with one block of the app's own between the
 * rating and the studio, [CommunityBlock].
 *
 * Every action hands the reader to something this app does not own, so every one can fail, and they
 * fail in silence.
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var lowStar by remember { mutableIntStateOf(0) }

    KitAboutScreen(
        app =
            AboutApp(
                name = "TestTrack",
                // Bare, and the short form: a build number answers a question only the developer asks.
                version = "v${BuildConfig.VERSION_NAME}",
                // The launcher's own art with its transparent safe-zone margin cropped off, so the art is
                // what gets measured. Its colours read on both grounds, so it needs no tile.
                mark = painterResource(R.drawable.testtrack_mark),
                line = tr(R.string.you_about_line),
            ),
        rating =
            AboutRating(
                question = tr(R.string.you_rating_question),
                onRated = { stars ->
                    if (ratingOpensPlay(stars, canMail(context))) {
                        ReviewMoment.markRated(context)
                        openPlayListing(context)
                    } else {
                        lowStar = stars
                    }
                },
            ),
        studio =
            AboutStudio(
                makerName = "Nurullah Al-Masum",
                makerRole = tr(R.string.you_about_maker_role),
                photo = painterResource(R.drawable.dev_masum),
                ask = tr(R.string.you_about_studio_pitch),
                startProject = tr(R.string.you_about_start_project),
                onStartProject = { mail(context, "A project, from TestTrack") },
                website = "eazyverse.com",
                onWebsite = { openUrl(context, STUDIO_SITE) },
                moreApps = tr(R.string.you_about_more_apps),
                onMoreApps = { openDeveloperPage(context) },
                playMark = painterResource(R.drawable.ic_google_play),
                onMaker = { openUrl(context, PORTFOLIO) },
            ),
        footer =
            AboutFooter(
                links =
                    listOf(
                        // TestTrack's own policy, not the studio's: this app has accounts and keeps data
                        // the studio's general page does not describe.
                        tr(R.string.you_about_privacy) to { openUrl(context, APP_PRIVACY) },
                        tr(R.string.you_about_terms) to { openUrl(context, STUDIO_TERMS) },
                    ),
                // The year comes from the clock, so it cannot rot.
                note = "© ${Calendar.getInstance().get(Calendar.YEAR)} EazyVerse Studio",
            ),
        title = tr(R.string.you_about_title),
        onBack = onBack,
        extra =
            if (COMMUNITY.isEmpty()) {
                null
            } else {
                (
                    {
                        CommunityBlock(COMMUNITY) {
                            if (it.use ==
                                CommunityUse.ASK
                            ) {
                                noteCommunityOpened(context)
                            }
                        }
                    }
                )
            },
    )

    if (lowStar > 0) {
        FeedbackAsk(
            onSend = {
                ReviewMoment.markAsked(context)
                sendFeedback(context, stars = lowStar)
                lowStar = 0
            },
            onLater = { lowStar = 0 },
        )
    }
}

@Preview(name = "Light", widthDp = 360, heightDp = 800)
@Preview(name = "Dark", widthDp = 360, heightDp = 800, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Text 1.5", widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
private fun AboutPreview() = TestTrackTheme { AboutScreen(onBack = {}) }
