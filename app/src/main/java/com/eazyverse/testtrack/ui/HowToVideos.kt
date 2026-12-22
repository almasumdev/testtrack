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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Play
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.tabular
import com.eazyverse.testtrack.viewmodel.HowToWatch

/*
 * The how-to video: one video on YouTube that covers the whole app, with English and Bangla audio
 * tracks and English and Bangla subtitles, cut into chapters. The part on disputes (12:52 to 14:13)
 * shows members voting, which is gone, so it is not offered here. Three places bring the video up:
 * the welcome popup when the app opens (HowToWelcome.kt), a small tile on the screens whose steps a
 * chapter explains (HowToSpot.kt), and the sheet in Settings, which offers the whole video
 * and every chapter for when both have gone.
 *
 * A tap opens it in YouTube: nothing is played in the app and nothing is bundled but the
 * thumbnails. YouTube has no link that picks an audio track, so the Bangla button opens the same
 * link and tells the viewer to choose Bangla in the player's settings. Both buttons are always
 * offered side by side, because the app itself is English and its Bangla readers are the reason
 * the second track exists.
 */

/** The one video, where it lives, how long it is and where its last chapter ends. */
internal object HowToVideo {
    /** The YouTube video id. */
    const val ID = "BSmBx1EicRE"
    const val URL = "https://youtu.be/$ID"
    const val LENGTH = "16:08"
    const val END_SECONDS = 968
}

/** The video's parts, in order. [start] is in seconds; [thumb] is the picture shown for it. */
internal enum class Chapter(
    /** The fixed id the analytics event carries. */
    val id: String,
    val title: String,
    val start: Int,
    @DrawableRes val thumb: Int,
    /** Where it ends, when that is not where the next one starts. */
    private val end: Int? = null,
) {
    MEET("meet", "Meet TestTrack", 0, R.drawable.howto_ch_01),
    ACCOUNT("account", "Your account", 40, R.drawable.howto_ch_02),
    ADD_APP("add_app", "Add your app", 88, R.drawable.howto_ch_03),
    SEAT("seat", "Take a seat in a crew", 176, R.drawable.howto_ch_04),
    RUN("run", "The nightly run", 286, R.drawable.howto_ch_05),
    CHAT("chat", "Crew chat", 373, R.drawable.howto_ch_06),
    CREW_ENDS("crew_ends", "When a crew ends", 434, R.drawable.howto_ch_07),
    VOLUNTEER("volunteer", "Volunteer", 470, R.drawable.howto_ch_08),
    REVIEW("review", "Review an app", 521, R.drawable.howto_ch_09),
    ASK("ask", "Ask for feedback", 649, R.drawable.howto_ch_10),
    TO_CHECK("to_check", "To check", 712, R.drawable.howto_ch_11, end = 772),
    INVITE("invite", "Invite a developer", 853, R.drawable.howto_ch_13),
    SETTINGS("settings", "Settings and help", 922, R.drawable.howto_ch_14),
    ;

    /** How long the part runs: up to its own end, the next one, or the end of the video for the last. */
    val seconds: Int
        get() = (end ?: entries.getOrNull(ordinal + 1)?.start ?: HowToVideo.END_SECONDS) - start

    /** Where it starts, as the player shows it ("1:28"). */
    val startText: String get() = clock(start)

    /** How long it runs ("2:50"). */
    val lengthText: String get() = clock(seconds)
}

/**
 * Every place a how-to tile can sit. [id] is the fixed key of the place's own close (prefs
 * "spot_gone_<id>"), so closing one place never closes another, even one that shows the same
 * [chapter]. [title] is what the tile says there. Add a line here for every new placement.
 */
internal enum class HowToPlace(
    val id: String,
    val chapter: Chapter,
    val title: String,
) {
    ADD_APP_SCREEN("add_app_screen", Chapter.ADD_APP, "How to add your app"),
    MY_APPS_EMPTY("my_apps_empty", Chapter.ADD_APP, "How to add your app"),
    MY_APPS_SIGNED_OUT("my_apps_signed_out", Chapter.ADD_APP, "How to add your app"),
    CREW_OPEN("crew_open", Chapter.SEAT, "How taking a seat works"),
    LOBBY_EMPTY("lobby_empty", Chapter.SEAT, "How taking a seat works"),
    LOBBY_SIGNED_OUT("lobby_signed_out", Chapter.SEAT, "How taking a seat works"),
    RUN_EMPTY("run_empty", Chapter.RUN, "How the nightly run works"),
    RUN_SIGNED_OUT("run_signed_out", Chapter.RUN, "How the nightly run works"),
    RECORD_LIST("record_list", Chapter.CREW_ENDS, "When a crew ends"),
    RECORD_EMPTY("record_empty", Chapter.CREW_ENDS, "When a crew ends"),
    RECORD_SIGNED_OUT("record_signed_out", Chapter.CREW_ENDS, "When a crew ends"),
    REVIEW_SCREEN("review_screen", Chapter.REVIEW, "How to review an app"),
    FEED_EMPTY("feed_empty", Chapter.REVIEW, "How to review an app"),
    TO_CHECK_LIST("to_check_list", Chapter.TO_CHECK, "How to check a review"),
    TO_CHECK_EMPTY("to_check_empty", Chapter.TO_CHECK, "How to check a review"),
    TO_CHECK_SIGNED_OUT("to_check_signed_out", Chapter.TO_CHECK, "How to check a review"),
    INVITES_SCREEN("invites_screen", Chapter.INVITE, "How invites work"),
}

private fun clock(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** What the Bangla button says, in Bangla: it is for the people who read it. */
private const val IN_BANGLA = "বাংলায় দেখুন"

/** Tells a Bangla viewer where the audio track is, since a link cannot choose it: Settings, Audio track, pick Bangla. */
private const val BANGLA_HINT = "সেটিংস > অডিও ট্র্যাক > বাংলা বেছে নিন"

/**
 * Opens the video in YouTube, or the browser on a phone without it: at [chapter]'s start, or from
 * the beginning when null. [from] is where the tap was, "popup", "spot" or "settings".
 */
internal fun watch(
    context: Context,
    chapter: Chapter?,
    bangla: Boolean,
    from: String,
) {
    HowToWatch.opened(chapter?.id ?: "full", bangla, from)
    if (bangla) Toast.makeText(context, BANGLA_HINT, Toast.LENGTH_LONG).show()
    openUrl(context, if (chapter == null) HowToVideo.URL else "${HowToVideo.URL}?t=${chapter.start}")
}

/** The length chip over a picture's bottom right corner, as YouTube draws one. */
@Composable
internal fun VideoLengthChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Text(
        text,
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(t.scrim)
            .padding(horizontal = 4.dp),
        style = TextStyles.VideoLength,
        fontWeight = FontWeight.SemiBold,
        color = t.onAccent,
    )
}

/** A round play mark of [size] over a picture, its triangle nudged right: a triangle's weight sits left of its box. */
@Composable
internal fun PlayMark(
    size: Dp,
    icon: Dp,
    modifier: Modifier = Modifier,
) {
    val t = Tt.colors
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(t.scrim),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Lucide.Play, null, Modifier.size(icon).offset(x = 1.dp), tint = t.onAccent)
    }
}

/**
 * The whole video's picture, full width at 16 to 9, for the welcome popup and the Settings sheet:
 * a play mark in the middle and the video's length at the bottom right. The tap is the picture's.
 */
@Composable
internal fun HowToPicture(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = "Watch", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.howto_main), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        PlayMark(52.dp, 22.dp)
        VideoLengthChip(HowToVideo.LENGTH, Modifier.align(Alignment.BottomEnd).padding(6.dp))
    }
}

/**
 * Watch and the Bangla button, side by side and the same height: Bangla script stands taller than
 * the Latin beside it. [onWatch] gets whether the Bangla one was tapped.
 */
@Composable
internal fun HowToPills(
    modifier: Modifier = Modifier,
    onWatch: (bangla: Boolean) -> Unit,
) {
    val corner = RoundedCornerShape(10.dp)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RowPill(
            "Watch",
            PillKind.SOFT,
            modifier = Modifier.weight(1f),
            leading = Lucide.Play,
            shape = corner,
            minHeight = 40.dp,
        ) { onWatch(false) }
        RowPill(
            IN_BANGLA,
            PillKind.GHOST,
            modifier = Modifier.weight(1f),
            leading = Lucide.Play,
            shape = corner,
            minHeight = 40.dp,
        ) { onWatch(true) }
    }
}

/** The whole video and its parts, for the Support row in Settings. */
@Composable
internal fun HowToSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val t = Tt.colors
    PickerSheet(
        title = "How to use",
        subtitle = "They open in YouTube.",
        onDismiss = onDismiss,
        skipHalf = true,
        fitMax = 0.92f,
    ) {
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())) {
            HowToPicture { watch(context, null, bangla = false, from = "settings") }
            Spacer(Modifier.height(12.dp))
            Text(
                "How to use TestTrack",
                style = TextStyles.RowTitle,
                fontWeight = FontWeight.SemiBold,
                color = t.text,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "The whole thing, or tap a part below.",
                style = TextStyles.RowLine,
                color = t.text3,
            )
            Spacer(Modifier.height(10.dp))
            HowToPills { bangla -> watch(context, null, bangla, from = "settings") }
            SectionHeading("Parts", count = Chapter.entries.size, top = 22.dp, bottom = 6.dp)
            Chapter.entries.forEachIndexed { index, chapter ->
                if (index > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(t.cardLine))
                }
                PartRow(chapter) { watch(context, chapter, bangla = false, from = "settings") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** One part: its start time on the left, its name beside it, a small play mark at the end, the whole row the tap. */
@Composable
private fun PartRow(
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
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            chapter.startText,
            Modifier.width(44.dp),
            style = TextStyles.RowLine.tabular().copy(fontSize = 13.5.sp),
            fontWeight = FontWeight.SemiBold,
            color = t.accentInk,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            chapter.title,
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = TextStyles.ListName,
            color = t.text,
        )
        Icon(Lucide.Play, null, Modifier.size(12.dp), tint = t.text4)
    }
}

/**
 * What the video's popup and tiles remember, in the file "testtrack.howto".
 *
 *  - The popup: [NEVER] (never again), [SNOOZE] (not before this time) and [FIRST_SEEN] (when it
 *    first showed, for the 21 days after which it stops on its own).
 *  - Each tile: spot_gone_<place id> (HowToPlace), set when its close mark is tapped. Gone for good.
 *  - circle_gone: what the old Circle card wrote. Only read, once, to carry over as [NEVER].
 *
 * Tiles are held in one observable set (SpotGoneSet): one entry per place id, so closing one
 * tile never touches another (not even one of the same chapter), and a list that reads that place
 * drops it in the same frame.
 */
internal object HowToCards {
    private const val PREFS = "testtrack.howto"
    private const val NEVER = "home_never"
    private const val SNOOZE = "home_snooze_until"
    private const val FIRST_SEEN = "home_first_seen"
    private const val CIRCLE_GONE = "circle_gone"
    private const val SPOT = "spot_gone_"

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** How long "Close" leaves the popup alone. */
    const val SNOOZE_DAYS = 3

    /** How long after the first showing the popup stops on its own. */
    const val LIFETIME_DAYS = 21

    /**
     * Whether this app start has already been through the popup's checks, shown or skipped: it
     * comes at most once per start, whichever screen is up. Not saved.
     */
    @Volatile
    var handledThisStart = false

    private var spots: SpotGoneSet? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun spots(context: Context): SpotGoneSet =
        spots ?: SpotGoneSet(
            object : SpotStore {
                private val p = prefs(context)

                override fun isGone(id: String) = p.getBoolean(SPOT + id, false)

                override fun markGone(id: String) = p.edit(commit = true) { putBoolean(SPOT + id, true) }
            },
            HowToPlace.entries.map { it.id },
        ).also { spots = it }

    /** How many tiles are collapsing right now; the items under them stop animating their own placement. */
    private var closingCount by mutableIntStateOf(0)

    /** True while any tile is collapsing. Observable. */
    val closing: Boolean get() = closingCount > 0

    fun closingStarted() {
        closingCount++
    }

    fun closingEnded() {
        closingCount = (closingCount - 1).coerceAtLeast(0)
    }

    // ---------------------------------------------------------------- the popup

    /** Carries the old Circle card's "gone" over to the popup's "never", once. */
    private fun migrate(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(CIRCLE_GONE, false) && !p.getBoolean(NEVER, false)) p.edit { putBoolean(NEVER, true) }
    }

    /** True once the popup is off for good. */
    fun popupNever(context: Context): Boolean {
        migrate(context)
        return prefs(context).getBoolean(NEVER, false)
    }

    /** Whether the popup may show at [now]: not turned off, and not snoozed. */
    fun popupDue(
        context: Context,
        now: Long,
    ): Boolean = !popupNever(context) && now >= prefs(context).getLong(SNOOZE, 0L)

    /** Close, Back or a tap outside: leave it alone for [SNOOZE_DAYS] days. */
    fun snoozePopup(
        context: Context,
        now: Long = System.currentTimeMillis(),
    ) = prefs(context).edit(commit = true) { putLong(SNOOZE, now + SNOOZE_DAYS * DAY_MS) }

    /** "Don't show again", or the video having done its job. Committed at once so a quick app kill cannot lose it. */
    fun neverPopup(context: Context) = prefs(context).edit(commit = true) { putBoolean(NEVER, true) }

    /** Notes when the popup first showed, once. */
    fun markFirstSeen(
        context: Context,
        now: Long,
    ) {
        val p = prefs(context)
        if (p.getLong(FIRST_SEEN, 0L) == 0L) p.edit { putLong(FIRST_SEEN, now) }
    }

    /**
     * Turns the popup off for good when the video has done its job: this account has a review or a
     * request of its own ([involved]), holds a crew seat ([seated]), or [LIFETIME_DAYS] days have
     * passed since it first showed. True when it is now off, whichever reason it was.
     */
    fun retirePopup(
        context: Context,
        now: Long,
        involved: Boolean,
        seated: Boolean,
    ): Boolean {
        if (popupNever(context)) return true
        val first = prefs(context).getLong(FIRST_SEEN, 0L)
        val old = first != 0L && now - first >= LIFETIME_DAYS * DAY_MS
        if (involved || seated || old) {
            neverPopup(context)
            return true
        }
        return false
    }

    // ---------------------------------------------------------------- the tiles

    /** Whether the tile at [place] has been closed. Reads observable state, so a composable re-reads when it changes. */
    fun spotGone(
        context: Context,
        place: HowToPlace,
    ): Boolean = spots(context).isGone(place.id)

    /**
     * Saves [place]'s close the moment its X is tapped, before the collapse plays. The screen
     * still shows the tile (the observable set is unchanged) until [closeSpot].
     */
    fun persistSpotClosed(
        context: Context,
        place: HowToPlace,
    ) {
        spots(context).persist(place.id)
    }

    /** Closes the tile at [place] for good: saved, and gone from the screens. */
    fun closeSpot(
        context: Context,
        place: HowToPlace,
    ) {
        spots(context).close(place.id)
    }
}

/** Whether the tile at [place] is gone, for a composable: a list skips its item while this is true. */
@Composable
internal fun rememberSpotGone(place: HowToPlace): Boolean = HowToCards.spotGone(LocalContext.current, place)
