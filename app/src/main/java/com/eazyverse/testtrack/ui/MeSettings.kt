package com.eazyverse.testtrack.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CirclePlay
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Languages
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UserX
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.ui.theme.KitDark
import com.eazyverse.testtrack.ui.theme.KitLight
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.ThemeMode
import mkit.ui.KitCoverSwap
import mkit.ui.KitRow
import mkit.ui.RowGroup
import mkit.ui.RowTrailing
import mkit.ui.ThemeCard
import mkit.ui.ThemeLabels
import mkit.ui.TileTone
import mkit.ui.UpdateRow
import mkit.ui.UpdateRowLabels
import mkit.ui.UpdateUi
import mkit.ui.SectionHeading as KitHeading
import mkit.ui.ThemeMode as KitThemeMode

/*
 * The settings on the You page (MeScreen.kt), in groups by what each is for: how the app
 * looks, what testing needs, help and a word to us, and the account, with Sign out last. The rows, the
 * groups, the theme card and the update row are the shared UI kit's (mkit.ui) in TestTrack's own
 * colours; see ui/theme/TestTrackKit.kt.
 */

/** Where the deletion request lives. The site owns the page. */
internal const val DELETE_ACCOUNT = "https://eazyverse.com/apps/testtrack/delete-account"

/** Everything a setting on the You page can do. */
internal class SettingsActions(
    val onMode: (ThemeMode) -> Unit = {},
    val onLanguage: () -> Unit = {},
    val onGroup: () -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onHowTo: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onFeedback: () -> Unit = {},
    val onInvite: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onChangeAccount: () -> Unit = {},
    /** The last change of Google account back again, possible until the time given. */
    val onUndoAccount: (Long) -> Unit = {},
    val onBlocked: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/** What the settings show, all of it read somewhere else. */
internal data class SettingsView(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    /** The language chosen for the app; null while it follows the phone. */
    val language: Language? = null,
    /** On the testers group new people are asked to join. */
    val group: Boolean = false,
    /** Only on an older group: the row says there is a new one. */
    val newGroup: Boolean = false,
    /** Asked to join our new group, whatever else is joined: the row says it has to be done. */
    val moveGroup: Boolean = false,
    /** Notifications are allowed for the app. */
    val notifications: Boolean = false,
    /** The invite line from the server; null until it answers, when the row shows its plain one. */
    val invite: InviteRow? = null,
    /** There is a mail app to write feedback in. */
    val mailable: Boolean = true,
)

/**
 * The groups, each an item of the You page's list. Signed out only what works without an account is
 * here. [canEdit] is false while there is no profile to change and none on its way. [canChange] is the
 * server's word that this account may move to another Google account.
 */
internal fun LazyListScope.settingsGroups(
    view: SettingsView,
    actions: SettingsActions,
    update: UpdateOffer?,
    signedOut: Boolean,
    canEdit: Boolean,
    canChange: Boolean,
) {
    item(key = "appearance") { Column { Appearance(view, actions) } }
    if (!signedOut) item(key = "testing") { Column { Testing(view, actions) } }
    item(key = "support") { Column { Support(actions, update) } }
    item(key = "feedback") { Column { Feedback(view, actions, signedOut) } }
    if (!signedOut) item(key = "account") { Column { Account(actions, canEdit, canChange) } }
}

@Composable
private fun Appearance(
    view: SettingsView,
    actions: SettingsActions,
) {
    KitHeading(tr(R.string.you_settings_appearance))
    RowGroup {
        ThemeCard(
            mode =
                when (view.mode) {
                    ThemeMode.SYSTEM -> KitThemeMode.System
                    ThemeMode.LIGHT -> KitThemeMode.Light
                    ThemeMode.DARK -> KitThemeMode.Dark
                },
            onMode = {
                actions.onMode(
                    when (it) {
                        KitThemeMode.System -> ThemeMode.SYSTEM
                        KitThemeMode.Light -> ThemeMode.LIGHT
                        KitThemeMode.Dark -> ThemeMode.DARK
                    },
                )
            },
            labels =
                ThemeLabels(
                    system = tr(R.string.you_theme_system),
                    light = tr(R.string.you_theme_light),
                    dark = tr(R.string.you_theme_dark),
                    title = tr(R.string.you_theme_title),
                ),
            light = KitLight,
            dark = KitDark,
        )
        KitRow(
            title = tr(R.string.you_language_title),
            icon = Lucide.Languages,
            trailing = RowTrailing.Value(view.language?.name ?: tr(R.string.you_language_phone)),
            onClick = actions.onLanguage,
        )
    }
}

/** The words of [id] as something that has to be done. */
@Composable
private fun amber(id: Int): AnnotatedString = AnnotatedString(tr(id), SpanStyle(color = Tt.colors.warn, fontWeight = FontWeight.SemiBold))

/** What testing needs. Each row is amber, with its button, while it is not set. */
@Composable
private fun Testing(
    view: SettingsView,
    actions: SettingsActions,
) {
    KitHeading(tr(R.string.you_settings_testing))
    RowGroup {
        KitCoverSwap(view.group && !view.moveGroup, label = "testersGroup") { joined ->
            val move = !joined && view.moveGroup
            KitRow(
                title = tr(R.string.you_group_title),
                subtitle =
                    tr(
                        when {
                            joined -> R.string.you_group_joined_line
                            move -> R.string.you_group_move_line
                            view.newGroup -> R.string.you_group_new_line
                            else -> R.string.you_group_join_line
                        },
                    ),
                subtitleAnnotated = if (move) amber(R.string.you_group_move_line) else null,
                icon = Lucide.Users,
                tone = if (joined) TileTone.Accent else TileTone.Warn,
                trailing =
                    if (joined) {
                        RowTrailing.Value(tr(R.string.you_group_joined))
                    } else {
                        RowTrailing.Pill(tr(R.string.you_group_join), onClick = actions.onGroup)
                    },
                onClick = actions.onGroup,
            )
        }
        KitCoverSwap(view.notifications, label = "notifications") { on ->
            KitRow(
                title = tr(R.string.you_notifications_title),
                subtitle = tr(if (on) R.string.you_notifications_on_line else R.string.you_notifications_off_line),
                icon = Lucide.Bell,
                tone = if (on) TileTone.Accent else TileTone.Warn,
                trailing =
                    if (on) {
                        RowTrailing.Value(tr(R.string.you_notifications_on))
                    } else {
                        RowTrailing.Pill(tr(R.string.you_notifications_turn_on), onClick = actions.onNotifications)
                    },
                onClick = actions.onNotifications,
            )
        }
    }
}

/**
 * How to use and About, signed out too, with the update last in the group. That one is there only while
 * there is an update: its row opens and closes itself.
 */
@Composable
private fun Support(
    actions: SettingsActions,
    update: UpdateOffer?,
) {
    KitHeading(tr(R.string.you_settings_support))
    RowGroup {
        KitRow(
            title = tr(R.string.howto_title),
            subtitle = tr(R.string.howto_row_line),
            icon = Lucide.CirclePlay,
            trailing = RowTrailing.Chevron,
            onClick = actions.onHowTo,
        )
        // No privacy row: the About page carries the policy, in its footer.
        KitRow(
            title = tr(R.string.you_about_row_title),
            subtitle = tr(R.string.you_about_row_line),
            icon = Lucide.Info,
            trailing = RowTrailing.Chevron,
            onClick = actions.onAbout,
        )
        // Update downloads, Restart asks first: both are the offer's own tap. See [ProvideUpdateOffer].
        UpdateRow(
            state = update.row(),
            labels = UpdateWords,
            onUpdate = { update?.onTap?.invoke() },
            onRestart = { update?.onTap?.invoke() },
            version = update?.version,
        )
    }
}

/** Rating, feedback and inviting, in the order and the group our other apps have them. */
@Composable
private fun Feedback(
    view: SettingsView,
    actions: SettingsActions,
    signedOut: Boolean,
) {
    val gold = Tt.colors.gold
    KitHeading(tr(R.string.you_settings_feedback))
    RowGroup {
        // The stars are drawn in the sentence and are not a control: the whole row goes to the listing.
        KitRow(
            title = tr(R.string.you_rating_question),
            subtitle = tr(R.string.you_rate_row_line),
            subtitleAnnotated = styled(R.string.you_rate_row_stars, b = SpanStyle(color = gold)),
            icon = Lucide.Star,
            trailing = RowTrailing.Chevron,
            onClick = actions.onRate,
        )
        // Left out on a phone with no mail app, where it could only open a dead end.
        if (view.mailable) {
            KitRow(
                title = tr(R.string.you_action_send_feedback),
                subtitle = tr(R.string.you_feedback_row_line),
                icon = Lucide.MessageSquare,
                trailing = RowTrailing.Chevron,
                onClick = actions.onFeedback,
            )
        }
        KitRow(
            title = tr(R.string.you_invite_title),
            // Signed out the row never promises tix, even if the info is still in memory.
            subtitle = view.invite?.line.takeUnless { signedOut } ?: tr(R.string.you_invite_row_share),
            icon = Lucide.UserPlus,
            trailing = RowTrailing.Chevron,
            onClick = actions.onInvite,
        )
    }
}

/** The offer as the kit's update row takes it. A percent only once Play has said how big it is. */
private fun UpdateOffer?.row(): UpdateUi =
    when (this?.state) {
        null -> UpdateUi.None
        UpdateOffer.State.AVAILABLE -> UpdateUi.Waiting(version)
        UpdateOffer.State.DOWNLOADING -> UpdateUi.Downloading((progress * 100).toInt().takeIf { progress >= 0f })
        UpdateOffer.State.READY -> UpdateUi.Ready
    }

private val UpdateWords: UpdateRowLabels
    get() =
        UpdateRowLabels(
            version = { tr(R.string.you_update_version, it.orEmpty()) },
            newTag = tr(R.string.you_update_new_tag),
            readyToDownload = tr(R.string.you_update_ready),
            downloading = tr(R.string.you_update_downloading),
            restartToFinish = tr(R.string.you_update_restart_to_finish),
            update = tr(R.string.you_update_action),
            restart = tr(R.string.you_update_restart),
            versionUnknown = tr(R.string.you_update_available),
        )

@Composable
private fun Account(
    actions: SettingsActions,
    canEdit: Boolean,
    canChange: Boolean,
) {
    KitHeading(tr(R.string.you_settings_account))
    RowGroup {
        if (canEdit) {
            KitRow(
                title = tr(R.string.you_edit_profile),
                subtitle = tr(R.string.you_account_edit_line),
                icon = Lucide.Pencil,
                trailing = RowTrailing.Chevron,
                onClick = actions.onEdit,
            )
        }
        if (canChange) {
            KitRow(
                title = tr(R.string.account_change_title),
                subtitle = tr(R.string.account_change_line),
                icon = Lucide.ArrowLeftRight,
                trailing = RowTrailing.Chevron,
                onClick = actions.onChangeAccount,
            )
        }
        KitRow(
            title = tr(R.string.you_account_blocked),
            subtitle = tr(R.string.you_account_blocked_line),
            icon = Lucide.UserX,
            trailing = RowTrailing.Chevron,
            onClick = actions.onBlocked,
        )
        KitRow(
            title = tr(R.string.you_account_delete),
            subtitle = tr(R.string.you_account_delete_line),
            icon = Lucide.Trash2,
            trailing = RowTrailing.Chevron,
            onClick = actions.onDelete,
        )
        KitRow(
            title = tr(R.string.you_action_sign_out),
            icon = Lucide.LogOut.mirrored(),
            tone = TileTone.Danger,
            danger = true,
            onClick = actions.onSignOut,
        )
    }
}
