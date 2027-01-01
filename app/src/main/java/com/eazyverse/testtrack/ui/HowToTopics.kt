package com.eazyverse.testtrack.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.composables.icons.lucide.CalendarX
import com.composables.icons.lucide.ClipboardCheck
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.HandHeart
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageCircle
import com.composables.icons.lucide.Moon
import com.composables.icons.lucide.SearchX
import com.composables.icons.lucide.ShieldAlert
import com.composables.icons.lucide.Ticket
import com.composables.icons.lucide.TimerOff
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.UserPlus
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.domain.trn

/*
 * What How to use says: every topic with its steps and notes. Names of buttons and tabs are filled in
 * from the strings those draw, and figures from the rules the app goes by, so neither can drift. The
 * figures typed in strings_howto.xml are the server's alone (its rules.py and volunteer_rules.py).
 */

/** One sentence: its words, and what fills them in when they are drawn, in the language of that moment. */
internal class HowToLine(
    private val text: Int,
    private vararg val fills: () -> Any,
) {
    fun words(b: SpanStyle): AnnotatedString = styled(text, *fills.map { it() }.toTypedArray(), b = b)
}

/** A sentence of the box under the steps, led by an icon; in amber when [warn]. */
internal class HowToNote(
    val icon: ImageVector,
    val line: HowToLine,
    val warn: Boolean = false,
)

internal enum class HowToGroup(
    val title: Int,
) {
    CREW(R.string.howto_group_crew),
    TIX(R.string.howto_group_tix),
    FEEDBACK(R.string.howto_group_feedback),
    PROBLEM(R.string.howto_group_problem),
}

/** What a button or a tab is called. */
private fun name(
    @StringRes id: Int,
): () -> Any = { tr(id) }

private fun tix(count: Int): () -> Any = { trn(R.plurals.common_tix, count) }

private fun tap(
    @StringRes button: Int,
) = HowToLine(R.string.howto_step_tap, name(button))

private fun youRow(
    @StringRes row: Int,
) = HowToLine(R.string.howto_step_you_row, name(R.string.you_tab_you), name(row))

private val OpenCrews = HowToLine(R.string.howto_step_open_tab, name(R.string.you_tab_crew), name(R.string.cpage_tab_open))
private val JoinGroup = HowToLine(R.string.vset_line_group)
private val Allow = HowToLine(R.string.howto_step_allow)
private val Midnight = HowToLine(R.string.howto_step_midnight)
private val Install = HowToLine(R.string.howto_step_install)

/** The topics, in the order of the list. */
internal enum class HowToTopic(
    /** The name Remote Config knows it by (domain/HowToVideo.kt). Never changes. */
    val id: String,
    val group: HowToGroup,
    val title: Int,
    /** The picture of the video's chapter it is in, for the Watch card; null for one with no video. */
    val picture: Int?,
    /** In the list in place of the picture, for a topic that is not a chapter of its own. */
    val glyph: ImageVector?,
    val steps: List<HowToLine>,
    val notes: List<HowToNote> = emptyList(),
) {
    JOIN_GROUP(
        "join_group",
        HowToGroup.CREW,
        R.string.sys_group_title_join,
        R.drawable.howto_ch_02,
        null,
        listOf(
            youRow(R.string.you_group_title),
            tap(R.string.sys_group_open),
            HowToLine(R.string.howto_group_account),
            HowToLine(R.string.howto_group_join),
            HowToLine(R.string.howto_group_back),
        ),
        listOf(HowToNote(Lucide.Info, HowToLine(R.string.howto_group_posts))),
    ),
    ADD_APP(
        "add_app",
        HowToGroup.CREW,
        R.string.howto_add_app,
        R.drawable.howto_ch_03,
        null,
        listOf(
            HowToLine(R.string.howto_step_plus, name(R.string.you_add_app)),
            HowToLine(R.string.howto_add_choose, name(R.string.circle_ask_where_closed)),
            HowToLine(R.string.howto_add_copy),
            HowToLine(R.string.howto_add_testers),
            HowToLine(R.string.howto_add_paste),
            HowToLine(R.string.howto_add_rollout),
            HowToLine(R.string.howto_add_back, name(R.string.apps_add_to_mine)),
        ),
    ),
    TAKE_SEAT(
        "take_seat",
        HowToGroup.CREW,
        R.string.howto_take_seat,
        R.drawable.howto_ch_04,
        null,
        listOf(
            OpenCrews,
            HowToLine(R.string.howto_seat_pick, name(R.string.seat_take_seat)),
            HowToLine(R.string.howto_seat_login),
            HowToLine(R.string.howto_seat_boxes),
            HowToLine(R.string.howto_seat_take, name(R.string.seat_take_seat), tix(CrewRules.SEAT_COST)),
            HowToLine(R.string.howto_seat_install),
        ),
        listOf(HowToNote(Lucide.Moon, HowToLine(R.string.howto_seat_starts))),
    ),
    NIGHTLY(
        "nightly",
        HowToGroup.CREW,
        R.string.howto_nightly,
        R.drawable.howto_ch_05,
        null,
        listOf(
            HowToLine(R.string.howto_night_install),
            HowToLine(R.string.howto_step_open_then, name(R.string.you_tab_crew), name(R.string.cpage_tab_run)),
            tap(R.string.run_summary_run_all),
            Allow,
            HowToLine(R.string.howto_night_leave),
            Midnight,
            HowToLine(R.string.howto_night_feedback, { CrewRules.FEEDBACK_BY_NIGHT }),
        ),
    ),
    CREW_ENDS(
        "crew_ends",
        HowToGroup.CREW,
        R.string.howto_crew_ends,
        R.drawable.howto_ch_07,
        null,
        listOf(
            HowToLine(R.string.howto_step_open_then, name(R.string.you_tab_crew), name(R.string.cpage_tab_record)),
            HowToLine(R.string.howto_ends_claim, { trn(R.plurals.cpage_record_claim, CrewRules.SEAT_COST) }),
            HowToLine(R.string.howto_ends_apply),
            HowToLine(R.string.howto_ends_honest),
            HowToLine(R.string.howto_ends_tell, name(R.string.cpage_tab_record)),
        ),
    ),
    CREW_CHAT(
        "crew_chat",
        HowToGroup.CREW,
        R.string.sys_chat_channel,
        R.drawable.howto_ch_06,
        null,
        listOf(
            HowToLine(R.string.howto_chat_open, name(R.string.you_tab_crew)),
            tap(R.string.chat_entry),
            HowToLine(R.string.howto_chat_mention),
            tap(R.string.chat_send),
            HowToLine(R.string.howto_chat_hold),
        ),
    ),
    TIX(
        "tix",
        HowToGroup.TIX,
        R.string.howto_tix,
        R.drawable.howto_ch_02,
        Lucide.Ticket,
        listOf(
            HowToLine(R.string.howto_tix_start),
            HowToLine(R.string.howto_tix_earn, name(R.string.you_tab_circle)),
            HowToLine(R.string.howto_tix_spend),
            HowToLine(R.string.howto_tix_back, tix(CrewRules.SEAT_COST)),
        ),
    ),
    REVIEW(
        "review",
        HowToGroup.TIX,
        R.string.howto_review,
        R.drawable.howto_ch_09,
        null,
        listOf(
            HowToLine(R.string.howto_review_pick, name(R.string.you_tab_circle)),
            HowToLine(R.string.howto_review_start, name(R.string.review_start)),
            Install,
            HowToLine(R.string.howto_review_use),
            HowToLine(R.string.howto_review_leave),
            HowToLine(R.string.howto_review_send),
        ),
        listOf(HowToNote(Lucide.Clock, HowToLine(R.string.howto_review_wait))),
    ),
    VOLUNTEER(
        "volunteer",
        HowToGroup.TIX,
        R.string.howto_volunteer,
        null,
        Lucide.HandHeart,
        listOf(
            OpenCrews,
            HowToLine(R.string.howto_vol_pick, name(R.string.lobby_vol_button)),
            tap(R.string.vset_start),
            JoinGroup,
            HowToLine(R.string.howto_vol_install),
            HowToLine(R.string.howto_vol_nightly),
        ),
        listOf(
            HowToNote(Lucide.Ticket, HowToLine(R.string.howto_vol_pays, tix(CrewRules.VOLUNTEER_NIGHT_TIX))),
            HowToNote(Lucide.Moon, HowToLine(R.string.howto_vol_late)),
            HowToNote(Lucide.TriangleAlert, HowToLine(R.string.vset_miss_counts), warn = true),
        ),
    ),
    INVITE(
        "invite",
        HowToGroup.TIX,
        R.string.you_invite_title,
        null,
        Lucide.UserPlus,
        listOf(
            youRow(R.string.you_invite_title),
            tap(R.string.you_invites_share),
            HowToLine(R.string.howto_invite_send),
        ),
        listOf(HowToNote(Lucide.Ticket, HowToLine(R.string.howto_invite_pays))),
    ),
    ASK(
        "ask",
        HowToGroup.FEEDBACK,
        R.string.circle_ask_title,
        R.drawable.howto_ch_10,
        null,
        listOf(
            HowToLine(R.string.howto_step_plus, name(R.string.you_add_feedback)),
            HowToLine(R.string.howto_ask_app),
            HowToLine(R.string.howto_ask_count),
            HowToLine(
                R.string.howto_ask_level,
                name(R.string.circle_level_stars),
                name(R.string.circle_level_written),
                name(R.string.circle_level_detailed),
            ),
            HowToLine(R.string.howto_ask_pay),
            HowToLine(R.string.howto_ask_post, name(R.string.circle_ask_for_feedback)),
        ),
        listOf(HowToNote(Lucide.Ticket, HowToLine(R.string.howto_ask_back))),
    ),
    CHECK(
        "check",
        HowToGroup.FEEDBACK,
        R.string.howto_check,
        null,
        Lucide.ClipboardCheck,
        listOf(
            HowToLine(R.string.howto_step_open_then, name(R.string.you_tab_circle), name(R.string.circle_tab_check)),
            HowToLine(R.string.howto_check_open),
            HowToLine(R.string.howto_check_find),
            HowToLine(R.string.howto_check_accept, name(R.string.circle_check_accept)),
            HowToLine(R.string.howto_check_again, name(R.string.circle_check_ask_again)),
            HowToLine(R.string.howto_check_refuse, name(R.string.circle_check_refuse)),
        ),
        listOf(
            HowToNote(Lucide.Clock, HowToLine(R.string.howto_check_nothing)),
            HowToNote(
                Lucide.MessageCircle,
                HowToLine(R.string.howto_check_answer, { trn(R.plurals.circle_hours, FeedRules.ANSWER_HOURS) }),
            ),
        ),
    ),
    NOT_ON_PLAY(
        "not_on_play",
        HowToGroup.PROBLEM,
        R.string.howto_not_on_play,
        R.drawable.howto_ch_05,
        Lucide.SearchX,
        listOf(
            JoinGroup,
            HowToLine(R.string.howto_play_account),
            HowToLine(R.string.howto_play_wait),
            HowToLine(R.string.howto_play_report, name(R.string.run_sheet_report_problem)),
        ),
    ),
    NOT_VERIFIED(
        "not_verified",
        HowToGroup.PROBLEM,
        R.string.howto_not_verified,
        R.drawable.howto_ch_03,
        Lucide.ShieldAlert,
        listOf(
            HowToLine(R.string.howto_verify_open),
            HowToLine(R.string.howto_verify_paste),
            HowToLine(R.string.howto_verify_rollout),
            HowToLine(R.string.howto_verify_now, name(R.string.apps_verify_now)),
        ),
        listOf(HowToNote(Lucide.Clock, HowToLine(R.string.howto_verify_slow))),
    ),
    NOT_COUNTED(
        "not_counted",
        HowToGroup.PROBLEM,
        R.string.howto_not_counted,
        R.drawable.howto_ch_05,
        Lucide.TimerOff,
        listOf(Install, Allow, HowToLine(R.string.howto_count_keep), Midnight),
    ),
    MISSED(
        "missed",
        HowToGroup.PROBLEM,
        R.string.howto_missed,
        R.drawable.howto_ch_04,
        Lucide.CalendarX,
        listOf(
            HowToLine(R.string.howto_missed_what, { trn(R.plurals.common_apps, CrewRules.MISS_UNOPENED) }),
            HowToLine(R.string.howto_missed_out, { CrewRules.MISSES_IN_A_ROW }),
            HowToLine(R.string.howto_missed_ask, name(R.string.cpage_out_ask)),
            HowToLine(R.string.howto_missed_say),
        ),
    ),
    ;

    companion object {
        fun of(id: String): HowToTopic? = entries.firstOrNull { it.id == id }
    }
}
