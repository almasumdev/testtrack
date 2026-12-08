package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.Config
import com.eazyverse.testtrack.domain.InviteRow
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.DebugSwitches
import com.eazyverse.testtrack.viewmodel.InviteViewModel
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * Current account identity, activity figures and settings, backed by the API.
 */
@Composable
fun MeScreen(
    onSignOut: () -> Unit,
    onSignIn: () -> Unit = {},
    /** Whether notifications are allowed, read live by the shell; shown on the Notifications row. */
    notifications: Boolean = false,
    onAbout: () -> Unit = {},
    onBlocked: () -> Unit = {},
    vm: MeViewModel = viewModel(),
    invite: InviteViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.load(context) }
    LaunchedEffect(vm.signedOut) { if (!vm.signedOut) invite.load(context) }
    WhileShown(onShow = { vm.startLive(context) }, onHide = vm::stopLive)

    val membership = rememberMembership()
    val links = LocalUriHandler.current

    MeBody(
        profile = vm.profile,
        offline = vm.offline,
        signedOut = vm.signedOut,
        // Not before the profile arrives, or an empty name could be saved over the real one.
        onEdit = {
            if (vm.profile != null) {
                vm.clearMessage()
                editing = true
            }
        },
        // Asked first: one tap on the last row of the page should not end the session.
        onSignOut = { signingOut = true },
        onSignIn = onSignIn,
        notifications = notifications,
        onAbout = onAbout,
        onBlocked = onBlocked,
        invite = invite.row,
        onInvite = {
            scope.launch {
                val text = invite.shareText(context, signedIn = !vm.signedOut)
                if (text == null) {
                    Snacks.show(Snack("Your invite link didn't load. Try again.", SnackTone.ERROR))
                } else {
                    shareText(context, "Invite a developer", text)
                }
            }
        },
        onRetry = { vm.load(context) },
        group = membership.member,
        // Joined, it opens the group itself; otherwise the check, and the way to join.
        onGroup = { if (membership.member) links.openUri(Config.GROUP_URL) else membership.startJoin() },
        debug = {
            if (DebugSwitches.visible) {
                MeDebug(
                    noGroup = DebugSwitches.noGroup,
                    onNoGroup = {
                        DebugSwitches.setNoGroup(it)
                        // Off again: the remembered yes is gone, so ask the server as on launch.
                        if (!it) membership.quietly()
                    },
                )
            }
        },
    )

    if (editing) {
        MeEditDialog(
            name = vm.profile?.displayName.orEmpty(),
            photo = vm.profile?.photoUrl.orEmpty(),
            busy = vm.busy,
            error = vm.message,
            onSave = { name, photo -> vm.save(context, name, photo) { editing = false } },
            onDismiss = { editing = false },
        )
    }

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

/** The profile, drawn. Handed its values, so a signed-out or empty account is testable too. */
@Composable
fun MeBody(
    profile: ApiProfile?,
    offline: Boolean = false,
    signedOut: Boolean = false,
    onEdit: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onSignIn: () -> Unit = {},
    notifications: Boolean = false,
    onAbout: () -> Unit = {},
    onBlocked: () -> Unit = {},
    group: Boolean = false,
    onGroup: () -> Unit = {},
    invite: InviteRow? = null,
    onInvite: () -> Unit = {},
    onRetry: () -> Unit = {},
    /** Under the settings, for the debug section; nothing in a release build. */
    debug: @Composable () -> Unit = {},
) {
    if (signedOut) {
        // The sign-in ask, then what needs no account: About, rating and feedback, and the version.
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().scrollEdgeFade(list),
            state = list,
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = FootRoom + dockRoom()),
        ) {
            item {
                // At its own height rather than a share of the screen, which cut the button in
                // half on a short phone; the settings follow straight after.
                RobotState(
                    Prop.Lock,
                    "Sign in to see your profile",
                    "Your points, your place on the board and every app you have opened, kept for you.",
                    action = "Sign in",
                    onAction = onSignIn,
                    fill = false,
                )
            }
            item { AppearanceGroup() }
            item { SupportGroup(onAbout, invite, onInvite) }
            item { VersionLine() }
        }
        return
    }
    if (offline && profile == null) {
        // The robot, like every other tab that could not load.
        RobotOffline("Your record didn't load", onRetry = onRetry)
        return
    }
    // Until it arrives the account rows are already there; only the person and figures shimmer.
    val shown = profile.takeUnless { DebugLooks.holdLoading }

    val list = rememberLazyListState()
    LazyColumn(
        Modifier.fillMaxSize().scrollEdgeFade(list),
        state = list,
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 12.dp, bottom = FootRoom + dockRoom()),
    ) {
        item { LoadSwap(shown == null) { if (it) WhoLoading() else shown?.let { p -> Who(p, onEdit) } } }
        item { SectionHeading("Your record", top = MeHeadingTop, bottom = MeHeadingBottom) }
        item {
            LoadSwap(shown == null) { waiting ->
                if (waiting || shown == null) return@LoadSwap RecordGridLoading()
                RecordGrid(
                    points = shown.points,
                    place = shown.place,
                    opens = shown.opens,
                    reviews = shown.reviews,
                    crewsRunning = shown.crewsRunning,
                    crewsFilled = shown.crewsFilled,
                )
            }
        }
        item {
            MeSettings(
                onEdit = onEdit,
                onSignOut = onSignOut,
                group = group,
                onGroup = onGroup,
                notifications = notifications,
                onAbout = onAbout,
                onBlocked = onBlocked,
                invite = invite,
                onInvite = onInvite,
            )
        }
        item { debug() }
        item { VersionLine() }
    }
}

/**
 * The person: the face on the left, the name, address and small facts beside it.
 *
 * Straight on the page rather than in a box, so the points under it are the one boxed thing at the
 * top and the eye goes there next. The face is the part that does something, and the pencil on it
 * says so. The balance is not here: the header over every tab already shows it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Who(
    profile: ApiProfile,
    onEdit: () -> Unit,
) {
    val t = Tt.colors
    Row(Modifier.padding(start = 2.dp, top = 2.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        // The badge sits outside the clip, or the circle cuts the pencil in half.
        Box {
            Box(
                Modifier
                    .size(FaceSize)
                    .clip(CircleShape)
                    .clickableRole("Edit profile", onEdit)
                    .background(t.glass)
                    .border(1.dp, t.glassBorder, CircleShape)
                    .padding(3.dp),
            ) {
                Avatar(
                    profile.photoUrl,
                    initialOf(profile.displayName),
                    size = FaceSize - 6.dp,
                    letterStyle = TextStyles.ProfileLetter,
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit)
                    .background(t.glass)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(t.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Lucide.Pencil, "Edit profile", Modifier.size(10.dp), tint = t.onAccent)
            }
        }
        Spacer(Modifier.width(WhoGap))
        Column(Modifier.weight(1f)) {
            Text(
                profile.displayName.ifBlank { profile.email.substringBefore('@') },
                style = TextStyles.ProfileName,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                profile.email,
                style = TextStyles.ProfileEmail,
                color = t.text3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                memberSince(profile.joinedAt)?.let { StatusChip(it, Tone.QUIET, Lucide.CalendarDays, size = ChipSize.SMALL) }
                localTime(profile.timezone)?.let { StatusChip(it, Tone.QUIET, Lucide.Clock, size = ChipSize.SMALL) }
            }
        }
    }
}

internal val FaceSize = 64.dp

/** Between the face and the words beside it. */
internal val WhoGap = 14.dp

/** "Since Sep 2026", from the server's timestamp, or null if it cannot be read. */
private fun memberSince(joinedAt: String): String? =
    runCatching {
        "Since " + OffsetDateTime.parse(joinedAt).format(DateTimeFormatter.ofPattern("MMM yyyy"))
    }.getOrNull()

/** "Dhaka time", from the account's zone id, which is when its testing nights fall. */
private fun localTime(zone: String): String? =
    zone
        .substringAfterLast('/')
        .replace('_', ' ')
        .takeIf { it.isNotBlank() && zone.contains('/') }
        ?.let { "$it time" }

/** Under the version at the foot of the page: twice the gutter, so it does not sit on the dock. */
private val FootRoom = Gutter * 2

/** The version line's words: 12 on 16, medium. */
private val VersionStyle = tileStyle(12f, 16f, FontWeight.Medium)

/** The running version, quietly, at the foot: the short form only. */
@Composable
private fun VersionLine() {
    Text(
        "v${BuildConfig.VERSION_NAME}",
        Modifier.fillMaxWidth().padding(top = 18.dp),
        style = VersionStyle,
        color = Tt.colors.text4,
        textAlign = TextAlign.Center,
    )
}
