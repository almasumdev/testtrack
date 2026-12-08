package com.eazyverse.testtrack.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.composables.icons.lucide.LayoutGrid
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Users
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.findActivity
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.HudViewModel
import com.eazyverse.testtrack.viewmodel.ReviewMoment
import com.eazyverse.testtrack.viewmodel.TabCountsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * The shell pages. Ranks is hidden for now and has no tab (see RanksScreen.kt).
 *
 * Order is deliberate and not alphabetical: the two you open the app for are on the left, the two
 * about you are on the right. The bar puts Add between them; it opens a menu, not a page.
 *
 * Circle is a place; the composables behind it are still named for the feed they draw, because a
 * `CircleCard` sitting in a Compose file next to `CircleShape` would read as a round one. The
 * split is on purpose: the tab names the room, the types name the data in it.
 *
 * Its icon carries weight it would not normally have to. Circle and Groups are near neighbours in
 * meaning, so the speech bubble against the pair of people is doing most of the work of saying
 * which is the whole community and which is your own fourteen.
 */
enum class MainTab(
    val label: String,
    val icon: ImageVector,
) {
    CIRCLE("Circle", Lucide.MessageSquare),
    GROUPS("Crew", Lucide.Users),
    APPS("My apps", Lucide.LayoutGrid),
    PROFILE("You", Lucide.User),
}

/**
 * One screen with five faces, under [com.eazyverse.testtrack.Routes.HOME].
 *
 * Tabs rather than nav destinations on purpose. Everything here is a top level place with no
 * meaningful back stack between them, and putting five of those on the controller means five
 * entries piling up behind whoever taps around before doing anything. The pushed screens still go
 * through the controller, which is what it is good at: a group, an app's dashboard, the submit
 * form, setup.
 */
@Composable
fun MainShell(
    /** An optional update for the header's button; null when Play has none. */
    update: UpdateOffer? = null,
    onReview: (String) -> Unit,
    onSignOut: () -> Unit,
    onCheck: (String) -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenBlocked: () -> Unit = {},
    /** A crew's own page, its chat from the chat mark on its tile, and a private test's page. */
    onOpenCrew: (String) -> Unit = {},
    onOpenChat: (String) -> Unit = {},
    onOpenPrivate: (String) -> Unit = {},
    /** Ask for feedback on this app from My apps. */
    onAskForApp: (String) -> Unit = {},
    /** An app's own page. */
    onOpenApp: (String) -> Unit = {},
    /** Adding an app to My apps. */
    onAddApp: () -> Unit = {},
    /** The seat screen, for the app picked in Take a seat's list. */
    onSeat: (String) -> Unit = {},
    /** Set by a tapped crew notification; cleared once the Crew tab is showing. */
    openCrew: MutableState<Boolean> = remember { mutableStateOf(false) },
    /** Set by the seat screen's Open Circle. */
    openCircle: MutableState<Boolean> = remember { mutableStateOf(false) },
    hudVm: HudViewModel = viewModel(),
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(MainTab.CIRCLE) }

    // My apps, shared by its tab, Crew's seat sheet and Circle's picker: one list, everywhere.
    val apps: AppsViewModel = viewModel()

    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(adding) {
        if (adding && Session.signedIn && !apps.reading) apps.load(context)
    }

    var pickingFeedback by remember { mutableStateOf(false) } // Which app, for Ask for feedback.

    // The seat picker, opened by Crew's Take a seat, on the Crew tab's own model.
    val crews: CrewViewModel = viewModel()
    var seating by remember { mutableStateOf(false) }

    /** Where Back from the profile goes, so it lands where you actually came from. */
    var cameFrom by rememberSaveable { mutableStateOf(MainTab.CIRCLE) }

    /**
     * Whether the sign-in sheet is up.
     *
     * Held here rather than by a screen, because it is asked for from the header, which is above
     * all five of them, and from two of the tabs themselves. One sheet, one place it is opened.
     */
    var asking by remember { mutableStateOf<SignInReason?>(null) }

    /** What to carry on with once the sheet has signed somebody in, when they were on their way somewhere. */
    var afterSignIn by remember { mutableStateOf<(() -> Unit)?>(null) }

    val show: (MainTab) -> Unit = { next ->
        if (next != tab) cameFrom = tab
        tab = next
    }

    LaunchedEffect(openCrew.value, openCircle.value) {
        // Opened from a notification (or sent to Circle): the how-to popup sits this start out.
        if (openCrew.value || openCircle.value) HowToCards.handledThisStart = true
        if (openCrew.value) show(MainTab.GROUPS)
        if (openCircle.value) show(MainTab.CIRCLE)
        openCrew.value = false
        openCircle.value = false
    }

    // Whether notifications are allowed can change in Settings while the app is away.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) Session.refreshNotifications(context)
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val askForFeedback: () -> Unit = {
        val pick = {
            if (!apps.reading) apps.load(context)
            pickingFeedback = true
        }
        if (Session.signedIn) {
            pick()
        } else {
            afterSignIn = pick
            asking =
                SignInReason(
                    title = "Sign in to ask for feedback",
                    why =
                        "You ask for feedback on one of your own apps and pay for " +
                            "it in tix, so you need to sign in first.",
                )
        }
    }

    // Back from a tab returns to the first one rather than closing the app, which is what a bottom
    // bar has taught everybody to expect. Off on the first tab, so Back there still leaves.
    BackHandler(enabled = tab != MainTab.CIRCLE) {
        show(MainTab.CIRCLE)
    }

    // On the first tab Back leaves, so the first press only says so and the second, inside the
    // window, is let through to the system. Leaving on one press closed the app on a thumb that
    // only meant to go back a step.
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = tab == MainTab.CIRCLE && !leaving) { leaving = true }
    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        Snacks.show(Snack("Press back again to leave TestTrack.", key = LEAVE_KEY, millis = LEAVE_WINDOW_MS))
        try {
            delay(LEAVE_WINDOW_MS)
            leaving = false
        } finally {
            Snacks.dismiss(LEAVE_KEY)
        }
    }

    // Read again on every arrival at the shell, and on every return to it. Tix move while somebody
    // is inside another app being tested, so coming back to a stale balance would be the screen
    // telling them their last ten seconds did not count.
    LaunchedEffect(tab, hudVm.signedOut) { hudVm.load(context) }
    // The bar's numbers: asked on every tab change and every return, and with the account's news.
    val counts: TabCountsViewModel = viewModel()
    LaunchedEffect(tab, hudVm.signedOut) { counts.refresh() }
    WhileShown(onShow = counts::start, onHide = counts::stop)
    // Every crew's channel stays joined on every tab, so a crew's news reaches the bar and the
    // tab being looked at, not only the Crew tab. The names come from the Crew model, which holds
    // the list the Crew tab last read.
    val crewChannels = crews.channelSet
    LaunchedEffect(crewChannels) { counts.watchCrews(crewChannels) }
    var ratingAsk by remember { mutableStateOf(DebugLooks.showRatingAsk) }
    if (ratingAsk) RatingAsk(onClose = { ratingAsk = false })

    // The how-to popup (HowToWelcome.kt). Circle reports when its list has answered and whether this
    // account has something of its own in it; the popup waits for the first and is retired by the
    // second. The rest are the other things that can be up, which it never opens over.
    var welcome by remember { mutableStateOf(false) }
    var feedAnswered by remember { mutableStateOf(false) }
    var feedInvolved by remember { mutableStateOf(false) }
    var feedNotifyOffer by remember { mutableStateOf(false) }
    var restartAsking by remember { mutableStateOf(false) }
    // A crew seat on the account: the header's open crew, or any crew this account has a seat in.
    val seated = hudVm.openCrew != null || crews.crews.any { it.mine != null }
    LaunchedEffect(feedAnswered, feedInvolved, seated) {
        if (feedAnswered && !DebugLooks.showHowToWelcome) HowToCards.retirePopup(context, System.currentTimeMillis(), feedInvolved, seated)
    }
    LaunchedEffect(feedAnswered) {
        if (!feedAnswered || HowToCards.handledThisStart) return@LaunchedEffect
        delay(600)
        // Everything read again after the pause, because the screen has had time to put something up.
        if (!feedAnswered || HowToCards.handledThisStart) return@LaunchedEffect
        // Decided for this start from here, shown or not: it is never tried again until the next one.
        HowToCards.handledThisStart = true
        // Debug preview: skips the new-user retire checks (involved, seated, 21 days) so any account
        // sees it, but still honours the viewer's own choices: "Don't show again" and the 3-day snooze.
        val preview = DebugLooks.showHowToWelcome
        val now = System.currentTimeMillis()
        val somethingUp =
            ratingAsk || asking != null || restartAsking || adding || seating || pickingFeedback || feedNotifyOffer
        if (!preview && HowToCards.retirePopup(context, now, feedInvolved, seated)) return@LaunchedEffect
        if (somethingUp || !HowToCards.popupDue(context, now)) return@LaunchedEffect
        if (!preview) HowToCards.markFirstSeen(context, now)
        welcome = true
    }
    if (welcome) HowToWelcome(onClose = { welcome = false })

    // A value moment earned an ask: a beat for the screen to settle,
    // then Play's own card, and only if Play has none to show, the app's own dialog.
    // Collected rather than keyed on: asking clears the flag, and a key change would cancel the very
    // ask that cleared it.
    val activity = context.findActivity()
    LaunchedEffect(activity) {
        ReviewMoment.askDue.collect { due ->
            if (!due) return@collect
            delay(1_500)
            // Held while the how-to popup is up, and asked as soon as it is closed.
            snapshotFlow { welcome }.first { !it }
            if (!ReviewMoment.askWithCard(activity)) ratingAsk = true
        }
    }
    // And while the app is in front, whenever the server says the balance or the exp moved.
    WhileShown(onShow = { hudVm.startLive(context) }, onHide = hudVm::stopLive)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        // The first resume after the shell appears is the one the effects above already answered
        // for the arrival: asking again would read /me and /me/actions twice on a cold start.
        var arrived = true
        val watcher =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    if (arrived) {
                        arrived = false
                    } else {
                        hudVm.load(context)
                        counts.refresh()
                    }
                }
            }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher) }
    }

    val density = LocalDensity.current
    var dockHeight by remember { mutableStateOf(0.dp) }
    // The update's offer for the header and the You page, and the restart dialog behind both.
    ProvideUpdateOffer(update, onAsking = { restartAsking = it }) {
        Backdrop {
            Scaffold(
                // The status bar and the sides only. The bottom is left to the dock, which lifts itself
                // over the navigation bar, so the page can run under both.
                modifier =
                    Modifier.windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
                // Clear, so the exchange-pattern ground under the whole shell shows through; see [Backdrop].
                containerColor = Color.Transparent,
                // Above all five tabs rather than inside any of them, because it belongs to the account
                // and not to a screen. The two tabbed screens keep their own controls and now sit under
                // this rather than beside it.
                topBar = {
                    TopHud(
                        signedIn = !hudVm.signedOut,
                        level = hudVm.level,
                        intoLevel = hudVm.intoLevel,
                        forNext = hudVm.forNext,
                        tix = hudVm.tix,
                        openCrew = hudVm.openCrew,
                        openTaken = hudVm.openTaken,
                        openSeats = hudVm.openSeats,
                        onSignIn = { asking = StartReason },
                        onOpenYou = { show(MainTab.PROFILE) },
                        update = LocalUpdateOffer.current,
                    )
                },
                // No bottom bar slot: the dock floats over the page below, and the page runs to the
                // bottom edge under it and under the system bar. Lists make room with [dockRoom].
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(top = padding.calculateTopPadding()),
                ) {
                    CompositionLocalProvider(LocalDockRoom provides dockHeight) {
                        // Fade through rather than cut or cross-fade: the old page goes first, then the new
                        // one comes in, so two pages' tabs and headings never sit on top of each other.
                        AnimatedContent(
                            tab,
                            transitionSpec = fadeThrough(),
                            label = "page",
                        ) { page ->
                            // Drawn again when the account changes, so a tab signed in to from its
                            // own sheet reads itself again instead of still offering Sign in.
                            key(Session.signedIn) {
                                when (page) {
                                    MainTab.CIRCLE ->
                                        FeedScreen(
                                            onReview = onReview,
                                            onCheck = onCheck,
                                            onLoaded = { answered, involved ->
                                                feedAnswered = answered
                                                feedInvolved = involved
                                            },
                                            onNotifyOffer = { feedNotifyOffer = it },
                                            // Which app, from My apps. Signed out, sign in first and then
                                            // the same: a request is always for an app on My apps, which
                                            // always has its icon.
                                            onAsk = askForFeedback,
                                            onSignInToReview = {
                                                asking =
                                                    SignInReason(
                                                        title = "Sign in to review apps",
                                                        why =
                                                            "Each review you finish pays you tix, kept on your account. " +
                                                                "You can browse Circle without signing in.",
                                                    )
                                            },
                                            onSignIn = {
                                                asking =
                                                    SignInReason(
                                                        title = "Sign in to see what is waiting",
                                                        why =
                                                            "Here you see reviews of your apps and cases you are asked " +
                                                                "to decide. You can browse the rest of Circle " +
                                                                "without signing in.",
                                                    )
                                            },
                                        )

                                    MainTab.GROUPS -> {
                                        // The Open tab's join steps ask whether there is a closed app, so My apps is read here too.
                                        LaunchedEffect(Unit) { apps.load(context) }
                                        CrewScreen(
                                            vm = crews,
                                            onOpenCrew = onOpenCrew,
                                            onOpenChat = onOpenChat,
                                            onOpenPrivate = onOpenPrivate,
                                            myApps = apps.apps.takeIf { it.isNotEmpty() || !apps.loading },
                                            onAddApp = onAddApp,
                                            onOpenCircle = { show(MainTab.CIRCLE) },
                                            // Signed in and on the testers group already: which app goes in.
                                            onAddToCrew = {
                                                apps.load(context)
                                                seating = true
                                            },
                                            onSignIn = {
                                                asking =
                                                    SignInReason(
                                                        title = "Sign in to join a crew",
                                                        why =
                                                            "A seat, the apps to open each night and the crews you " +
                                                                "have finished all belong to your account. You can " +
                                                                "look at the Open tab without signing in.",
                                                    )
                                            },
                                        )
                                    }
                                    MainTab.APPS ->
                                        AppsScreen(
                                            onOpenApp = onOpenApp,
                                            onAddApp = onAddApp,
                                            vm = apps,
                                            onSignIn = {
                                                asking =
                                                    SignInReason(
                                                        title = "Sign in to see your apps",
                                                        why =
                                                            "Here you see the apps you have added and how their tests " +
                                                                "are going. You can browse the rest of TestTrack " +
                                                                "without signing in.",
                                                    )
                                            },
                                        )

                                    MainTab.PROFILE ->
                                        MeScreen(
                                            onSignOut = onSignOut,
                                            notifications = Session.notificationsGranted,
                                            onAbout = onOpenAbout,
                                            onBlocked = onOpenBlocked,
                                            onSignIn = {
                                                asking =
                                                    SignInReason(
                                                        title = "Sign in to see your record",
                                                        why =
                                                            "Here you see your level, your tix and what you have done. " +
                                                                "You can browse the rest of TestTrack without " +
                                                                "signing in.",
                                                    )
                                            },
                                        )
                                }
                            }
                        }
                    }
                }
            }

            MainAddMenu(
                visible = adding,
                bottom = dockHeight,
                onAddApp = {
                    if (Session.signedIn) {
                        onAddApp()
                    } else {
                        afterSignIn = onAddApp
                        asking =
                            SignInReason(
                                title = "Sign in to add an app",
                                why = "The apps you add belong to your account, so you need to sign in first.",
                            )
                    }
                },
                onAsk = askForFeedback,
                onTakeSeat = {
                    crews.showTab(CrewPhase.OPEN)
                    show(MainTab.GROUPS)
                },
                onDismiss = { adding = false },
            )
            MainBar(
                tab,
                { next ->
                    adding = false
                    show(next)
                },
                Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { dockHeight = with(density) { it.height.toDp() } - DockTop }
                    .snackFloor(),
                onAdd = { adding = !adding },
                addExpanded = adding,
                counts =
                    counts.actions?.let {
                        mapOf(MainTab.CIRCLE to it.circle, MainTab.GROUPS to it.crew, MainTab.APPS to it.apps)
                    } ?: emptyMap(),
                dots = if (counts.crewChat > 0) setOf(MainTab.GROUPS) else emptySet(),
            )
        }
    }

    if (pickingFeedback) {
        AppPickerSheet(
            apps = apps.apps,
            loading = apps.loading,
            onPick = { app -> onAskForApp(app.id) },
            onAdd = onAddApp,
            onDismiss = { pickingFeedback = false },
        )
    }
    if (seating) {
        CrewSeatSheet(
            crews = crews,
            apps = apps,
            onPick = onSeat,
            onAddApp = onAddApp,
            onDismiss = { seating = false },
        )
    }

    asking?.let { reason ->
        SignInSheet(
            reason = reason,
            onDismiss = {
                asking = null
                afterSignIn = null
            },
            onSignedIn = {
                asking = null
                afterSignIn?.invoke()
                afterSignIn = null
                // Everything on screen was drawn for somebody without a name. The header is the
                // one that would otherwise sit there telling them to sign in after they have.
                hudVm.load(context)
            },
        )
    }
}

/** How long a second Back still leaves, after the first one on the first tab said it would. */
private const val LEAVE_WINDOW_MS = 2_000L
private const val LEAVE_KEY = "leave"
