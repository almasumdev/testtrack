package com.eazyverse.testtrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.eazyverse.testtrack.BuildConfig
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.accountChangedAt
import com.eazyverse.testtrack.domain.dateFormat
import com.eazyverse.testtrack.domain.isolated
import com.eazyverse.testtrack.domain.onPhoneMillis
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.viewmodel.DebugSwitches
import com.eazyverse.testtrack.viewmodel.GroupAddresses
import com.eazyverse.testtrack.viewmodel.InviteViewModel
import com.eazyverse.testtrack.viewmodel.LanguageChoice
import com.eazyverse.testtrack.viewmodel.MovedAccount
import com.eazyverse.testtrack.viewmodel.MovedUi
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.ThemeChoice
import com.eazyverse.testtrack.viewmodel.ThemeMode
import kotlinx.coroutines.launch
import mkit.ui.VersionLine
import java.time.OffsetDateTime
import mkit.ui.SectionHeading as KitHeading

/**
 * The You page: who this account is, what it has done, and every setting (MeSettings.kt), on one page.
 * [signedIn] and [notifications] come from the shell, which may read the session.
 */
@Composable
internal fun MeScreen(
    signedIn: Boolean,
    notifications: Boolean,
    onSignOut: () -> Unit,
    onSignIn: () -> Unit = {},
    onHowTo: () -> Unit = {},
    onAbout: () -> Unit = {},
    onBlocked: () -> Unit = {},
    onChangeAccount: () -> Unit = {},
    onInvites: () -> Unit = {},
    vm: MeViewModel = viewModel(),
    invite: InviteViewModel = viewModel(),
    /** The Crew tab's own model: the profile counts crews, and only the crews know their sizes. */
    crews: CrewViewModel = viewModel(),
) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val membership = rememberMembership()
    val move = rememberGroupMove()
    // On the group people are moving to, also before the switch: the row is about that one then.
    val onTarget = move.target?.let(membership::isOn) == true
    val notify = rememberTurnOnNotifications()
    val signedOut = !signedIn || vm.signedOut
    var editing by rememberSaveable { mutableStateOf(false) }
    var signingOut by rememberSaveable { mutableStateOf(false) }
    var language by remember { mutableStateOf(LanguageChoice.setting(context)) }
    var pickingLanguage by rememberSaveable { mutableStateOf(false) }
    // The phone's own settings can choose it too, while the app is behind them.
    WhileShown(onShow = { language = LanguageChoice.setting(context) }, onHide = {})
    // Changed back is another profile: its address, and nothing left to change back.
    val changedBack = MovedAccount.ui is MovedUi.ChangedBack
    LaunchedEffect(changedBack) { vm.load(context) }
    LaunchedEffect(signedOut) { if (!signedOut) invite.load(context) }
    WhileShown(onShow = { vm.startLive(context) }, onHide = vm::stopLive)
    val filled = vm.profile?.crewsFilled ?: 0
    LaunchedEffect(filled) { if (!signedOut && filledIn(crews.crews).size < filled) crews.load(context) }

    MeBody(
        profile = vm.profile,
        crews = crews.crews,
        offline = vm.offline,
        signedOut = signedOut,
        settings =
            SettingsView(
                mode = ThemeChoice.mode,
                language = language.chosen,
                group = membership.member || onTarget,
                newGroup = membership.memberOfAny && !membership.member && !onTarget,
                moveGroup = move.joinNeeded,
                notifications = notifications,
                invite = invite.row,
                mailable = remember { canMail(context) },
            ),
        actions =
            SettingsActions(
                onMode = { ThemeChoice.choose(context, it) },
                onLanguage = { pickingLanguage = true },
                // On the new group or the current one, it opens the group itself; otherwise the way to join it.
                onGroup = {
                    val target = move.target
                    if (target != null && move.joinNeeded) {
                        membership.startJoin(listOf(target))
                    } else if (onTarget || membership.member) {
                        scope.launch {
                            GroupAddresses.refresh()
                            val page = GroupAddresses.urlOf(target?.takeIf { onTarget } ?: GroupAddresses.current)
                            // No address yet: the sheet asks, and says if it could not.
                            if (page.isEmpty()) membership.startJoin() else links.openUri(page)
                        }
                    } else {
                        membership.startJoin()
                    }
                },
                onNotifications = notify.tap,
                onHowTo = onHowTo,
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
                onChangeAccount = onChangeAccount,
                // The sheet opens by itself, see MovedAccountHost.
                onUndoAccount = MovedAccount::ask,
                onDelete = { links.openUri(DELETE_ACCOUNT) },
                // Asked first: one tap on the last row of the page should not end the session.
                onSignOut = { signingOut = true },
            ),
        update = LocalUpdateOffer.current,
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

    if (pickingLanguage) {
        LanguageSheet(
            language,
            onPick = {
                LanguageChoice.choose(context.findActivity(), it)
                // The page is made again in it, except where the words stay the same.
                language = LanguageChoice.setting(context)
            },
            onDismiss = { pickingLanguage = false },
        )
    }
    if (editing) EditProfile(vm, onClose = { editing = false })
    if (signingOut) {
        Ask(
            title = tr(R.string.you_sign_out_title),
            body = tr(R.string.you_sign_out_body),
            confirm = tr(R.string.you_action_sign_out),
            destructive = true,
            onConfirm = {
                signingOut = false
                onSignOut()
            },
            onDismiss = { signingOut = false },
        )
    }
}

/**
 * The page, drawn. Handed its values, so a signed-out or empty account is testable too.
 *
 * One list in every state: the top is the person and their record, the sign-in ask, or the robot when
 * neither could be loaded, and the settings follow it.
 */
@Composable
internal fun MeBody(
    profile: ApiProfile?,
    offline: Boolean = false,
    signedOut: Boolean = false,
    settings: SettingsView = SettingsView(),
    actions: SettingsActions = SettingsActions(),
    update: UpdateOffer? = null,
    /** Their crews, for what a night asks of them; the ones not here yet count as the older size. */
    crews: List<Crew> = emptyList(),
    onSignIn: () -> Unit = {},
    onRetry: () -> Unit = {},
    /** Under the settings, for the debug section; nothing in a release build. */
    debug: @Composable () -> Unit = {},
) {
    // Until it arrives the settings are already there; only the person and figures shimmer.
    val shown = profile.takeUnless { DebugLooks.holdLoading }
    val unreached = !signedOut && offline && profile == null
    val list = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Past [PageMax] the page keeps its width and stands in the middle; the sides still scroll it.
        val side = maxOf(Gutter, (maxWidth - PageMax) / 2 + Gutter)
        LazyColumn(
            Modifier.fillMaxSize().scrollEdgeFade(list),
            state = list,
            contentPadding =
                PaddingValues(
                    start = side,
                    end = side,
                    // The robot brings its own space over it.
                    top = if (signedOut || unreached) 0.dp else 12.dp,
                    bottom = FootRoom + dockRoom(),
                ),
        ) {
            when {
                // At its own height rather than a share of the screen, which cut the button in half on a
                // short phone; the settings follow straight after.
                signedOut ->
                    item(key = "sign-in") {
                        RobotState(
                            Prop.Lock,
                            tr(R.string.you_signed_out_title),
                            tr(R.string.you_signed_out_body),
                            action = tr(R.string.you_action_sign_in),
                            onAction = onSignIn,
                            fill = false,
                        )
                    }
                // The robot, like every other tab that could not load.
                unreached -> item(key = "offline") { RobotOffline(tr(R.string.you_record_failed), onRetry = onRetry, fill = false) }
                else -> {
                    item(key = "who") { LoadSwap(shown == null) { if (it) WhoLoading() else shown?.let { p -> Who(p, actions.onEdit) } } }
                    val undoUntil = onPhoneMillis(shown?.accountUndoUntil)
                    val changed = accountChangedAt(shown?.accountUndoUntil, System.currentTimeMillis(), shown?.accountChangedAt)
                    if (undoUntil != null && changed != null) {
                        item(key = "account-changed") {
                            AccountChangedCard(day(changed), { actions.onUndoAccount(undoUntil) }, Modifier.padding(top = 16.dp))
                        }
                    }
                    item(key = "record") {
                        Column {
                            KitHeading(tr(R.string.you_record_heading))
                            LoadSwap(shown == null) { waiting ->
                                if (waiting || shown == null) return@LoadSwap RecordGridLoading()
                                RecordGrid(
                                    points = shown.points,
                                    place = shown.place,
                                    opens = shown.opens,
                                    reviews = shown.reviews,
                                    crewsRunning = shown.crewsRunning,
                                    appsANight = appsANight(shown.crewsFilled, crews),
                                )
                            }
                        }
                    }
                }
            }
            settingsGroups(
                settings,
                actions,
                update,
                signedOut = signedOut,
                canEdit = !unreached,
                canChange = profile?.canChangeAccount == true,
            )
            if (!signedOut) item(key = "debug") { debug() }
            item(key = "version") { VersionLine("v${BuildConfig.VERSION_NAME}") }
        }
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
                    .clickableRole(tr(R.string.you_edit_profile), onEdit)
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
                Icon(Lucide.Pencil, tr(R.string.you_edit_profile), Modifier.size(10.dp), tint = t.onAccent)
            }
        }
        Spacer(Modifier.width(WhoGap))
        Column(Modifier.weight(1f)) {
            Text(
                profile.displayName.ifBlank { profile.email.substringBefore('@') }.isolated(),
                style = TextStyles.ProfileName,
                fontWeight = FontWeight.Bold,
                maxLines = 1, // mkit-ui: data
                overflow = TextOverflow.Ellipsis, // mkit-ui: data
            )
            Text(
                profile.email.isolated(),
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
        tr(R.string.you_member_since, OffsetDateTime.parse(joinedAt).format(dateFormat(R.string.common_date_month_year)))
    }.getOrNull()

/** "Dhaka time", from the account's zone id, which is when its testing nights fall. */
private fun localTime(zone: String): String? =
    zone
        .substringAfterLast('/')
        .replace('_', ' ')
        .takeIf { it.isNotBlank() && zone.contains('/') }
        ?.let { tr(R.string.you_local_time, it) }

/** The space over and under each heading on the You page. */
internal val MeHeadingTop = 22.dp
internal val MeHeadingBottom = 8.dp

/** At the foot of the page: twice the gutter, so the last row does not sit on the dock. */
private val FootRoom = Gutter * 2

/** The page stops getting wider here, so a tablet reads a column and not a stretched list. */
internal val PageMax = 600.dp

private val PreviewProfile =
    ApiProfile(
        id = "u1",
        email = "sam.taylor@example.com",
        displayName = "Sam Taylor",
        timezone = "Asia/Dhaka",
        tix = 150,
        opens = 96,
        reviews = 7,
        points = 131,
        place = 12,
        crewsRunning = 1,
        crewsFilled = 2,
        crewsFinished = 1,
        joinedAt = "2026-09-01T00:00:00+00:00",
    )

@Preview(name = "You, 360dp", widthDp = 360, heightDp = 1700, showBackground = true)
@Composable
private fun MePreview() {
    TestTrackTheme(darkTheme = false) { MeBody(PreviewProfile, settings = SettingsView(group = true, notifications = true)) }
}

@Preview(name = "You, needs you, font 1.5", widthDp = 360, heightDp = 2400, fontScale = 1.5f, showBackground = true)
@Composable
private fun MeLargePreview() {
    TestTrackTheme(darkTheme = false) {
        MeBody(PreviewProfile, settings = SettingsView(newGroup = true), update = UpdateOffer(UpdateOffer.State.AVAILABLE, "2.8.3"))
    }
}

@Preview(name = "You, dark, signed out", widthDp = 360, heightDp = 1200)
@Composable
private fun MeDarkPreview() {
    TestTrackTheme(darkTheme = true) { MeBody(null, signedOut = true, settings = SettingsView(mode = ThemeMode.DARK)) }
}
