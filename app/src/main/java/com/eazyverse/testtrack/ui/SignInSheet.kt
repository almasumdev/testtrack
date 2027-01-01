package com.eazyverse.testtrack.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.UserPlus
import com.composables.icons.lucide.UserX
import com.composables.icons.lucide.WifiOff
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.AuthViewModel
import com.eazyverse.testtrack.viewmodel.MovedUi
import com.eazyverse.testtrack.viewmodel.SignInUi
import kotlinx.coroutines.delay
import mkit.ui.KitSwap

/**
 * Why the sheet came up, in the words of whatever brought it.
 *
 * Carried in rather than written on the sheet, because the honest answer differs: from the header
 * nothing was refused and somebody is simply starting, and from a tab a screen has just declined
 * to show them their own things. A sheet that says the same sentence either way is answering a
 * question it was not asked.
 */
data class SignInReason(
    val title: String,
    val why: String,
)

/** From the header, where nobody was turned away and nothing is being withheld. */
val StartReason: SignInReason
    get() =
        SignInReason(
            title = tr(R.string.sys_signin_start_title),
            why = tr(R.string.sys_signin_start_why),
        )

/**
 * Signing in, over whatever asked for it.
 *
 * There used to be a screen for this, and it was the first thing anybody saw: a logo, a three
 * point pitch and a button, shown before they had been shown a single thing the app does. It is a
 * sheet now, over the content that prompted it, from the header or from a tab that cannot answer
 * without a name. Nobody is sent anywhere, and dismissing puts them back exactly where they were.
 *
 * Drawn in the one [PickerSheet] frame. The sheet answers in its own title: what happened is the
 * first thing read after Google closes, so the title and its leading mark or tile follow the state
 * rather than staying on the reason. It ends one of two ways and never both: [onDismiss] when
 * somebody puts it away, [onSignedIn] when it closes itself after showing the account.
 *
 * While Google is being waited on it cannot be put away at all. Closing it then would leave a
 * sign-in running behind nothing, and the answer arriving into a sheet that is gone.
 */
@Composable
fun SignInSheet(
    reason: SignInReason,
    onDismiss: () -> Unit,
    onSignedIn: () -> Unit,
    vm: AuthViewModel = viewModel(),
) {
    DisposableEffect(vm) {
        SignInPlace.open++
        onDispose {
            SignInPlace.open--
            vm.resetResult()
        }
    }
    val context = LocalContext.current
    val activity = context.findActivity()
    val askLock = rememberPhoneLock { vm.lockAnswered(activity, it) }
    // Set just before the sheet closes itself, so the frame's close ends in onSignedIn rather than
    // onDismiss, which would forget whatever was waiting on the sign in.
    var done by remember { mutableStateOf(false) }
    // Debug preview only: the card a new member sees after signing in from an invite.
    val ui =
        if (DebugLooks.showInvitePreview) {
            SignInUi.SignedIn("sample@example.com", "Sample Dev", null, starterUsed = false, invitedTix = 100)
        } else {
            vm.ui
        }
    // The account signed in with was changed to another one. Any other state of a sign-in comes first.
    val moved = vm.moved.takeIf { ui == SignInUi.Idle }

    val buttons: @Composable (close: (() -> Unit) -> Unit) -> Unit = { close ->
        SignInSheetActions(
            ui = ui,
            // Still about a changed account: the next one picked must not be that one again.
            onPress = { vm.again(activity) },
            onAddAccount = { addGoogleAccount(context) },
            onClose = { close {} },
            onOk = {
                done = true
                close {}
            },
            moved = moved,
            movedActions =
                MovedActions(
                    onChangeBack = { vm.changeBack(activity, askLock) },
                    onAddAccount = { addGoogleAccount(context) },
                    onAnother = { vm.useAnotherAccount(activity) },
                    onSignInWith = { vm.signInWith(activity, it) },
                    onSupport = { writeAboutAccount(context, vm.address) },
                    onOk = { close {} },
                ),
        )
    }
    PickerSheet(
        title = if (moved == null) signInTitle(reason, ui) else movedTitle(moved),
        onDismiss = {
            // Changed back is signed in, however the sheet is put away.
            val back = moved is MovedUi.ChangedBack
            if (vm.moved != null) vm.dismissMoved()
            if (done || back) onSignedIn() else onDismiss()
        },
        leading = { if (moved == null) SignInLead(ui) else MovedLead(moved) },
        titleLiveRegion = true,
        dismissible = ui !is SignInUi.Working && (moved as? MovedUi.CanChangeBack)?.busy != true,
        footer = buttons.takeIf { moved != null || ui.asks },
    ) { close ->
        // Long enough to read which of three accounts was picked, short enough that nobody is
        // waiting on it. The sheet leaves on its own; there is nothing here to press once it has
        // worked. Hidden first, then removed, which is what close does: a sheet taken out while
        // still open vanishes on one frame.
        // Not when there is something to read first: then it waits for OK.
        LaunchedEffect(ui) {
            if (ui is SignInUi.SignedIn && !ui.starterUsed && ui.invitedTix == 0) {
                delay(1_100)
                done = true
                close {}
            }
        }
        SignInSheetBody(reason, ui, moved)
    }
}

/** How many sign-in sheets are up, so [MovedAccountHost] never opens a second one. */
internal object SignInPlace {
    var open by mutableIntStateOf(0)
}

/**
 * Opens the phone's own add account screen, for Google accounts only.
 *
 * Nothing starts signing in when the person comes back: they tap Try again, which is the one thing
 * beside it that says so.
 */
internal fun addGoogleAccount(context: Context) {
    val intent =
        Intent(Settings.ACTION_ADD_ACCOUNT)
            .putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // A phone with no add account screen has nothing to offer here.
    }
}

/** The sheet's title for a state. Only the first one is the caller's own words. */
internal fun signInTitle(
    reason: SignInReason,
    ui: SignInUi,
): String =
    when (ui) {
        SignInUi.Idle -> reason.title
        SignInUi.Working -> tr(R.string.sys_signin_working_title)
        SignInUi.Cancelled -> tr(R.string.sys_signin_cancelled_title)
        SignInUi.Offline -> tr(R.string.sys_signin_offline_title)
        SignInUi.NoAccount -> tr(R.string.sys_signin_no_account_title)
        is SignInUi.Failed -> tr(R.string.sys_signin_failed_title)
        is SignInUi.SignedIn -> tr(R.string.sys_signin_done_title)
    }

/**
 * What sits before the title. The TestTrack mark while nothing is wrong, a toned tile when
 * something is, so a tile only ever appears for a reason.
 */
@Composable
internal fun SignInLead(ui: SignInUi) {
    when (ui) {
        SignInUi.Idle, SignInUi.Working, SignInUi.Cancelled -> {
            // As tall as the title's line, and scales with the font size.
            val markSize = with(LocalDensity.current) { PickerTitleLineHeight.toDp() }
            Image(painterResource(R.drawable.testtrack_mark), null, Modifier.size(markSize))
        }

        SignInUi.Offline -> IconTile(Lucide.WifiOff, tone = Tone.WARN)

        SignInUi.NoAccount -> IconTile(Lucide.UserX, tone = Tone.WARN)

        is SignInUi.Failed -> IconTile(Lucide.CircleAlert, danger = true)

        is SignInUi.SignedIn -> IconTile(Lucide.Check, tone = Tone.OK)
    }
}

/** Whether there is anything to press. Without it the sheet waits, or goes by itself. */
internal val SignInUi.asks: Boolean
    get() =
        when (this) {
            SignInUi.Working -> false
            is SignInUi.SignedIn -> starterUsed || invitedTix > 0
            else -> true
        }

/**
 * The sheet's contents, given its state rather than holding it. The title is the frame's, from
 * [signInTitle], and the buttons are its foot, [SignInSheetActions].
 *
 * The same shape the rest of the screens here take, and for the same reason: everything this draws
 * can be put in front of a test this way, including the half that only exists after a real Google
 * account has said yes, which is the half no emulator can reach.
 */
@Composable
internal fun SignInSheetBody(
    reason: SignInReason,
    ui: SignInUi = SignInUi.Idle,
    /** Shown in place of [ui]: the account was changed to another one. */
    moved: MovedUi? = null,
) {
    /*
     * Crossed over rather than swapped.
     *
     * The states of this sheet are different heights and different shapes, and it was cutting
     * from one to the next on the frame the answer arrived: the form vanished, the panel
     * appeared, and the sheet jumped to its new height under both of them. The one moment in
     * this flow worth feeling was the only one with nothing in it.
     *
     * The outgoing goes first and faster, so the two are never both solid on top of each
     * other, and the incoming lifts a little as it arrives. SizeTransform is what carries
     * the sheet between heights instead of snapping.
     *
     * Keyed on the kind of state, not the state: two failures with different sentences are
     * the same panel and should not play the transition over again.
     */
    AnimatedContent(
        targetState = ui to moved,
        contentKey = { (state, about) -> (about ?: state)::class },
        transitionSpec = {
            (
                fadeIn(tween(durationMillis = 240, delayMillis = 70)) +
                    slideInVertically(
                        tween(durationMillis = 300, delayMillis = 110),
                    ) { it / 5 }
            ).togetherWith(fadeOut(tween(durationMillis = 150)))
                .using(SizeTransform(clip = false))
        },
        label = "signin",
    ) { (state, about) ->
        // Its own Column: AnimatedContent lays its content out in a Box, so siblings emitted
        // directly would be drawn over one another rather than under.
        Column(Modifier.fillMaxWidth()) {
            if (about != null) {
                MovedBody(about)
                return@Column
            }
            when (state) {
                SignInUi.Idle -> {
                    Why(reason.why)
                    QuietNote(tr(R.string.sys_signin_testers_note), Modifier.padding(top = 12.dp), center = false)
                }

                SignInUi.Working -> {
                    Why(tr(R.string.sys_signin_working_why))
                    Actions { AccountSkeleton() }
                    Spacer(Modifier.height(SheetEnd))
                }

                SignInUi.Cancelled -> Why(tr(R.string.sys_signin_cancelled_why))

                SignInUi.Offline -> Why(tr(R.string.sys_signin_offline_why))

                SignInUi.NoAccount -> Why(tr(R.string.sys_signin_no_account_why))

                is SignInUi.Failed -> Why(state.body ?: DEFAULT_FAILURE)

                is SignInUi.SignedIn -> {
                    SignedIn(state)
                    if (!state.asks) Spacer(Modifier.height(SheetEnd))
                }
            }
        }
    }
}

/** The room under the last of the sheet when it has no buttons. */
private val SheetEnd = 20.dp

/** What can be pressed in a state, which stays in sight while the rest scrolls on a small phone with big text. */
@Composable
internal fun SignInSheetActions(
    ui: SignInUi = SignInUi.Idle,
    onPress: () -> Unit = {},
    onAddAccount: () -> Unit = {},
    onClose: () -> Unit = {},
    onOk: () -> Unit = {},
    /** As in [SignInSheetBody]. */
    moved: MovedUi? = null,
    movedActions: MovedActions = MovedActions(),
) {
    KitSwap(ui to moved, Modifier.fillMaxWidth(), contentKey = { (state, about) -> (about ?: state)::class }) { (state, about) ->
        Column {
            if (about != null) {
                MovedButtons(about, movedActions)
                return@Column
            }
            when (state) {
                SignInUi.Idle, SignInUi.Offline, is SignInUi.Failed ->
                    GoogleButton(tr(R.string.sys_continue_google), onClick = onPress)

                SignInUi.Cancelled -> {
                    GoogleButton(tr(R.string.sys_continue_google), onClick = onPress)
                    InlineAction(
                        tr(R.string.sys_signin_keep_looking),
                        Modifier.padding(top = 6.dp),
                        fullWidth = true,
                        onClick = onClose,
                    )
                }

                SignInUi.NoAccount -> {
                    Primary(
                        tr(R.string.sys_signin_add_account),
                        mark = rememberVectorPainter(Lucide.UserPlus),
                        onClick = onAddAccount,
                    )
                    InlineAction(
                        tr(R.string.common_try_again),
                        Modifier.padding(top = 6.dp),
                        fullWidth = true,
                        onClick = onPress,
                    )
                }

                is SignInUi.SignedIn -> if (state.asks) Primary(tr(R.string.sys_ok), onClick = onOk)

                SignInUi.Working -> Unit
            }
        }
    }
}

/**
 * Google's own mark, from Google's own outline.
 *
 * It was four arcs and a crossbar drawn here by hand, which was close enough to recognise and not
 * close enough to be right: the proportions were ours rather than theirs. A drawable is also the
 * one place it can be fixed for every button that uses it.
 *
 * Untinted on purpose. The four colours are the mark; painting it in one of ours would make it a
 * different logo.
 */
@Composable
fun GoogleMark(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_google),
        contentDescription = null,
        modifier = modifier,
    )
}
