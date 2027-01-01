package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.domain.MoveMoment
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.ApiTesterGroup
import com.eazyverse.testtrack.net.ApiTesterGroups
import com.eazyverse.testtrack.ui.AppCrewStatus
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppFeedbackStatus
import com.eazyverse.testtrack.ui.AppsBody
import com.eazyverse.testtrack.ui.AskScreen
import com.eazyverse.testtrack.ui.AskViewModel
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewSeatScreen
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.GroupMoveActions
import com.eazyverse.testtrack.ui.GroupMoveCard
import com.eazyverse.testtrack.ui.GroupMoveDialog
import com.eazyverse.testtrack.ui.GroupSheetActions
import com.eazyverse.testtrack.ui.GroupSheetBody
import com.eazyverse.testtrack.ui.GroupSheetFrame
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.PrivateAddSheet
import com.eazyverse.testtrack.ui.PrivateTestersBody
import com.eazyverse.testtrack.ui.SettingsView
import com.eazyverse.testtrack.ui.canMail
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.GroupMoveUi
import com.eazyverse.testtrack.viewmodel.GroupUi
import com.eazyverse.testtrack.viewmodel.InviteRefusal
import com.eazyverse.testtrack.viewmodel.MoveApp
import com.eazyverse.testtrack.viewmodel.PrivateNight
import com.eazyverse.testtrack.viewmodel.PrivateResults
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTester
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The new testers group dialog in every state, and each place that reminds of it, with sample data.
 * Written to the folder in UI_SHOTS_OUT; skipped without it.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*GroupMoveShotsTest*"
 *
 * With UI_SHOTS_LANG, such as ar, in that language on a phone 360dp wide.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class GroupMoveShotsTest {
    private val words = EnglishWords()

    private val language: String? = System.getenv("UI_SHOTS_LANG")?.takeIf { it.isNotBlank() }

    /** Before the activity starts, so its dialogs have the text size and the language too. */
    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) {
                if (description.methodName.endsWith("BigText")) RuntimeEnvironment.setFontScale(1.3f)
                language?.let { RuntimeEnvironment.setQualifiers("+$it-w360dp-h800dp") }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        if (language != null) Words.source = AppWords(compose.activity)
        ApiSession.load(compose.activity)
        // After the switch: the second group is the current one.
        TesterGroups.setState("listed", ApiTesterGroups("g2", listOf(group("g1", "old-example"), group("g2", "new-testers"))))
    }

    private fun group(
        key: String,
        name: String,
    ) = ApiTesterGroup(key, "$name@googlegroups.com", "https://groups.google.com/g/$name")

    // ------------------------------------------------------------------ the samples

    private fun icon(name: String) = "https://icons.testtrack.invalid/$name.png"

    private fun app(
        id: String,
        name: String,
        art: String,
    ) = AppEntry(id, "com.example.$id", name, icon(art), verifiedBy = "play", canFeedback = true, canCrew = true)

    private val tasks = app("dailytasks", "Daily Tasks", "icon_tasks")
    private val water = app("waterlog", "Water Log", "icon_steps")
    private val oneLeft = listOf(MoveApp(tasks, done = false))

    private fun ask(
        joined: Boolean = false,
        apps: List<MoveApp> = emptyList(),
        moment: MoveMoment = MoveMoment.AFTER,
        onOlder: Boolean = true,
    ) = GroupMoveUi.Ask(joined, apps, moment, onOlder)

    // ------------------------------------------------------------------ the dialog

    @Test fun testerBefore() = dialog("01-tester-before", ask(moment = MoveMoment.BEFORE))

    @Test fun testerAfter() = dialog("02-tester-after", ask())

    @Test fun joinSheet() {
        val feed = feed()
        shot("03-join-sheet") {
            CircleShell(feed)
            GroupSheetFrame(GroupUi.Join(opened = false), {}, moving = true, footer = { GroupSheetActions(GroupUi.Join(opened = false)) }) {
                GroupSheetBody(GroupUi.Join(opened = false), Sam.email, TesterGroups.emailOf("g2"), moving = true)
            }
        }
    }

    @Test fun checking() = dialog("04-checking", GroupMoveUi.Checking(emptyList(), MoveMoment.BEFORE, onOlder = true))

    @Test fun done() = dialog("05-done", GroupMoveUi.Done(emptyList(), MoveMoment.AFTER, onOlder = true))

    @Test fun notFound() = dialog("06-not-found", GroupMoveUi.NotFound(Sam.email))

    @Test fun couldNotCheck() = dialog("07-no-connection", GroupMoveUi.CouldNotCheck)

    /** Never in the older group, so never told about it. */
    @Test fun newTester() = dialog("09-new-tester", ask(onOlder = false))

    @Test fun newTesterDone() = dialog("09-new-tester-done", GroupMoveUi.Done(emptyList(), MoveMoment.AFTER, onOlder = false))

    @Test fun stop() = dialog("08-stop", GroupMoveUi.ConfirmStop(ask()))

    @Test fun ownerTwoSteps() = dialog("20-owner-two-steps", ask(apps = oneLeft), tab = MainTab.APPS)

    @Test fun ownerAppLeft() = dialog("21-owner-app-left", ask(joined = true, apps = oneLeft))

    @Test fun ownerTwoApps() =
        dialog("22-owner-two-apps", ask(joined = true, apps = listOf(MoveApp(tasks, done = true), MoveApp(water, done = false))))

    @Test fun ownerStop() = dialog("23-owner-stop", GroupMoveUi.ConfirmStop(ask(joined = true, apps = oneLeft)))

    @Test fun ownerStopBoth() = dialog("24-owner-stop-both", GroupMoveUi.ConfirmStop(ask(apps = oneLeft)))

    @Test fun dark() = dialog("30-dark", ask(), dark = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun ownerBigText() = dialog("31-small-big-text", ask(apps = oneLeft))

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun ownerAppLeftBigText() = dialog("32-small-big-text-app", ask(joined = true, apps = oneLeft))

    // ------------------------------------------------------------------ the reminders

    @Test fun youTab() =
        shot("10-you-tab") {
            TabShell(MainTab.PROFILE, alerts = setOf(MainTab.PROFILE, MainTab.APPS)) {
                MeBody(
                    profile = Sam,
                    settings =
                        SettingsView(
                            group = true,
                            moveGroup = true,
                            notifications = true,
                            invite = inviteRow(100, 60),
                            mailable = canMail(LocalContext.current),
                        ),
                )
            }
        }

    @Test fun crewTab() {
        val filling = Crew(id = "crew-65", name = "Crew 65", phase = CrewPhase.OPEN, filling = true, taken = 11, filled = 11)
        val crews = CrewViewModel().apply { preview(emptyList(), open = filling, tab = CrewPhase.OPEN) }
        val nothing = CrewActions({}, {}, {}, {}, {}, {})
        shot("11-crew-tab") {
            TabShell(MainTab.GROUPS, alerts = setOf(MainTab.APPS), counts = mapOf(MainTab.APPS to 2)) {
                CrewOpenTab(crews, nothing, CrewGuide(CrewJoinState(member = false, closedApp = true, tix = 150), move = true))
            }
        }
    }

    @Test fun myApps() =
        shot("12-my-apps") {
            val testing = AppCrewStatus(state = "testing", crewId = "crew-63", crewName = "Crew 63", day = 6, runDays = 14)
            val list =
                listOf(
                    tasks.copy(feedback = AppFeedbackStatus(state = "collecting", postId = "p1", bought = 5, done = 2, toCheck = 2)),
                    water,
                    CircleSamples.focus.copy(crew = testing),
                    CircleSamples.liftMine,
                )
            TabShell(MainTab.APPS, alerts = setOf(MainTab.PROFILE, MainTab.APPS)) { AppsBody(list, toMove = setOf(tasks.id, water.id)) }
        }

    /** After Send, for an app still on the older group: the address stays and the card says what to do. */
    @Test fun privateInvite() {
        val email = "lina@example.com"
        val testers =
            listOf(
                PrivateTester(
                    "t1",
                    "s1",
                    "Omar Faruk",
                    state = PrivateState.ACCEPTED,
                    firstNight = 6,
                    day = 6,
                    nights = listOf(PrivateNight(6, true)),
                ),
            )
        shot("13-private-invite", typed = email) {
            Inset {
                PrivateTestersBody(tasks.name, "Crew 63", 6, 8, PrivateResults("s1", tasks.name, 14, testers), null, true, {}, {}, {}, {})
            }
            PrivateAddSheet(
                appName = tasks.name,
                packageName = tasks.pkg,
                icon = tasks.icon,
                crewName = "Crew 63",
                busy = false,
                refusal = InviteRefusal(email, "group_move", "", toMove = true),
                onSend = { _, _ -> },
                onDismiss = {},
                moveCard = { GroupMoveCard(busy = false, failure = null) {} },
            )
        }
    }

    @Test fun seat() = takeASeat("25-take-a-seat", tasks, thenEnd = "26-take-a-seat-end")

    @Test fun seatDark() = takeASeat("33-take-a-seat-dark", tasks, dark = true)

    /** Never shown to any group: the same card, after a check that did not find it. */
    @Test fun seatNotShown() = takeASeat("29-take-a-seat-not-shown", tasks.copy(verifiedBy = null), failed = true)

    private fun takeASeat(
        name: String,
        app: AppEntry,
        failed: Boolean = false,
        dark: Boolean = false,
        thenEnd: String? = null,
    ) {
        val crews = CrewViewModel().apply { preview(emptyList(), tab = CrewPhase.OPEN) }
        val apps =
            AppsViewModel().apply {
                setState("apps", listOf(app))
                setState("loading", false)
                if (failed) setState("failedChecks", mapOf(app.id to System.currentTimeMillis() - 4 * 60_000L))
            }
        shot(name, dark, thenEnd = thenEnd) {
            Inset { CrewSeatScreen(crews, apps, app.id, onBack = {}, onDone = {}, onOpenCircle = {}, onOpenCrew = {}) }
        }
    }

    @Test fun askForFeedback() {
        val vm =
            AskViewModel().apply {
                useApp(tasks)
                setState("tix", CircleSamples.BALANCE)
            }
        shot("27-ask-for-feedback", thenEnd = "28-ask-for-feedback-end") {
            Inset { AskScreen(onDone = {}, onBack = {}, app = tasks, vm = vm) }
        }
    }

    // ------------------------------------------------------------------ drawing them

    private fun feed() = feedWith(compose.activity, CircleSamples.feed)

    private fun dialog(
        name: String,
        ui: GroupMoveUi,
        dark: Boolean = false,
        tab: MainTab = MainTab.CIRCLE,
    ) {
        val feed = feed()
        shot(name, dark) {
            if (tab == MainTab.CIRCLE) CircleShell(feed) else TabShell(tab) { AppsBody(listOf(tasks, water)) }
            GroupMoveDialog(ui, GroupMoveActions())
        }
    }

    private fun shot(
        name: String,
        dark: Boolean = false,
        /** A second picture, of the end of the page. */
        thenEnd: String? = null,
        /** Put in the page's one field before the picture. */
        typed: String? = null,
        page: @Composable () -> Unit,
    ) {
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { page() }
                }
            }
        }
        frame.settle(1_200, idle = false)
        if (typed != null) {
            compose.onNode(hasSetTextAction()).performTextReplacement(typed)
            frame.settle(800, idle = false)
        }
        capture(name)
        if (thenEnd == null) return
        repeat(4) {
            compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            frame.settle(800, idle = false)
        }
        capture(thenEnd)
    }

    private fun capture(name: String) {
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}
