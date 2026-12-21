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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Settings
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.DebugSwitches
import mkit.ui.Kit
import mkit.ui.KitRow
import mkit.ui.RowTrailing
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * The You page: who this account is, what it has done, and the way to [SettingsScreen].
 */
@Composable
fun MeScreen(
    onSettings: () -> Unit,
    onSignIn: () -> Unit = {},
    vm: MeViewModel = viewModel(),
) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.load(context) }
    WhileShown(onShow = { vm.startLive(context) }, onHide = vm::stopLive)

    val membership = rememberMembership()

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
        onSettings = onSettings,
        onSignIn = onSignIn,
        onRetry = { vm.load(context) },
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

    if (editing) EditProfile(vm, onClose = { editing = false })
}

/** The profile, drawn. Handed its values, so a signed-out or empty account is testable too. */
@Composable
fun MeBody(
    profile: ApiProfile?,
    offline: Boolean = false,
    signedOut: Boolean = false,
    onEdit: () -> Unit = {},
    onSettings: () -> Unit = {},
    onSignIn: () -> Unit = {},
    onRetry: () -> Unit = {},
    /** Under the Settings row, for the debug section; nothing in a release build. */
    debug: @Composable () -> Unit = {},
) {
    if (signedOut) {
        // The sign-in ask, then Settings, which holds what needs no account.
        val list = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().scrollEdgeFade(list),
            state = list,
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = FootRoom + dockRoom()),
        ) {
            item {
                // At its own height rather than a share of the screen, which cut the button in
                // half on a short phone; the Settings row follows straight after.
                RobotState(
                    Prop.Lock,
                    "Sign in to see your profile",
                    "Your points, your place on the board and every app you have opened, kept for you.",
                    action = "Sign in",
                    onAction = onSignIn,
                    fill = false,
                )
            }
            item { SettingsRow("Theme, help and feedback", onSettings) }
        }
        return
    }
    if (offline && profile == null) {
        // The robot, like every other tab that could not load.
        RobotOffline("Your record didn't load", onRetry = onRetry)
        return
    }
    // Until it arrives the Settings row is already there; only the person and figures shimmer.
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
        item { SettingsRow("Theme, notifications, help, account", onSettings) }
        item { debug() }
    }
}

/** The one way to [SettingsScreen], a step under what is above it. [holds] says what is in there. */
@Composable
private fun SettingsRow(
    holds: String,
    onClick: () -> Unit,
) {
    KitRow(
        title = "Settings",
        modifier = Modifier.padding(top = Kit.space.sectionTop),
        subtitle = holds,
        icon = Lucide.Settings,
        trailing = RowTrailing.Chevron,
        onClick = onClick,
    )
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
                maxLines = 1, // mkit-ui: data
                overflow = TextOverflow.Ellipsis, // mkit-ui: data
            )
            Text(
                profile.email,
                style = TextStyles.ProfileEmail,
                color = t.text3,
                maxLines = 1, // mkit-ui: data
                overflow = TextOverflow.Ellipsis, // mkit-ui: data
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

/** The space over and under each heading on the You page. */
internal val MeHeadingTop = 22.dp
internal val MeHeadingBottom = 8.dp

/** At the foot of the page: twice the gutter, so the last row does not sit on the dock. */
private val FootRoom = Gutter * 2
