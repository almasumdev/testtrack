package com.eazyverse.testtrack.video

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.data.ReviewKeep
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.net.ApiPost
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.InviteInfo
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewLobbyPhase
import com.eazyverse.testtrack.ui.CrewMember
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPage
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRules
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.InvitesBody
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.PickerSheet
import com.eazyverse.testtrack.ui.ReviewBody
import com.eazyverse.testtrack.ui.ReviewViewModel
import com.eazyverse.testtrack.ui.SignInLead
import com.eazyverse.testtrack.ui.SignInSheetBody
import com.eazyverse.testtrack.ui.StartReason
import com.eazyverse.testtrack.ui.VolunteerJoinSheet
import com.eazyverse.testtrack.ui.VolunteerSection
import com.eazyverse.testtrack.ui.invitePreviewPeople
import com.eazyverse.testtrack.ui.signInTitle
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.Tt
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.SignInUi
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
import com.eazyverse.testtrack.viewmodel.inListOrder
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * Pictures of the screens changed on 22 Dec, for a before and after page: the app's own composables
 * with sample data. Written to shots/ in the folder named by the UI_SHOTS_OUT environment variable,
 * and skipped without it. UI_SHOTS_ICONS may name a folder of smaller copies of store/art's icons.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*TodayUiShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = Phone.QUALIFIERS, application = Application::class)
class TodayUiShotsTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")

    private val frame by lazy {
        System.setProperty("videoFrames.out", requireNotNull(out))
        // The app icons from store/art made small: decoding the full ones takes a minute a picture.
        System.getenv("UI_SHOTS_ICONS")?.let { System.setProperty("videoFrames.art", it) }
        Frame(compose, "shots")
    }

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)

    // ------------------------------------------------------------------ the ground

    @Composable
    private fun Themed(
        dark: Boolean,
        content: @Composable () -> Unit,
    ) = TestTrackTheme(darkTheme = dark) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(Modifier.fillMaxSize().exchangeBackground()) { content() }
        }
    }

    private fun icon(name: String) = "https://icons.testtrack.invalid/$name.png"

    // ------------------------------------------------------------------ the crew page

    private val apps =
        listOf(
            Triple("Pocket Recipes", "Sofia Alvarez", "icon_recipes"),
            Triple("Steps Daily", "Kenji Sato", "icon_steps"),
            Triple("Tiny Tasks", "Nadia Karim", "icon_tasks"),
            Triple("Lingo Cards", "Daniel Okafor", "icon_lingo"),
            Triple("Pixel Weather", "Zara Ahmed", "icon_weather"),
            Triple("Habit Garden", "Lucas Moreau", "icon_habit"),
            Triple("Lift Log", "Grace Liu", "icon_lift"),
            Triple("Cherish", "Emma Lindqvist", "circle_actual_app_cherish_people"),
            Triple("EditMe", "Arjun Mehta", "circle_actual_com_arisoftware_editme"),
            Triple("Gaan", "Hana Kim", "circle_actual_com_arisoftware_gaan"),
            Triple("Bluefy", "Tom Becker", "circle_actual_com_eazyverse_bluefy"),
            Triple("Sound Scheduler", "Priya Nair", "circle_actual_com_eazyverse_soundscheduler"),
            Triple("Baka Run", "Rafiul Islam", "circle_actual_com_markuljdev_bakarun"),
            Triple("Astra Match", "Aisha Rahman", "circle_actual_com_shahadat_astramatch"),
        )

    private fun pkg(i: Int) = "com.example.app$i"

    private fun seats(crew: String) =
        apps.mapIndexed { i, (app, owner, art) ->
            CrewSeat(id = "seat-$i", appName = app, owner = owner, packageName = pkg(i), icon = icon(art), crew = crew)
        } +
            CrewSeat(
                id = "seat-mine",
                appName = "Focus Flow",
                owner = "You",
                packageName = "com.example.focusflow",
                icon = icon("icon_focus"),
                crew = crew,
                mine = true,
            )

    private val lobby =
        Crew(
            id = "crew-64",
            name = "Crew 64",
            phase = CrewPhase.LOBBY,
            taken = 15,
            filled = 15,
            seats = seats("Crew 64"),
            startsIn = 9 * 3_600_000L + 20 * 60_000L,
        )

    private val running =
        Crew(
            id = "crew-63",
            name = "Crew 63",
            phase = CrewPhase.RUN,
            taken = 15,
            filled = 15,
            seats = seats("Crew 63"),
            day = 6,
            members =
                apps.mapIndexed { i, (app, owner, _) ->
                    CrewMember(id = "m-$i", name = owner, appName = app, day = 6, openedMineToday = i < 9, openedMineDays = 5)
                } + CrewMember(id = "m-mine", name = "You", appName = "Focus Flow", day = 6, mine = true),
            apps =
                apps.mapIndexed { i, (app, owner, _) ->
                    CrewApp(id = "seat-$i", label = app, packageName = pkg(i), owner = owner, crew = "Crew 63", done = i >= 9)
                },
        )

    /** [crew]'s page with [missing] of its apps, by their place in [apps], not on this phone. */
    private fun crewPage(
        name: String,
        crew: Crew,
        missing: List<Int>,
        dark: Boolean = false,
        open: Boolean = false,
    ) {
        ApiSession.load(compose.activity)
        val vm = CrewViewModel()
        vm.preview(
            listOf(crew),
            tab = crew.phase,
            installed = (apps.indices - missing.toSet()).map(::pkg).toSet() + "com.example.focusflow",
        )
        frame.show { Themed(dark) { Inset { CrewPage(vm = vm, id = crew.id, onBack = {}, onSignIn = {}) } } }
        frame.settle(800)
        if (open) {
            compose.onNode(hasText("Show all 5") and hasClickAction()).performClick()
            frame.settle(1_200)
        }
        if (missing.size > 3) {
            // The card's own padding in from the gutter: where its icons start.
            assertEquals(frame.px(30f), wordsStart(if (open) "Show fewer" else "Show all 5"), 1.5f)
        }
        frame.write(name)
    }

    /** Where the first letter's line box starts, in pixels: the words themselves, not their button. */
    private fun wordsStart(words: String) = compose.onNodeWithText(words, useUnmergedTree = true).screenBounds().left

    /** Two far down the crew's own order, so the picture shows them brought to the top. */
    @Test fun crewLobby2() = crewPage("crew-lobby-2", lobby, listOf(4, 9))

    /** The lobby at twice the text size, with one app here from somewhere other than Play. */
    @Test
    fun crewLobbyLargeText() {
        ApiSession.load(compose.activity)
        val actions =
            CrewActions({}, {}, {}, {}, {}, {}, isInstalled = { it != pkg(4) }, sideloaded = { it == pkg(9) })
        frame.show {
            Themed(false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Inset { CrewLobbyPhase(lobby, actions) }
                }
            }
        }
        frame.settle(800)
        frame.scrollTo(compose.onNodeWithText("2 to install from Play", substring = true))
        frame.write("crew-lobby-large-text")
    }

    @Test
    fun crewRun2() {
        crewPage("crew-run-2", running, listOf(0, 1))
        compose.onNodeWithText("Install 2 to open all").assertIsNotEnabled()
    }

    /** Of those two, one reported and the other installed since: Open all is back. */
    @Test
    fun crewRunUnlocked() {
        val reported = running.copy(apps = running.apps.mapIndexed { i, app -> app.copy(reported = i == 0) })
        crewPage("crew-run-unlocked", reported, listOf(0))
        compose.onNodeWithText("Open all 8").assertIsEnabled()
    }

    @Test fun crewRun5() = crewPage("crew-run-5", running, List(5) { it })

    @Test fun crewRun5Open() = crewPage("crew-run-5-open", running, List(5) { it }, open = true)

    @Test fun crewRun5Dark() = crewPage("crew-run-5-dark", running, List(5) { it }, dark = true)

    // ------------------------------------------------------------------ the volunteer list

    private fun spot(
        number: Int,
        night: Int,
        free: Int,
        state: SpotState,
        first: Int,
    ) = VolunteerSpot(
        crewId = "c$number",
        name = "Crew $number",
        day = night,
        runDays = 14,
        free = free,
        icons = (apps.indices.drop(first) + apps.indices.take(first)).take(13).map { icon(apps[it].third) },
        firstNight = night + 1,
        tix = (14 - night) * CrewRules.VOLUNTEER_NIGHT_TIX,
        state = state,
    )

    /** What the server sends: every running crew, whatever the reader can do with it. */
    private val served =
        listOf(
            spot(55, 3, 0, SpotState.FULL, 0),
            spot(56, 4, 0, SpotState.FULL, 3),
            spot(57, 9, 0, SpotState.VOLUNTEERING, 6),
            spot(58, 6, 2, SpotState.OPEN, 9),
            spot(60, 11, 0, SpotState.MEMBER, 12),
        )

    private val filling =
        Crew(
            id = "crew-65",
            name = "Crew 65",
            phase = CrewPhase.OPEN,
            filling = true,
            taken = 11,
            filled = 11,
            icons = apps.take(11).map { icon(it.third) },
        )

    private val noActions = CrewActions({}, {}, {}, {}, {}, {})

    @Composable
    private fun OpenTab(
        vm: CrewViewModel,
        section: VolunteerSection,
    ) = TabShell(MainTab.GROUPS) {
        CrewOpenTab(vm, noActions, CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true)), section)
    }

    private fun openCrews(): CrewViewModel {
        ApiSession.load(compose.activity)
        return CrewViewModel().apply { preview(emptyList(), open = filling, tab = CrewPhase.OPEN) }
    }

    private fun volunteers(
        name: String,
        section: VolunteerSection,
        dark: Boolean = false,
    ) {
        val vm = openCrews()
        frame.show { Themed(dark) { OpenTab(vm, section) } }
        frame.settle(800)
        // The section at the top of the screen. Where it isn't drawn at all, the end of the list is what is there.
        runCatching { compose.onNode(hasScrollToKeyAction()).performScrollToKey("volunteer-head") }
        frame.settle(800)
        frame.write(name)
    }

    @Test fun volList() = volunteers("vol-list", VolunteerSection(served.inListOrder()))

    @Test fun volListDark() = volunteers("vol-list-dark", VolunteerSection(served.inListOrder()), dark = true)

    @Test fun volNone() = volunteers("vol-none", VolunteerSection(emptyList()))

    @Test fun volFailed() = volunteers("vol-failed", VolunteerSection(null, failed = true))

    @Test fun volLoading() = volunteers("vol-loading", VolunteerSection(null))

    @Test
    fun volFailedLargeText() {
        val vm = openCrews()
        frame.show {
            Themed(false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    OpenTab(vm, VolunteerSection(null, failed = true))
                }
            }
        }
        frame.settle(800)
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("volunteer-head")
        frame.settle(800)
        frame.write("vol-failed-large-text")
    }

    @Test
    fun volJoin() {
        val vm = openCrews()
        frame.show {
            Themed(false) {
                OpenTab(vm, VolunteerSection(served.inListOrder()))
                VolunteerJoinSheet(served.first { it.state == SpotState.OPEN }, busy = false, onJoin = {}, onDismiss = {})
            }
        }
        frame.settle(1_200)
        frame.write("vol-join")
    }

    // ------------------------------------------------------------------ the review page

    private fun installFromPlay(pkg: String) {
        val packages = shadowOf(compose.activity.packageManager)
        packages.installPackage(
            PackageInfo().apply {
                packageName = pkg
                applicationInfo = ApplicationInfo().apply { packageName = pkg }
            },
        )
        packages.setInstallSourceInfo(pkg, "com.android.vending", "com.android.vending")
    }

    /** The page's own model opened on a review saved on this phone, with the app here from Play. */
    private fun review(
        name: String,
        post: ApiPost,
        state: String,
    ) {
        val context = compose.activity
        ApiSession.load(context)
        installFromPlay(post.packageName)
        val live = post.isLive
        val saved =
            CircleSamples.habitReview(state, usedMs = if (state == "used") 300_000 else 0).copy(
                id = "review-${post.id}",
                postId = post.id,
                neededMs = 300_000,
                isLive = live,
                createdAt = Instant.now().minusSeconds(if (state == "used") 26 * 3600 else 60).toString(),
                daysUsed = if (state == "used") 2 else 0,
                timing = if (live) 2 else 1,
                step2NeededMs = if (live) 180_000 else 0,
                step2Ms = if (live && state == "used") 180_000 else 0,
                installReportsLeft = if (state == "claimed") 2 else null,
            )
        frame
        // The page's model asks who is signed in: an empty Firebase that points at nothing says nobody.
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions
                    .Builder()
                    .setApplicationId("1:1:android:1")
                    .setApiKey("none")
                    .setProjectId("none")
                    .build(),
            )
        }
        ReviewKeep.put(context, post.id, saved)
        val vm = ReviewViewModel()
        vm.start(context, post)
        frame.show {
            Themed(false) {
                Inset {
                    ReviewBody(
                        post = post,
                        job = vm.pageJob,
                        sideloaded = vm.sideloaded,
                        onClose = {},
                        onLeave = {},
                        onSend = { _, _ -> },
                        onGiveUp = {},
                        onReport = {},
                    )
                }
            }
        }
        frame.settle(800)
        frame.write(name)
    }

    @Test fun reviewStart() = review("review-start", CircleSamples.weather, "claimed")

    @Test fun reviewPlayLive() = review("review-play-live", CircleSamples.weather, "used")

    @Test fun reviewPlayClosed() = review("review-play-closed", CircleSamples.habit, "used")

    // ------------------------------------------------------------------ the invite reward

    /** The sample figures each version carries for its own invite preview. */
    private val sample: InviteInfo by lazy {
        Class
            .forName("com.eazyverse.testtrack.viewmodel.InviteViewModelKt")
            .getDeclaredField("PREVIEW_INFO")
            .apply { isAccessible = true }
            .get(null) as InviteInfo
    }

    @Test
    fun invites() {
        val people = invitePreviewPeople(Instant.now()).take(3)
        frame.show {
            Themed(false) {
                Inset {
                    InvitesBody(
                        earned = sample.rewardInviter,
                        invited = people.size,
                        startDays = sample.startDays,
                        terms = inviteRow(sample.rewardNew, sample.startDays).terms,
                        people = people,
                        more = false,
                        failed = null,
                        onShare = {},
                        onRetry = {},
                        onBack = {},
                    )
                }
            }
        }
        frame.settle(800)
        frame.write("invites")
    }

    @Test
    fun invitedCard() {
        val vm = openCrews()
        val ui = SignInUi.SignedIn("sam.taylor@example.com", "Sam Taylor", null, starterUsed = false, invitedTix = sample.rewardNew)
        frame.show {
            Themed(false) {
                OpenTab(vm, VolunteerSection(served.inListOrder()))
                PickerSheet(
                    title = signInTitle(StartReason, ui),
                    onDismiss = {},
                    leading = { SignInLead(ui) },
                    containerColor = Tt.colors.sheet,
                    topLine = Tt.colors.sheetLine,
                    handleGap = 16.dp,
                    headerGap = 12.dp,
                ) { SignInSheetBody(reason = StartReason, ui = ui) }
            }
        }
        frame.settle(1_200)
        frame.write("invited-card")
    }
}
