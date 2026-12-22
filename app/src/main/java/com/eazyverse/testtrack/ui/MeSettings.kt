package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.LogOut
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Star
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UserX
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.domain.InviteRow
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
 * The settings on the You page (MeScreen.kt), in groups by what each is for: what testing needs, how the
 * app looks, help and a word to us, and the account, with Sign out last. The rows, the groups, the theme
 * card and the update row are the shared UI kit's (mkit.ui) in TestTrack's own colours; see
 * ui/theme/TestTrackKit.kt.
 */

/** Where the deletion request lives. The site owns the page. */
internal const val DELETE_ACCOUNT = "https://eazyverse.com/apps/testtrack/delete-account"

/** Everything a setting on the You page can do. */
internal class SettingsActions(
    val onMode: (ThemeMode) -> Unit = {},
    val onGroup: () -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onFeedback: () -> Unit = {},
    val onInvite: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onBlocked: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/** What the settings show, all of it read somewhere else. */
internal data class SettingsView(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    /** On the testers group. */
    val group: Boolean = false,
    /** Notifications are allowed for the app. */
    val notifications: Boolean = false,
    /** The invite line from the server; null until it answers, when the row shows its plain one. */
    val invite: InviteRow? = null,
    /** There is a mail app to write feedback in. */
    val mailable: Boolean = true,
)

/**
 * The groups, each an item of the You page's list. Signed out only what works without an account is
 * here. [canEdit] is false while there is no profile to change and none on its way.
 */
internal fun LazyListScope.settingsGroups(
    view: SettingsView,
    actions: SettingsActions,
    update: UpdateOffer?,
    signedOut: Boolean,
    canEdit: Boolean,
) {
    if (!signedOut) item(key = "testing") { Column { Testing(view, actions) } }
    item(key = "appearance") { Column { Appearance(view.mode, actions.onMode) } }
    item(key = "support") { Column { Support(view, actions, update, signedOut) } }
    if (!signedOut) item(key = "account") { Column { Account(actions, canEdit) } }
}

@Composable
private fun Appearance(
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
) {
    KitHeading("Appearance")
    ThemeCard(
        mode =
            when (mode) {
                ThemeMode.SYSTEM -> KitThemeMode.System
                ThemeMode.LIGHT -> KitThemeMode.Light
                ThemeMode.DARK -> KitThemeMode.Dark
            },
        onMode = {
            onMode(
                when (it) {
                    KitThemeMode.System -> ThemeMode.SYSTEM
                    KitThemeMode.Light -> ThemeMode.LIGHT
                    KitThemeMode.Dark -> ThemeMode.DARK
                },
            )
        },
        labels = ThemeLabels(system = "System", light = "Light", dark = "Dark", title = "Theme"),
        light = KitLight,
        dark = KitDark,
    )
}

/** What testing needs. Each row is amber, with its button, while it is not set. */
@Composable
private fun Testing(
    view: SettingsView,
    actions: SettingsActions,
) {
    KitHeading("Testing")
    RowGroup {
        KitCoverSwap(view.group, label = "testersGroup") { joined ->
            KitRow(
                title = "Testers group",
                subtitle = if (joined) "Owners can add you to tests" else "Join so owners can add you",
                icon = Lucide.Users,
                tone = if (joined) TileTone.Accent else TileTone.Warn,
                trailing = if (joined) RowTrailing.Value("Joined") else RowTrailing.Pill("Join", onClick = actions.onGroup),
                onClick = actions.onGroup,
            )
        }
        KitCoverSwap(view.notifications, label = "notifications") { on ->
            KitRow(
                title = "Notifications",
                subtitle = if (on) "Crew news and reminders" else "No crew news or reminders",
                icon = Lucide.Bell,
                tone = if (on) TileTone.Accent else TileTone.Warn,
                trailing = if (on) RowTrailing.Value("On") else RowTrailing.Pill("Turn on", onClick = actions.onNotifications),
                onClick = actions.onNotifications,
            )
        }
    }
}

/**
 * About, rating, inviting and feedback. The update stands under About only while there is one: its row
 * opens and closes itself.
 */
@Composable
private fun Support(
    view: SettingsView,
    actions: SettingsActions,
    update: UpdateOffer?,
    signedOut: Boolean,
) {
    val gold = Tt.colors.gold
    KitHeading("Support")
    RowGroup {
        // No privacy row: the About page carries the policy, in its footer.
        KitRow(
            title = "About TestTrack",
            subtitle = "Who made it, and more apps",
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
        // The stars are drawn in the sentence and are not a control: the whole row goes to the listing.
        KitRow(
            title = "Enjoying TestTrack?",
            subtitle = "Rate us 5 stars on Google Play",
            subtitleAnnotated =
                buildAnnotatedString {
                    append("Rate us ")
                    withStyle(SpanStyle(color = gold)) { append("★★★★★") }
                    append(" on Google Play")
                },
            icon = Lucide.Star,
            trailing = RowTrailing.Chevron,
            onClick = actions.onRate,
        )
        KitRow(
            title = "Invite a developer",
            // Signed out the row never promises tix, even if the info is still in memory.
            subtitle = view.invite?.line.takeUnless { signedOut } ?: "Share with other developers",
            icon = Lucide.UserPlus,
            trailing = RowTrailing.Chevron,
            onClick = actions.onInvite,
        )
        // Left out on a phone with no mail app, where it could only open a dead end.
        if (view.mailable) {
            KitRow(
                title = "Send feedback",
                subtitle = "Something broken, or missing",
                icon = Lucide.MessageSquare,
                trailing = RowTrailing.Chevron,
                onClick = actions.onFeedback,
            )
        }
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

private val UpdateWords =
    UpdateRowLabels(
        version = { "Version ${it.orEmpty()}" },
        newTag = "New",
        readyToDownload = "Ready to download",
        downloading = "Downloading",
        restartToFinish = "Restart to finish updating",
        update = "Update",
        restart = "Restart",
        versionUnknown = "Update available",
    )

@Composable
private fun Account(
    actions: SettingsActions,
    canEdit: Boolean,
) {
    KitHeading("Account")
    RowGroup {
        if (canEdit) {
            KitRow(
                title = "Edit profile",
                subtitle = "Your name and picture",
                icon = Lucide.Pencil,
                trailing = RowTrailing.Chevron,
                onClick = actions.onEdit,
            )
        }
        KitRow(
            title = "Blocked members",
            subtitle = "Members you hid in crew chats",
            icon = Lucide.UserX,
            trailing = RowTrailing.Chevron,
            onClick = actions.onBlocked,
        )
        KitRow(
            title = "Request account deletion",
            subtitle = "What is removed, and what is kept",
            icon = Lucide.Trash2,
            trailing = RowTrailing.Chevron,
            onClick = actions.onDelete,
        )
        KitRow(
            title = "Sign out",
            icon = Lucide.LogOut,
            tone = TileTone.Danger,
            danger = true,
            onClick = actions.onSignOut,
        )
    }
}

/** This app's page in the system's notification settings, where its channel can be turned on or off. */
internal fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
