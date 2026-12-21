package com.eazyverse.testtrack.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.CirclePlay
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
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.Config
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.ui.theme.KitDark
import com.eazyverse.testtrack.ui.theme.KitLight
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.InviteViewModel
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.ThemeChoice
import com.eazyverse.testtrack.viewmodel.ThemeMode
import kotlinx.coroutines.launch
import mkit.ui.Kit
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
import mkit.ui.VersionLine
import mkit.ui.SectionHeading as KitHeading
import mkit.ui.ThemeMode as KitThemeMode

/*
 * Settings, opened from the one row on the You page. The rows, the groups, the theme card and the update
 * row are the shared UI kit's (mkit.ui) in TestTrack's own colours; see ui/theme/TestTrackKit.kt.
 */

/** Where the deletion request lives. The site owns the page. */
private const val DELETE_ACCOUNT = "https://eazyverse.com/apps/testtrack/delete-account"

/** Rows stop getting wider here, so a tablet reads a column and not a stretched list. */
private val PageMax = 600.dp

/** Everything a row on Settings can do. */
internal class SettingsActions(
    val onBack: () -> Unit = {},
    val onMode: (ThemeMode) -> Unit = {},
    val onGroup: () -> Unit = {},
    val onNotifications: () -> Unit = {},
    val onHowTo: () -> Unit = {},
    val onAbout: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onFeedback: () -> Unit = {},
    val onInvite: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onBlocked: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/** What Settings shows, all of it read somewhere else. */
internal data class SettingsView(
    val signedOut: Boolean = false,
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
 * The page with its data. [vm] and [invite] are the You page's own, so a name changed here is changed
 * there. [signedIn] and [notifications] come from the route, which may read the session.
 */
@Composable
fun SettingsScreen(
    signedIn: Boolean,
    notifications: Boolean,
    onBack: () -> Unit,
    onAbout: () -> Unit,
    onBlocked: () -> Unit,
    onInvites: () -> Unit,
    onSignOut: () -> Unit,
    vm: MeViewModel,
    invite: InviteViewModel,
) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val membership = rememberMembership()
    val signedOut = !signedIn || vm.signedOut
    var editing by rememberSaveable { mutableStateOf(false) }
    var signingOut by rememberSaveable { mutableStateOf(false) }
    var videos by rememberSaveable { mutableStateOf(false) }
    // The You page underneath has read the profile already, unless the app was restored straight to here.
    LaunchedEffect(Unit) { if (signedIn && vm.profile == null) vm.load(context) }
    LaunchedEffect(signedOut) { if (!signedOut) invite.load(context) }

    SettingsBody(
        view =
            SettingsView(
                signedOut = signedOut,
                mode = ThemeChoice.mode,
                group = membership.member,
                notifications = notifications,
                invite = invite.row,
                mailable = remember { canMail(context) },
            ),
        update = LocalUpdateOffer.current,
        actions =
            SettingsActions(
                onBack = onBack,
                onMode = { ThemeChoice.choose(context, it) },
                // Joined, it opens the group itself; otherwise the check, and the way to join.
                onGroup = { if (membership.member) links.openUri(Config.GROUP_URL) else membership.startJoin() },
                onNotifications = { openNotificationSettings(context) },
                onHowTo = { videos = true },
                onAbout = onAbout,
                onRate = {
                    ReviewMoment.markRated(context)
                    openPlayListing(context)
                },
                onFeedback = { sendFeedback(context) },
                // Signed out there is no page to open, so it goes straight to the plain share.
                onInvite = {
                    if (signedOut) scope.launch { shareInviteLink(context, invite, signedIn = false) } else onInvites()
                },
                // Not before the profile arrives, or an empty name could be saved over the real one.
                onEdit = {
                    if (vm.profile != null) {
                        vm.clearMessage()
                        editing = true
                    }
                },
                onBlocked = onBlocked,
                onDelete = { links.openUri(DELETE_ACCOUNT) },
                // Asked first: one tap on the last row of the page should not end the session.
                onSignOut = { signingOut = true },
            ),
    )

    if (videos) HowToSheet(onDismiss = { videos = false })
    if (editing) EditProfile(vm, onClose = { editing = false })
    if (signingOut) {
        Ask(
            title = "Sign out?",
            body = "Your crews, reviews and tix stay on your account.",
            confirm = "Sign out",
            destructive = true,
            onConfirm = {
                signingOut = false
                onSignOut()
            },
            onDismiss = { signingOut = false },
        )
    }
}

/** The page, drawn from plain values. Signed out it is how the app looks, help and feedback only. */
@Composable
internal fun SettingsBody(
    view: SettingsView,
    actions: SettingsActions = SettingsActions(),
    update: UpdateOffer? = null,
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { PageBar("Settings", actions.onBack) },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = PageMax)
                    .fillMaxWidth()
                    .padding(start = Kit.space.page, end = Kit.space.page, top = Kit.space.belowBar, bottom = 16.dp),
            ) {
                KitHeading("Appearance", first = true)
                Appearance(view.mode, actions.onMode)
                if (!view.signedOut) Testing(view, actions)
                Support(update, actions)
                Feedback(view, actions)
                if (!view.signedOut) Account(actions)
                VersionLine("v${BuildConfig.VERSION_NAME}")
            }
        }
    }
}

@Composable
private fun Appearance(
    mode: ThemeMode,
    onMode: (ThemeMode) -> Unit,
) {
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

/** Help, and the update last, only while there is one: its row opens and closes itself. */
@Composable
private fun Support(
    update: UpdateOffer?,
    actions: SettingsActions,
) {
    KitHeading("Support")
    RowGroup {
        KitRow(
            title = "How to use",
            subtitle = "Video guide, in English and Bangla",
            icon = Lucide.CirclePlay,
            trailing = RowTrailing.Chevron,
            onClick = actions.onHowTo,
        )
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
private fun Feedback(
    view: SettingsView,
    actions: SettingsActions,
) {
    val gold = Tt.colors.gold
    KitHeading("Feedback")
    RowGroup {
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
        KitRow(
            title = "Invite a developer",
            // Signed out the row never promises tix, even if the info is still in memory.
            subtitle = view.invite?.line.takeUnless { view.signedOut } ?: "Share with other developers",
            icon = Lucide.UserPlus,
            trailing = RowTrailing.Chevron,
            onClick = actions.onInvite,
        )
    }
}

@Composable
private fun Account(actions: SettingsActions) {
    KitHeading("Account")
    RowGroup {
        KitRow(
            title = "Edit profile",
            subtitle = "Your name and picture",
            icon = Lucide.Pencil,
            trailing = RowTrailing.Chevron,
            onClick = actions.onEdit,
        )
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
private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

@Preview(name = "Settings, 360dp", widthDp = 360, heightDp = 1300, showBackground = true)
@Composable
private fun SettingsPreview() {
    TestTrackTheme(darkTheme = false) { SettingsBody(SettingsView(group = true, notifications = true)) }
}

@Preview(name = "Settings, needs you, font 1.5", widthDp = 360, heightDp = 1900, fontScale = 1.5f, showBackground = true)
@Composable
private fun SettingsLargePreview() {
    TestTrackTheme(darkTheme = false) {
        SettingsBody(SettingsView(), update = UpdateOffer(UpdateOffer.State.AVAILABLE, "2.7.27"))
    }
}

@Preview(name = "Settings, dark, signed out", widthDp = 360, heightDp = 800)
@Composable
private fun SettingsDarkPreview() {
    TestTrackTheme(darkTheme = true) { SettingsBody(SettingsView(signedOut = true, mode = ThemeMode.DARK)) }
}
