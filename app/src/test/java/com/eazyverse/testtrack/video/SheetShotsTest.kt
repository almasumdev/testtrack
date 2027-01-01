package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Language
import com.eazyverse.testtrack.domain.LanguageSetting
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncSheet
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AnswerSheet
import com.eazyverse.testtrack.ui.AppDetailsSheet
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppPickerSheet
import com.eazyverse.testtrack.ui.AppealSheet
import com.eazyverse.testtrack.ui.Crew
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewApp
import com.eazyverse.testtrack.ui.CrewNightlyGuide
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRowSheet
import com.eazyverse.testtrack.ui.CrewRunAttention
import com.eazyverse.testtrack.ui.CrewRunAttentionKind
import com.eazyverse.testtrack.ui.CrewRunAttentionSheet
import com.eazyverse.testtrack.ui.CrewRunInstallsSheet
import com.eazyverse.testtrack.ui.CrewSeat
import com.eazyverse.testtrack.ui.CrewSeatSheet
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.FeedRefuseSheet
import com.eazyverse.testtrack.ui.GroupSheetActions
import com.eazyverse.testtrack.ui.GroupSheetBody
import com.eazyverse.testtrack.ui.GroupSheetFrame
import com.eazyverse.testtrack.ui.LanguageSheet
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.NoPlayOptionSheet
import com.eazyverse.testtrack.ui.PhoneAppSheet
import com.eazyverse.testtrack.ui.PlaySyncSheet
import com.eazyverse.testtrack.ui.PrivateAddSheet
import com.eazyverse.testtrack.ui.PrivateInviteSheet
import com.eazyverse.testtrack.ui.RequestNoteSheet
import com.eazyverse.testtrack.ui.ReviewJob
import com.eazyverse.testtrack.ui.RowSheet
import com.eazyverse.testtrack.ui.SeatSignInSheet
import com.eazyverse.testtrack.ui.SettingsView
import com.eazyverse.testtrack.ui.SheetKind
import com.eazyverse.testtrack.ui.SignInSheet
import com.eazyverse.testtrack.ui.Snack
import com.eazyverse.testtrack.ui.SnackTone
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.SquaresKey
import com.eazyverse.testtrack.ui.StartReason
import com.eazyverse.testtrack.ui.VolunteerJoinSheet
import com.eazyverse.testtrack.ui.signInNotes
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.GroupUi
import com.eazyverse.testtrack.viewmodel.PhoneApp
import com.eazyverse.testtrack.viewmodel.PrivateState
import com.eazyverse.testtrack.viewmodel.PrivateTest
import com.eazyverse.testtrack.viewmodel.RequestNoteEdit
import com.eazyverse.testtrack.viewmodel.SeatSignInEdit
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.VolunteerSpot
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
 * Every bottom sheet of the app as it opens, over the You page, and the end of Settings. Written to
 * the folder in UI_SHOTS_OUT; skipped without it.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*SheetShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w412dp-h892dp-port-xhdpi", application = Application::class)
class SheetShotsTest {
    private val words = EnglishWords()
    private var language: String? = null

    /** Before the activity starts, so its sheets have the text size and the language too. */
    @get:Rule(order = 0)
    val look =
        object : TestWatcher() {
            override fun starting(description: Description) {
                val name = description.methodName
                if (name.endsWith("Small")) {
                    RuntimeEnvironment.setQualifiers("+w360dp-h640dp")
                    RuntimeEnvironment.setFontScale(1.5f)
                }
                if (name.endsWith("Arabic")) {
                    language = "ar"
                    RuntimeEnvironment.setQualifiers("+ar-w412dp-h892dp")
                }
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
    }

    // ------------------------------------------------------------------ the samples

    private fun icon(name: String) = "https://icons.testtrack.invalid/$name.png"

    private val tasks =
        AppEntry(
            "tasks",
            "com.example.dailytasks",
            "Daily Tasks",
            icon("icon_tasks"),
            shortDescription = "A short list for today, and nothing else.",
            fullDescription = "Write what has to be done today.\n\nTick it off. Tomorrow starts empty.",
            verifiedBy = "play",
            canFeedback = true,
            canCrew = true,
        )
    private val mine =
        listOf(
            tasks,
            tasks.copy(id = "focus", pkg = "com.example.focusflow", name = "Focus Flow", icon = icon("icon_focus")),
            tasks.copy(id = "habit", pkg = "com.example.habitgarden", name = "Habit Garden", icon = icon("icon_habit"), live = true),
        )
    private val notes = signInNotes("test@example.com", "tasks-demo-1", "Tap Skip on the phone number screen.")
    private val seat = CrewSeat("s1", "Pocket Recipes", "Sofia", "com.example.recipes", icon("icon_recipes"), notes = notes)
    private val app = CrewApp("s1", "Pocket Recipes", "com.example.recipes", "Sofia", "Crew 63", day = 6)
    private val apps =
        listOf(app) +
            listOf("Steps Daily" to "icon_steps", "Pixel Weather" to "icon_weather", "Lift Log" to "icon_lift").mapIndexed { i, (name, _) ->
                CrewApp("a$i", name, "com.example.a$i", listOf("Kenji", "Zara", "Grace")[i], "Crew 63", day = 6)
            }
    private val run =
        Crew(
            id = "crew-63",
            name = "Crew 63",
            phase = CrewPhase.RUN,
            seats = listOf(seat),
            apps = apps,
            day = 6,
        )
    private val actions = CrewActions({}, {}, {}, {}, {}, {})
    private val request =
        Request(
            "r1",
            "Daily Tasks",
            "com.example.dailytasks",
            icon = icon("icon_tasks"),
            ask = "Add three tasks.\nTick one off.\nIs it quick enough?",
            askChangesLeft = 2,
        )
    private val invite =
        PrivateTest(
            "p1",
            "s1",
            "crew-63",
            PrivateState.INVITED,
            "Lift Log",
            icon = icon("icon_lift"),
            ownerName = "Grace",
            crewName = "Crew 63",
        )
    private val spot =
        VolunteerSpot(
            "crew-63",
            "Crew 63",
            day = 6,
            runDays = 14,
            free = 2,
            icons = listOf("icon_recipes", "icon_steps", "icon_tasks", "icon_lingo", "icon_weather", "icon_habit").map(::icon),
            firstNight = 7,
            tix = 40,
            state = SpotState.OPEN,
        )
    private val phone =
        listOf(
            "Budget",
            "Calendar",
            "Daily Tasks",
            "Focus Flow",
            "Gaan",
            "Habit Garden",
            "Lift Log",
            "Lingo Cards",
            "Notes",
            "Pixel Weather",
            "Pocket Recipes",
            "Sound Scheduler",
            "Steps Daily",
            "Water Log",
        ).map { PhoneApp("com.example." + it.lowercase().replace(" ", ""), it) }
    private val languages =
        LanguageSetting(
            all =
                listOf(
                    "en" to "English",
                    "ar" to "العربية",
                    "bn" to "বাংলা",
                    "es" to "Español",
                    "fr" to "Français",
                    "in" to "Indonesia",
                    "ja" to "日本語",
                    "ko" to "한국어",
                    "pt" to "Português",
                    "ru" to "Русский",
                    "tr" to "Türkçe",
                    "vi" to "Tiếng Việt",
                ).map { (tag, name) -> Language(tag, name) },
            chosen = null,
            phone = Language("en", "English"),
        )

    // ------------------------------------------------------------------ every sheet

    @Composable
    private fun Note() = RequestNoteSheet(RequestNoteEdit(request), busy = false, onSave = {}, onDismiss = {})

    @Composable
    private fun Languages() = LanguageSheet(languages, onPick = {}, onDismiss = {})

    @Composable
    private fun Row() = CrewRowSheet(RowSheet(seat, SheetKind.TONIGHT, app), "Crew 63", actions, onDismiss = {})

    @Composable
    private fun PhoneApps() = PhoneAppSheet(phone, search = "", onSearch = {}, picked = phone[2].pkg, onPick = {}, onDismiss = {})

    @Composable
    private fun Refuse() = FeedRefuseSheet(onRefuse = { _, _ -> }, onDismiss = {}, needsChars = 80)

    @Composable
    private fun Details() = AppDetailsSheet(tasks, busy = false, error = null, onSave = { _, _, _, _ -> }, onDismiss = {})

    @Test fun note() = shot("request-note") { Note() }

    @Test fun noteDark() = shot("request-note-dark", dark = true) { Note() }

    @Test fun noteSmall() = shot("request-note-small") { Note() }

    @Test fun noteArabic() = shot("request-note-arabic") { Note() }

    @Test fun noteKeyboard() = shot("request-note-keyboard", typing = true) { Note() }

    @Test fun languages() = shot("language") { Languages() }

    @Test fun languagesDark() = shot("language-dark", dark = true) { Languages() }

    @Test fun languagesSmall() = shot("language-small") { Languages() }

    @Test fun languagesArabic() = shot("language-arabic") { Languages() }

    @Test fun appPicker() = shot("app-picker") { AppPickerSheet(mine, failed = false, onPick = {}, onAdd = {}, onDismiss = {}) }

    @Test fun appPickerDark() =
        shot("app-picker-dark", dark = true) { AppPickerSheet(mine, failed = false, onPick = {}, onAdd = {}, onDismiss = {}) }

    @Test fun appPickerSmall() = shot("app-picker-small") { AppPickerSheet(mine, failed = false, onPick = {}, onAdd = {}, onDismiss = {}) }

    @Test fun appPickerArabic() =
        shot(
            "app-picker-arabic",
        ) { AppPickerSheet(mine, failed = false, onPick = {}, onAdd = {}, onDismiss = {}) }

    @Test fun phoneApps() = shot("phone-apps") { PhoneApps() }

    @Test fun row() = shot("crew-row") { Row() }

    @Test fun rowDark() = shot("crew-row-dark", dark = true) { Row() }

    @Test fun rowSmall() = shot("crew-row-small") { Row() }

    @Test fun rowArabic() = shot("crew-row-arabic") { Row() }

    @Test fun details() = shot("app-details") { Details() }

    @Test fun refuse() = shot("refuse") { Refuse() }

    @Test fun refuseSmall() = shot("refuse-small") { Refuse() }

    @Test fun appeal() = shot("appeal") { AppealSheet("Daily Tasks", busy = false, onSend = { _, _ -> }, onDismiss = {}) }

    @Test fun answer() = shot("answer") { AnswerSheet(onSend = { _, _ -> }, onDismiss = {}) }

    @Test fun seatSignIn() =
        shot("seat-sign-in") { SeatSignInSheet(SeatSignInEdit(seat), busy = false, told = true, onSave = {}, onDismiss = {}) }

    @Test fun squares() = shot("squares-key") { SquaresKey(finished = false, notes = emptyList(), onDismiss = {}) }

    @Test fun guide() = shot("nightly-guide") { CrewNightlyGuide {} }

    @Test fun attention() =
        shot("run-attention") {
            CrewRunAttentionSheet(
                CrewRunAttention(apps, CrewRunAttentionKind.FEEDBACK),
                listOf(run),
                actions,
                onOpenCrew = {},
                onDismiss = {},
            )
        }

    @Test fun installs() = shot("run-installs") { CrewRunInstallsSheet(apps, listOf(run), actions, onDismiss = {}) }

    @Test fun seatPicker() {
        val crews = CrewViewModel().apply { preview(emptyList(), tab = CrewPhase.OPEN) }
        val vm =
            AppsViewModel().apply {
                setState("apps", mine)
                setState("loading", false)
            }
        shot("seat-picker") { CrewSeatSheet(crews, vm, onPick = {}, onAddApp = {}, onDismiss = {}) }
    }

    @Test fun appPickerOffline() =
        shot("app-picker-offline") { AppPickerSheet(emptyList(), failed = true, onPick = {}, onAdd = {}, onDismiss = {}) }

    @Test fun detailsFailed() =
        shot("app-details-failed") {
            AppDetailsSheet(tasks, busy = false, error = "No connection. Try again.", onSave = { _, _, _, _ -> }, onDismiss = {})
        }

    @Test fun rowNotFromPlay() =
        shot("crew-row-not-play") {
            val here = CrewActions({}, {}, {}, {}, {}, {}, sideloaded = { true })
            CrewRowSheet(RowSheet(seat, SheetKind.TONIGHT, app), "Crew 63", here, onDismiss = {})
        }

    @Test fun snackOverButton() {
        Snacks.show(Snack("Picture sent", SnackTone.DONE, sticky = true, key = "shot"))
        shot("snack") { Row() }
        Snacks.dismiss("shot")
    }

    @Test fun group() = shot("group") { Group() }

    @Test fun groupSmall() = shot("group-small") { Group() }

    @Composable
    private fun Group() {
        val ui = GroupUi.Join(opened = false)
        GroupSheetFrame(ui, onDismiss = {
        }, footer = { GroupSheetActions(ui) }) { GroupSheetBody(ui, "sam.taylor@example.com", "new-testers@googlegroups.com") }
    }

    @Test fun signIn() = shot("sign-in") { SignInSheet(StartReason, onDismiss = {}, onSignedIn = {}) }

    @Test fun noPlay() = shot("no-play") { NoPlay() }

    @Test fun noPlaySmall() = shot("no-play-small") { NoPlay() }

    @Composable
    private fun NoPlay() =
        NoPlayOptionSheet(ReviewJob(CircleSamples.habit, CircleSamples.habitReview("used")), onDismiss = {}, onContinue = {})

    @Test fun privateAdd() =
        shot("private-add") {
            PrivateAddSheet("Daily Tasks", "com.example.dailytasks", icon("icon_tasks"), "Crew 63", false, null, { _, _ -> }, {})
        }

    @Test fun privateInvite() =
        shot(
            "private-invite",
        ) { PrivateInviteSheet(invite, busy = false, onAccept = {}, onDecline = {}, onDismiss = {}) }

    @Test fun playSync() = shot("play-sync") { PlaySync() }

    @Test fun playSyncSmall() = shot("play-sync-small") { PlaySync() }

    @Composable
    private fun PlaySync() =
        PlaySyncSheet(
            tasks,
            SyncSheet(
                tasks.id,
                listOf(
                    SyncChange(SyncField.NAME, tasks.name, "Daily Tasks & Habits"),
                    SyncChange(SyncField.SHORT, tasks.shortDescription, "Today's list, and the habits that go with it."),
                    SyncChange(SyncField.FULL, tasks.fullDescription, "Write today down.\n\nTick it off.\n\nKeep a habit going."),
                ),
                open = true,
            ),
            over = false,
            onToggle = {},
            onSave = {},
            onDismiss = {},
        )

    @Test fun volunteer() = shot("volunteer") { VolunteerJoinSheet(spot, busy = false, onJoin = {}, onDismiss = {}) }

    // ------------------------------------------------------------------ Settings

    @Test fun settings() = settings("settings")

    @Test fun settingsDark() = settings("settings-dark", dark = true)

    @Test fun settingsSmall() = settings("settings-small")

    @Test fun settingsArabic() = settings("settings-arabic")

    private fun settings(
        name: String,
        dark: Boolean = false,
    ) = shot(name, dark, height = 2_300) {}

    // ------------------------------------------------------------------ drawing them

    private fun shot(
        name: String,
        dark: Boolean = false,
        typing: Boolean = false,
        /** The whole page rather than what a phone shows, for Settings. */
        height: Int? = null,
        sheet: @Composable () -> Unit,
    ) {
        if (height != null) RuntimeEnvironment.setQualifiers("+h${height}dp")
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) {
                        TabShell(MainTab.PROFILE) {
                            MeBody(profile = Sam, settings = SettingsView(group = true, notifications = true, invite = inviteRow(100, 60)))
                        }
                        sheet()
                    }
                }
            }
        }
        frame.settle(1_600, idle = false)
        if (typing) {
            compose.onNode(hasSetTextAction()).performClick()
            focusTopWindow()
            frame.keyboard = KEYBOARD
            frame.settle(1_600, idle = false)
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private companion object {
        /** 300dp at xhdpi. */
        const val KEYBOARD = 600
    }
}
