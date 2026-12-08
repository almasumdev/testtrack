package com.eazyverse.testtrack.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.X
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import com.eazyverse.testtrack.viewmodel.HowToWatch

/*
 * The how-to video: one video on YouTube that covers the whole app, with English and Bangla audio
 * tracks and English and Bangla subtitles. Each place that explains something opens its own part of
 * it with a time link: My apps while it is empty (adding an app), the top of Crew's guide (taking a
 * seat to the finish), and Circle's Feedback until somebody has taken part (reviews and requests).
 * Under You, Support, the sheet offers the whole video and every chapter, for when the card that
 * brought one up has gone.
 *
 * A tap opens it in YouTube: nothing is played in the app and nothing is bundled but the
 * thumbnails. YouTube has no link that picks an audio track, so the Bangla button opens the same
 * link and tells the viewer to choose Bangla in the player's settings. Both buttons are always
 * offered side by side, because the app itself is English and its Bangla readers are the reason
 * the second track exists.
 */

private const val VIDEO_URL = "https://youtu.be/P4-3w76M7b4"

internal enum class HowTo(
    /** The fixed id the analytics event carries. */
    val id: String,
    val title: String,
    val line: String,
    /** How long the part is, as the thumbnail shows it. */
    val length: String,
    @DrawableRes val thumb: Int,
    /** Where the part starts in the video, in seconds. */
    val start: Int,
) {
    APPS(
        "apps",
        "How to add your app",
        "From your phone, or by its Play link",
        "1:28",
        R.drawable.howto_apps,
        88,
    ),
    CREW(
        "crew",
        "How Crew works",
        "Taking a seat, the nightly round, and the finish",
        "5:45",
        R.drawable.howto_crew,
        176,
    ),
    CIRCLE(
        "circle",
        "How Circle works",
        "Review apps for tix, then ask for feedback on yours",
        "5:32",
        R.drawable.howto_circle,
        521,
    ),
    FULL(
        "full",
        "Full walkthrough",
        "Every part of TestTrack, step by step",
        "14:59",
        R.drawable.howto_full,
        0,
    ),
}

/** One chapter of the video: where it starts, as the player shows it, and what it is called. */
private class Chapter(
    val start: Int,
    val time: String,
    val title: String,
)

private val CHAPTERS =
    listOf(
        Chapter(0, "0:00", "Meet TestTrack"),
        Chapter(40, "0:40", "Your account"),
        Chapter(88, "1:28", "Add your app for closed testing"),
        Chapter(176, "2:56", "Take a seat in a crew"),
        Chapter(286, "4:46", "The nightly run"),
        Chapter(373, "6:13", "Crew chat"),
        Chapter(434, "7:14", "When a crew ends and production access"),
        Chapter(470, "7:50", "Volunteer"),
        Chapter(521, "8:41", "Review an app"),
        Chapter(649, "10:49", "Ask for feedback"),
        Chapter(712, "11:52", "To check"),
        Chapter(772, "12:52", "Disputes"),
        Chapter(853, "14:13", "Settings and help"),
    )

/** What the Bangla button says, in Bangla: it is for the people who read it. */
private const val IN_BANGLA = "বাংলায় দেখুন"

/** Tells a Bangla viewer where the audio track is, since a link cannot choose it: Settings, Audio track, pick Bangla. */
private const val BANGLA_HINT = "সেটিংস > অডিও ট্র্যাক > বাংলা বেছে নিন"

private fun openAt(
    context: Context,
    start: Int,
) = openUrl(context, "$VIDEO_URL?t=$start")

/** Opens [video] in YouTube, or the browser on a phone without it. [fromList] is the Support sheet. */
internal fun watch(
    context: Context,
    video: HowTo,
    bangla: Boolean,
    fromList: Boolean,
) {
    HowToWatch.opened(video.id, bangla, fromList)
    if (bangla) Toast.makeText(context, BANGLA_HINT, Toast.LENGTH_LONG).show()
    openAt(context, video.start)
}

/**
 * One video, as a card's body: its thumbnail, what it shows, and a button for each language. The
 * caller gives it the surface it sits on, so it is the same glass as the cards around it. [onHide]
 * puts a close mark in the corner, for a card that can be put away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HowToBody(
    video: HowTo,
    fromList: Boolean = false,
    onHide: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val t = Tt.colors
    Box(Modifier.fillMaxWidth()) {
        Row {
            Thumb(video) { watch(context, video, bangla = false, fromList) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    // Clear of the close mark in the corner, when there is one.
                    Modifier.padding(end = if (onHide != null) 24.dp else 0.dp),
                    style = TextStyles.RowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = t.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    video.line,
                    style = TextStyles.RowLine,
                    color = t.text3,
                )
                Spacer(Modifier.height(8.dp))
                // A row while both fit, two lines at a large font size rather than a cut label. Both
                // pills are the one height: Bangla script stands taller than the Latin beside it.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RowPill("Watch", PillKind.SOFT) { watch(context, video, bangla = false, fromList) }
                    RowPill(IN_BANGLA, PillKind.GHOST) { watch(context, video, bangla = true, fromList) }
                }
            }
        }
        if (onHide != null) {
            // Drawn small and touched large: the 40 dp target reaches out over the card's padding.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 12.dp, y = (-12).dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Hide", onClick = onHide),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.X, "Hide", Modifier.size(16.dp), tint = t.text4)
            }
        }
    }
}

/**
 * One video as a card of its own, for the Open tab's guide: thumbnail and what it shows on top, a
 * Watch button and a Bangla one side by side under them. Less round than the row pills, to read
 * as buttons rather than chips.
 */
@Composable
internal fun HowToCard(video: HowTo) {
    val context = LocalContext.current
    val t = Tt.colors
    val corner = RoundedCornerShape(10.dp)
    CrewCard(padding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumb(video) { watch(context, video, bangla = false, fromList = false) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title,
                    style = TextStyles.RowTitle,
                    fontWeight = FontWeight.SemiBold,
                    color = t.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    video.line,
                    style = TextStyles.RowLine,
                    color = t.text3,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RowPill(
                "Watch",
                PillKind.SOFT,
                modifier = Modifier.weight(1f),
                leading = Lucide.Play,
                shape = corner,
            ) { watch(context, video, bangla = false, fromList = false) }
            RowPill(
                IN_BANGLA,
                PillKind.GHOST,
                modifier = Modifier.weight(1f),
                leading = Lucide.Play,
                shape = corner,
            ) { watch(context, video, bangla = true, fromList = false) }
        }
    }
}

/** The video's own thumbnail, with a play mark and its length, as YouTube shows one. */
@Composable
private fun Thumb(
    video: HowTo,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(width = 112.dp, height = 63.dp)
            .clip(shape)
            .clickable(onClickLabel = "Watch", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(video.thumb), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(t.scrim),
            contentAlignment = Alignment.Center,
        ) {
            // Nudged right: a triangle's weight sits left of its box.
            Icon(Lucide.Play, null, Modifier.size(14.dp).offset(x = 1.dp), tint = t.onAccent)
        }
        Text(
            video.length,
            Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(t.scrim)
                .padding(horizontal = 4.dp),
            style = TextStyles.VideoLength,
            fontWeight = FontWeight.SemiBold,
            color = t.onAccent,
        )
    }
}

/**
 * The video for an empty screen, as two equal pills under the one button: the button stays the
 * thing to do, and the video is there for whoever wants to see how first.
 */
@Composable
internal fun HowToLinks(video: HowTo) {
    val context = LocalContext.current
    val corner = RoundedCornerShape(10.dp)
    Row(
        Modifier.widthIn(max = 240.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RowPill(
            "Watch how",
            PillKind.SOFT,
            modifier = Modifier.weight(1f),
            leading = Lucide.Play,
            shape = corner,
        ) { watch(context, video, bangla = false, fromList = false) }
        RowPill(
            IN_BANGLA,
            PillKind.GHOST,
            modifier = Modifier.weight(1f),
            leading = Lucide.Play,
            shape = corner,
        ) { watch(context, video, bangla = true, fromList = false) }
    }
}

/** The whole video and its chapters, for the Support row under You. */
@Composable
internal fun HowToSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    PickerSheet(
        title = "How-to video",
        subtitle = "Every tap, step by step. It opens in YouTube.",
        onDismiss = onDismiss,
        skipHalf = true,
    ) {
        HowToBody(HowTo.FULL, fromList = true)
        Spacer(Modifier.height(14.dp))
        CardRule()
        Spacer(Modifier.height(14.dp))
        SectionHeading("Chapters", bottom = 4.dp)
        CHAPTERS.forEach { chapter ->
            ChapterRow(chapter) {
                HowToWatch.opened("chapter_${chapter.start}", bangla = false, fromList = true)
                openAt(context, chapter.start)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

/** One chapter: its time on the left, its name beside it, the whole row the tap. */
@Composable
private fun ChapterRow(
    chapter: Chapter,
    onClick: () -> Unit,
) {
    val t = Tt.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = "Watch", role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            chapter.time,
            Modifier.width(52.dp),
            style = TextStyles.RowLine.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = t.accentInk,
        )
        Text(
            chapter.title,
            Modifier.weight(1f),
            style = TextStyles.RowTitle,
            color = t.text,
        )
    }
}

/**
 * Whether Circle's card has been put away: by its close mark, or for good once this phone's account
 * has a review or a request of its own, by when the video has done its job.
 */
internal object HowToCards {
    private const val PREFS = "testtrack.howto"
    private const val CIRCLE_GONE = "circle_gone"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun circleGone(context: Context): Boolean = prefs(context).getBoolean(CIRCLE_GONE, false)

    fun hideCircle(context: Context) = prefs(context).edit { putBoolean(CIRCLE_GONE, true) }
}
