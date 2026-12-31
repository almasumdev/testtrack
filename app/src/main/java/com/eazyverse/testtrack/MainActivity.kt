package com.eazyverse.testtrack

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import com.eazyverse.testtrack.data.AppLanguage
import com.eazyverse.testtrack.data.AppUpdateService
import com.eazyverse.testtrack.data.AuthRepo
import com.eazyverse.testtrack.data.EmulatorGate
import com.eazyverse.testtrack.data.FeedbackWatch
import com.eazyverse.testtrack.data.HoldCheck
import com.eazyverse.testtrack.data.InstallInvite
import com.eazyverse.testtrack.data.OldDriveGrant
import com.eazyverse.testtrack.data.PushRepo
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.data.UpdateTier
import com.eazyverse.testtrack.data.VisitPictures
import com.eazyverse.testtrack.domain.LaunchDestination
import com.eazyverse.testtrack.domain.launchDestination
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.AccountGone
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.GroupRefusal
import com.eazyverse.testtrack.ui.*
import com.eazyverse.testtrack.ui.GroupSheet
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.CrewFeedbackUploads
import com.eazyverse.testtrack.viewmodel.CrewPicturesViewModel
import com.eazyverse.testtrack.viewmodel.GroupMoveViewModel
import com.eazyverse.testtrack.viewmodel.MembershipViewModel
import com.eazyverse.testtrack.viewmodel.ThemeChoice
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class MainActivity : ComponentActivity() {
    /** Set when a notification was tapped, until the shell has switched to its tab. */
    private val tapped = TappedNote()

    /** Set when a chat notification was tapped, to the crew it is about, until its chat is open. */
    private val openChat = mutableStateOf<String?>(null)

    /** The new testers group dialog, told when the app comes and goes so it knows an open from a return. */
    private val groupMove: GroupMoveViewModel by viewModels()

    /**
     * Play hands back an IntentSender rather than an Intent, so the update flow needs its own
     * contract. Registered on the activity rather than in a composable because the blocked gate sits
     * over every screen. A decline is passed on so the next tap still works; the gate stays up with
     * its button until the update is in.
     */
    private val updateLauncher =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
            AppUpdateService.onUpdateFlowResult(it.resultCode)
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        // Before Android 13 a chosen language is put on here. From 13 the system has done it.
        AppLanguage.applyTo(this, newBase)
        AppLanguage.install(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.finishIconAnimation(this, this)
        // Both system bars fully clear, with no scrim Android would otherwise lay under the
        // navigation bar: the page and the floating dock run to the bottom edge behind it.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        Session.init(this)
        TesterGroups.init(this)
        // Older builds kept pictures in the account's Google Drive. That access is given up, once.
        OldDriveGrant.revokeOnce(this)
        // An account the team deleted is signed out on its first refusal: Google and local state
        // here, the tokens and the socket in the network layer. See [AccountGone].
        AccountGone.onGone = {
            // Read before the sign-out forgets who it was: only this account's waiting pictures go.
            val deleted = Session.emailOn(this)
            AuthRepo.signOut()
            Session.signOut()
            CrewFeedbackUploads.clear()
            VisitPictures.forget(this, deleted)
        }
        // The last update decision proven online, until Play answers in onStart. Here rather than in
        // App because it reads Session, which is only loaded now.
        AppUpdateService.applyCachedDecision()
        // A rotation or restore must not go back to the tab a note asked for before.
        if (savedInstanceState == null) tapped.read(intent) else tapped.restore(savedInstanceState)
        // Debug builds only: `--es debug_invite ABCD2345` stands in for an install from that invite.
        val debugInvite = if (BuildConfig.DEBUG && savedInstanceState == null) intent?.getStringExtra("debug_invite") else null
        if (debugInvite != null) InstallInvite.debugSet(this, debugInvite)
        // Only on a fresh start: a rotation, a restore or Recents must not reopen the chat tapped before.
        if (savedInstanceState == null) openChat.value = intent?.takeUnless { it.fromRecents }?.getStringExtra(EXTRA_OPEN_CHAT)
        intent?.removeExtra(EXTRA_OPEN_CHAT)
        setContent {
            // The theme chosen on the You page, or the phone's own. See [ThemeChoice].
            TestTrackTheme(darkTheme = ThemeChoice.isDark(isSystemInDarkTheme())) {
                Surface(Modifier.fillMaxSize(), color = Tt.colors.bg) {
                    // Edge-to-edge is mandatory from Android 15. Every pushed screen takes the safe
                    // drawing inset through [Inset] (status bar, cutout, nav bar and keyboard); the
                    // tab shell takes only the top one, because its ground and its floating dock run
                    // to the bottom edge under the system bar.
                    Box(Modifier.fillMaxSize().exchangeBackground()) {
                        // Before anything else is composed: an emulator gets no app and no server.
                        val emulator by EmulatorGate.blocked.collectAsState()
                        LaunchedEffect(Unit) { EmulatorGate.keepChecking(this@MainActivity) }
                        if (emulator) {
                            EmulatorBlockScreen(EmulatorGate.signs)
                            return@Box
                        }
                        if (Config.isConfigured) {
                            AppNav(
                                tapped,
                                updateOffer(updateLauncher, ::openPlayStoreListing),
                                openChat,
                            )
                        } else {
                            Inset { NotConfigured() }
                        }
                        // Every page's snacks, over the whole nav host. See [Snacks].
                        SnackHost()

                        // The testers group is checked quietly, on launch and after signing in,
                        // with no dialog. Whatever needs it asks at the point of use. See
                        // [MembershipViewModel].
                        val membership: MembershipViewModel = viewModel()
                        var wasSignedIn by remember { mutableStateOf(Session.signedIn) }
                        LaunchedEffect(Session.signedIn) {
                            // Feedback news while the app is closed. See [FeedbackWatch].
                            if (Session.signedIn) FeedbackWatch.schedule(this@MainActivity)
                            // Pictures left waiting by this account, such as from before a sign-out, go now.
                            if (Session.signedIn) VisitPictures.resume(this@MainActivity)
                            // Where our server can reach this phone. See [PushRepo.toServer].
                            if (Session.signedIn) PushRepo.toServer(applicationContext)
                            if (Session.signedIn) membership.quietly() else membership.signedOut()
                            // Signed out: stop, and forget what was seen, or the next account on
                            // this phone is told about everything it has that the last one had not.
                            if (!Session.signedIn && wasSignedIn) {
                                FeedbackWatch.cancel(this@MainActivity)
                                HoldCheck.cancelAll(this@MainActivity)
                            }
                            wasSignedIn = Session.signedIn
                        }
                        // The groups and their addresses, at launch. Signed in too: an older server
                        // only names its address to an account.
                        LaunchedEffect(Session.signedIn) { TesterGroups.refresh() }
                        // A refusal that names a group the account is not on: ask about that one.
                        LaunchedEffect(Unit) {
                            GroupRefusal.heard.collect {
                                TesterGroups.learn(it.group, it.address)
                                membership.refused(it.group)
                            }
                        }
                        GroupSheet(membership)

                        // Said once, after the account was signed out. The title says what
                        // happened, so the body is only what to do about it.
                        val gone by AccountGone.notice.collectAsState()
                        if (gone != null) {
                            Ask(
                                title = tr(R.string.sys_account_deleted_title),
                                icon = Lucide.TriangleAlert,
                                tone = Tone.WARN,
                                body = tr(R.string.sys_account_deleted_body),
                                confirm = tr(R.string.sys_ok),
                                dismiss = null,
                                onConfirm = AccountGone::seen,
                                onDismiss = AccountGone::seen,
                            )
                        }

                        // Once per install: stop hearing from the old version's push. On its own, so
                        // a slow first Firestore connection never holds up anything above.
                        LaunchedEffect(Session.signedIn) { PushRepo.leaveOldSystem(this@MainActivity, AuthRepo.uid) }

                        /*
                         * Over everything, including the nav host.
                         *
                         * A build the server has moved past is not one screen out of date, it is
                         * wrong everywhere, so this cannot be something
                         * a screen opts into. See [UpdateGate] for why the tier is resolved
                         * against Play first: this only ever appears when there is genuinely an
                         * update to be had.
                         */
                        val tier by AppUpdateService.tier.collectAsState()
                        val downloaded by AppUpdateService.isDownloaded.collectAsState()
                        if (tier == UpdateTier.BLOCKED) {
                            // Not inside [Inset]: the gate's ground runs under the status and
                            // navigation bars so nothing of the app shows through them, and the
                            // screen keeps its own content clear of the bars.
                            ForceUpdateScreen(
                                downloaded = downloaded,
                                canDownloadInApp = AppUpdateService.canDownloadInApp,
                                onUpdate = {
                                    if (!AppUpdateService.startFlexibleUpdate(updateLauncher)) openPlayStoreListing()
                                },
                                onRestart = { AppUpdateService.completeUpdate() },
                                onOpenStore = { openPlayStoreListing() },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Before super, which saves the view model's state on every Android version.
        groupMove.appStopped()
        super.onSaveInstanceState(outState)
        tapped.save(outState)
    }

    override fun onStart() {
        super.onStart()
        AppUpdateService.registerInstallListener()
        groupMove.appStarted()
        // Every time the app comes forward, because the answer changes without us: a rollout
        // reaches this device, an admin raises the floor, a download finishes while we were away.
        lifecycleScope.launch { AppUpdateService.refresh() }
    }

    override fun onStop() {
        super.onStop()
        AppUpdateService.unregisterInstallListener()
        groupMove.appStopped()
    }

    /** Where the update gate and button send somebody Play will not download for in the background. */
    private fun openPlayStoreListing() {
        openPlayListingOf(this, packageName)
    }

    /**
     * A reminder tapped while TestTrack is already running.
     *
     * The launch intent is `singleTop` + `clearTop`, so this arrives here rather than through
     * another `onCreate`, and without it the app would come forward on whatever screen it was left
     * on: ignoring the thing the tester actually tapped.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tapped.read(intent)
        intent.takeUnless { it.fromRecents }?.getStringExtra(EXTRA_OPEN_CHAT)?.let { openChat.value = it }
        intent.removeExtra(EXTRA_OPEN_CHAT)
    }

    companion object {
        /** A chat notification was tapped: open that crew's chat. */
        const val EXTRA_OPEN_CHAT = "openChat"

        /** TestTrack to the front as the launcher would, so Android shows the page as it was rather than the launch splash. */
        fun bringForward(
            context: Context,
            openCrew: Boolean = false,
        ) {
            val intent =
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (openCrew) intent.putExtra(TappedNote.EXTRA_OPEN_CREW, true)
            runCatching { context.startActivity(intent) }
        }
    }
}

/** Compose gives us a Context; the Google authorization APIs need the Activity behind it. */
fun Context.findActivity(): Activity {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    error("no Activity in context chain")
}

@Composable
fun AppNav(
    /** The tab a tapped notification asked for; the seat screen's Open Circle sets it too. */
    tapped: TappedNote = remember { TappedNote() },
    /** An optional update, for the header's button and the You page; null when Play has none. */
    update: UpdateOffer? = null,
    /** The crew whose chat a tapped notification asked for. */
    openChat: MutableState<String?> = remember { mutableStateOf(null) },
) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.applicationContext

    /**
     * Where the app opens, decided once.
     *
     * `remember` is load-bearing, not an optimisation. Session flags are Compose state, so reading
     * them here unwrapped made this recompute on sign-out: the NavHost's `startDestination`
     * changed underneath a navigation that was popping up to it, the back stack came out empty and
     * the app closed instead of landing on sign-in.
     *
     * Session was loaded synchronously in onCreate, so the right screen shows immediately rather
     * than flashing onboarding and then jumping.
     */
    val start =
        remember {
            when (launchDestination(Session.onboardingDone, Session.signedIn, AuthRepo.uid != null)) {
                LaunchDestination.INTRO -> Routes.ONBOARDING
                LaunchDestination.HOME -> Routes.HOME
            }
        }

    // `replace` pops everything above the graph root, so the shell does not survive underneath a
    // signed-out app for Back to land on.
    val signOut: () -> Unit = {
        scope.launch {
            // Before the session goes: the request needs it.
            PushRepo.forgetOnServer(app)
            AuthRepo.signOut()
            Session.signOut()
            CrewFeedbackUploads.clear()
            // The pictures still waiting stay: they are that account's proof, and go when it signs back in.
            // Back to the app rather than out of it: there is something worth looking at signed out,
            // and a sign-in screen would be taking the app away as a punishment.
            nav.replace(Routes.HOME)
        }
    }

    // One restart dialog for the header and the You page, both on home.
    val here by nav.currentBackStackEntryAsState()
    ProvideUpdateOffer(
        update,
        mayAsk = here?.destination?.route == Routes.HOME,
    ) {
        AppPages(nav, start, tapped.crew, tapped.circle, onSignOut = signOut)
    }
    OpenChatOnTap(nav, openChat)
    OpenCircleOnTap(nav, tapped)
    OpenNoteOnTap(nav, tapped)
}

/** Every page, each handed what it needs from [AppNav]. */
@Composable
private fun AppPages(
    nav: NavHostController,
    start: String,
    openCrew: MutableState<Boolean>,
    openCircle: MutableState<Boolean>,
    onSignOut: () -> Unit,
) {
    NavHost(navController = nav, startDestination = start) {
        composable(Routes.ONBOARDING) {
            Inset {
                OnboardingScreen(onDone = {
                    Session.updateOnboardingDone()
                    nav.replace(Routes.HOME)
                })
            }
        }

        composable(Routes.HOME) {
            MainShell(
                onReview = { nav.push(Routes.review(it)) },
                onCheck = { nav.push(Routes.check(it)) },
                onSignOut = onSignOut,
                onOpenAbout = { nav.push(Routes.ABOUT) },
                onOpenBlocked = { nav.push(Routes.BLOCKED) },
                onOpenInvites = { nav.push(Routes.INVITES) },
                onOpenCrew = { nav.push(Routes.crew(it)) },
                onOpenChat = { nav.push(Routes.crewChat(it)) },
                onOpenPrivate = { nav.push(PrivateRoutes.test(it)) },
                onAskForApp = { nav.push(Routes.askFor(it)) },
                onOpenApp = { nav.push(Routes.app(it)) },
                onAddApp = { nav.push(Routes.APP_ADD) },
                onSeat = { nav.push(Routes.crewSeat(it)) },
                openCrew = openCrew,
                openCircle = openCircle,
            )
        }

        composable(Routes.REVIEW, arguments = listOf(navArgument("post") { type = NavType.StringType })) { entry ->
            // The small post snapshot is saved in the back stack, including across process recreation.
            val post = remember(entry) { Json.decodeFromString<ApiPost>(requireNotNull(entry.arguments?.getString("post"))) }
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val feed: FeedViewModel = viewModel(home)
            Inset {
                ReviewScreen(
                    post = post,
                    onClose = { nav.popBackStack() },
                    onFindApp = {
                        feed.show(FeedTab.FEEDBACK)
                        nav.popBackStack()
                    },
                    onOpenReview = { nav.swap(Routes.review(Json.encodeToString(it))) },
                )
            }
        }

        composable(Routes.CHECK, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            // The Circle tab's own view model, borrowed from the home entry underneath: the review
            // is already loaded there, and deciding it there reloads the list this goes back to.
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val feed: FeedViewModel = viewModel(home)
            Inset {
                CheckScreen(
                    feed,
                    requireNotNull(entry.arguments?.getString("id")),
                    // Only while this page is the one showing: a second close during its exit
                    // transition would otherwise pop Home from under it.
                    onClose = { if (nav.currentBackStackEntry == entry) nav.popBackStack() },
                    // Stacked on top, not single-top: this page's own route would reuse the entry (same
                    // id, new arguments) and the page would keep showing the request. The check stops
                    // a double tap from stacking the same review twice.
                    onOpen = { reviewId ->
                        if (nav.currentBackStackEntry?.arguments?.getString("id") != reviewId) {
                            nav.navigate(Routes.check(reviewId))
                        }
                    },
                )
            }
        }

        composable(Routes.CREW, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            // The Crew tab's own view model, borrowed from the home entry underneath, as a case
            // borrows Circle's: the crew is already loaded there and opens on the first frame.
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val crews: CrewViewModel = viewModel(home)
            val apps: AppsViewModel = viewModel(home)
            val id = requireNotNull(entry.arguments?.getString("id"))
            Inset {
                CrewPage(
                    crews,
                    id,
                    onBack = { nav.popBackStack() },
                    onSignIn = { nav.popBackStack() },
                    apps = apps,
                    // Put it in again: the seat screen on the same app from My apps when it is there, else the picker.
                    onAddApp = { nav.push(Routes.APP_ADD) },
                    onSeat = { nav.push(Routes.crewSeat(it)) },
                    onMembers = { nav.push(Routes.crewMembers(id)) },
                    onOpenCrew = { nav.push(Routes.crew(it)) },
                    onChat = { nav.push(Routes.crewChat(id)) },
                    onPrivateTesters = { nav.push(PrivateRoutes.testers(it)) },
                    privates = viewModel(home),
                )
            }
        }

        composable(Routes.CREW_MEMBERS, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
            val home = remember(entry) { nav.getBackStackEntry(Routes.HOME) }
            val crews: CrewViewModel = viewModel(home)
            val id = requireNotNull(entry.arguments?.getString("id"))
            val pictures: CrewPicturesViewModel = viewModel()
            Inset { CrewMembersPage(crews, id, onBack = { nav.popBackStack() }, pictures = pictures) }
        }

        appRoutes(nav, openCrew, openCircle)
        chatRoutes(nav)
        privateRoutes(nav)
        oldSettingsRoute(nav)

        composable(Routes.ABOUT) {
            Inset { AboutScreen(onBack = { nav.popBackStack() }) }
        }
    }
}

/** The safe drawing inset, for every screen that is not the tab shell. */
@Composable
internal fun Inset(content: @Composable () -> Unit) {
    Box(Modifier.safeDrawingPadding()) { content() }
}
