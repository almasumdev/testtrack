package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import com.eazyverse.testtrack.domain.WordSource
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppCrewStatus
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppPage
import com.eazyverse.testtrack.ui.AppsBody
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.GroupHowToDialog
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.SnackHost
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AppsViewModel
import com.eazyverse.testtrack.viewmodel.PlaySyncPort
import com.eazyverse.testtrack.viewmodel.PlaySyncViewModel
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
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
import java.io.IOException
import java.time.Instant
import java.util.Locale

/**
 * Sync with Play on an app's page, with sample data: the real page, model, sheet and snacks, and a
 * made-up server. Written to the folder in UI_SHOTS_OUT; skipped without it. See [GroupMoveShotsTest].
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class PlaySyncShotsTest {
    private val english = EnglishWords()
    private var arabic = false

    /** A name ending in Small is a 360 dp phone with its text at 1.3, in Largest the same at 2. */
    @get:Rule(order = 0)
    val phone =
        object : TestWatcher() {
            override fun starting(description: Description) {
                val name = description.methodName
                arabic = name.startsWith("arabic")
                if (arabic) RuntimeEnvironment.setQualifiers("+ar")
                if (name.endsWith("Small") || name.endsWith("Largest")) {
                    RuntimeEnvironment.setQualifiers("+w360dp-h640dp")
                    RuntimeEnvironment.setFontScale(if (name.endsWith("Small")) 1.3f else 2f)
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        if (arabic) Words.source = AppWords(compose.activity)
        ApiSession.load(compose.activity)
        Snacks.clear()
    }

    @After fun quiet() = Snacks.clear()

    private class Port : PlaySyncPort {
        override val account = "sam@example.com"
        val look = CompletableDeferred<SyncLook>()
        val saved = CompletableDeferred<ApiApp>()

        override suspend fun look(appId: String) = look.await()

        override suspend fun save(
            appId: String,
            fields: List<SyncField>,
            kept: List<SyncField>,
        ) = saved.await()
    }

    private val port = Port()
    private val sync = PlaySyncViewModel(port, injected = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()))

    private val tasks =
        AppEntry(
            "tasks",
            "com.example.dailytasks",
            "Daily Tasks",
            art("icon_tasks"),
            verifiedBy = "play",
            canCrew = true,
            canFeedback = true,
        )

    private val icon = SyncChange(SyncField.ICON, art("icon_tasks"), art("icon_habit"))
    private val everything =
        listOf(
            icon,
            SyncChange(SyncField.NAME, "Daily Tasks", "Daily Tasks & Habits"),
            SyncChange(SyncField.SHORT, "My simple task list", "Plan your day in one short list."),
            SyncChange(SyncField.FULL, "Daily Tasks keeps your day on one page.", FULL),
            SyncChange(SyncField.DEVELOPER, "Example Studio", "Example Apps"),
        )

    @Test fun page() = shot("01-page")

    @Test fun checking() = shot("02-checking") { sync.check(tasks.id) }

    @Test fun notVerified() = shot("03-not-verified", tasks.copy(verifiedBy = null))

    @Test fun leftThePage() {
        val frame =
            show(dark = false, inset = false) {
                val testing = AppCrewStatus(state = "testing", crewId = "crew-63", crewName = "Crew 63", day = 6, runDays = 14)
                TabShell(MainTab.APPS) { AppsBody(listOf(tasks, CircleSamples.focus.copy(crew = testing), CircleSamples.liftMine)) }
            }
        sync.check(tasks.id)
        port.look.complete(SyncLook(everything))
        sync.deliver()
        capture("04-left-the-page", frame)
    }

    @Test fun everything() = sheet("10-everything")

    @Test fun ownName() =
        sheet("11-own-name-kept") { frame ->
            sync.toggle(SyncField.NAME)
            tap(tr(R.string.sync_show_all))
            frame.settle(800, idle = false)
        }

    @Test fun nothingTicked() = sheet("12-nothing-ticked") { everything.forEach { sync.toggle(it.field) } }

    @Test fun onlyIcon() = sheet("13-only-the-icon", listOf(icon))

    @Test fun saving() = sheet("14-saving") { sync.save() }

    @Test fun notSaved() =
        sheet("15-not-saved") {
            sync.save()
            port.saved.completeExceptionally(IOException())
        }

    @Test fun updated() =
        shot("20-updated", tasks.copy(name = "Daily Tasks & Habits", icon = art("icon_habit"))) {
            open(everything)
            sync.save()
            port.saved.complete(ApiApp(id = tasks.id, packageName = tasks.pkg, name = "Daily Tasks & Habits"))
        }

    @Test fun keptMine() =
        shot("21-kept-mine") {
            open(everything)
            everything.forEach { sync.toggle(it.field) }
            sync.save()
            port.saved.complete(ApiApp(id = tasks.id, packageName = tasks.pkg, name = tasks.name))
        }

    @Test fun nothingNew() = shot("22-up-to-date") { open(emptyList()) }

    @Test fun publicNow() = shot("23-public-now") { open(emptyList(), public = true) }

    @Test fun noAnswer() = refused("30-no-answer", ApiError(503, "listing_unavailable", ""))

    @Test fun testersGroup() = refused("31-testers-group", ApiError(404, "listing_not_visible", ""))

    @Test fun howToFix() {
        val page = page(tasks)
        val frame =
            show(dark = false) {
                page()
                if (sync.howTo) GroupHowToDialog(onDismiss = sync::howToClosed)
            }
        refuse(ApiError(404, "listing_not_visible", ""))
        requireNotNull(Snacks.showing?.action).onClick()
        capture("32-how-to-fix", frame)
    }

    @Test fun paused() = refused("33-paused", ApiError(503, "listing_unavailable", "", mapOf("reason" to "checks_paused")))

    @Test fun limit() {
        val next = Instant.now().plusSeconds(3_600).toString()
        refused("34-too-many", ApiError(429, "rate_limited", "", mapOf("reason" to "limit", "next_at" to next)))
    }

    @Test fun offline() = refused("35-offline", IOException())

    @Test fun offPlay() = refused("36-off-play", ApiError(404, "listing_not_found", ""), tasks.copy(live = true))

    @Test fun everythingDark() = sheet("40-dark-everything", dark = true)

    @Test fun publicDark() = shot("41-dark-public-now", dark = true) { open(emptyList(), public = true) }

    @Test fun notSavedDark() =
        sheet("42-dark-not-saved", dark = true) {
            sync.save()
            port.saved.completeExceptionally(IOException())
        }

    @Test fun everythingSmall() = sheet("50-small-everything")

    @Test fun publicSmall() =
        shot("51-small-updated-public") {
            open(everything, public = true)
            sync.save()
            port.saved.complete(ApiApp(id = tasks.id, packageName = tasks.pkg, name = tasks.name))
        }

    @Test fun everythingLargest() = sheet("52-largest-everything")

    @Test fun groupLargest() = refused("53-largest-testers-group", ApiError(404, "listing_not_visible", ""))

    @Test fun germanSheet() = german { sheet("60-german-sheet", GERMAN, tasks.copy(name = "Tagesaufgaben")) }

    @Test fun germanSnack() =
        german {
            refused("61-german-no-answer", ApiError(503, "listing_unavailable", ""), tasks.copy(name = "Tagesaufgaben"))
        }

    @Test fun germanSmall() =
        german { refused("62-german-small-no-answer", ApiError(503, "listing_unavailable", ""), tasks.copy(name = "Tagesaufgaben")) }

    @Test fun arabicSheet() = sheet("63-arabic-sheet", ARABIC, tasks.copy(name = "المهام اليومية"))

    @Test fun arabicSnack() = shot("64-arabic-public-now", tasks.copy(name = "المهام اليومية")) { open(emptyList(), public = true) }

    @Test fun arabicSmall() = sheet("65-arabic-small-sheet", ARABIC, tasks.copy(name = "المهام اليومية"))

    private fun art(name: String) = "https://icons.testtrack.invalid/$name.png"

    /** German is not a language of the app: the longest words of the design, over its English. */
    private fun german(take: () -> Unit) {
        Words.source =
            object : WordSource {
                override val locale = Locale.GERMAN

                override fun text(id: Int) = english.text(id).let { GERMAN_WORDS[it] ?: it }

                override fun quantity(
                    id: Int,
                    count: Int,
                ) = english.quantity(id, count)
            }
        take()
    }

    private fun sheet(
        name: String,
        changes: List<SyncChange> = everything,
        app: AppEntry = tasks,
        dark: Boolean = false,
        then: (Frame) -> Unit = {},
    ) = shot(name, app, dark) { frame ->
        open(changes)
        frame.settle(1_200, idle = false)
        then(frame)
    }

    private fun refused(
        name: String,
        error: Exception,
        app: AppEntry = tasks,
    ) = shot(name, app) { refuse(error) }

    private fun refuse(error: Exception) {
        sync.check(tasks.id)
        port.look.completeExceptionally(error)
        sync.deliver()
    }

    /** Play's answer, come while the page is in front. */
    private fun open(
        changes: List<SyncChange>,
        public: Boolean = false,
    ) {
        sync.pageShown(tasks.id, clear = true)
        sync.check(tasks.id)
        port.look.complete(SyncLook(changes, public))
        sync.deliver()
    }

    private fun tap(text: String) =
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) and (hasText(text) or hasAnyDescendant(hasText(text))))
            .performSemanticsAction(SemanticsActions.OnClick)

    private fun shot(
        name: String,
        app: AppEntry = tasks,
        dark: Boolean = false,
        then: (Frame) -> Unit = {},
    ) {
        val frame = show(dark, page = page(app))
        then(frame)
        capture(name, frame)
    }

    /** The app's page, its view models made here so that a redraw keeps them. */
    private fun page(app: AppEntry): @Composable () -> Unit {
        val apps =
            AppsViewModel().apply {
                setState("apps", listOf(app))
                setState("loading", false)
            }
        val crews = CrewViewModel().apply { preview(emptyList()) }
        return { AppPage(apps, app.id, {}, {}, {}, {}, crews = crews, requests = emptyList(), requestsLoading = false, sync = sync) }
    }

    private fun show(
        dark: Boolean,
        /** Off for the tab shell, which keeps clear of the bars itself. */
        inset: Boolean = true,
        page: @Composable () -> Unit,
    ): Frame {
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.exchangeBackground(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize()) {
                        if (inset) Inset { page() } else page()
                        SnackHost()
                    }
                }
            }
        }
        frame.settle(1_200, idle = false)
        return frame
    }

    private fun capture(
        name: String,
        frame: Frame,
    ) {
        frame.settle(1_200, idle = false)
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private companion object {
        const val FULL =
            "Daily Tasks keeps your whole day on one page. Write a task, pick a time and tick it off when it is done.\n\n" +
                "Repeat the ones you do every day, and look back at your week whenever you like.\n\n" +
                "New: habits. Pick one small thing, do it daily and watch the row fill up."

        fun changes(
            name: Pair<String, String>,
            short: Pair<String, String>,
            full: String,
        ) = listOf(
            SyncChange(
                SyncField.ICON,
                "https://icons.testtrack.invalid/icon_tasks.png",
                "https://icons.testtrack.invalid/icon_habit.png",
            ),
            SyncChange(SyncField.NAME, name.first, name.second),
            SyncChange(SyncField.SHORT, short.first, short.second),
            SyncChange(SyncField.FULL, "", full),
            SyncChange(SyncField.DEVELOPER, "Example Studio", "Example Apps"),
        )

        val GERMAN =
            changes(
                "Tagesaufgaben" to "Tagesaufgaben & Gewohnheiten",
                "Meine einfache Aufgabenliste" to "Plane deinen Tag in einer kurzen, übersichtlichen Liste.",
                "Tagesaufgaben zeigt deinen ganzen Tag auf einer Seite. Schreib eine Aufgabe auf, wähle eine Uhrzeit und " +
                    "hake sie ab, wenn sie erledigt ist. Tägliche Aufgaben wiederholen sich von selbst.",
            )

        val ARABIC =
            changes(
                "المهام اليومية" to "المهام اليومية والعادات",
                "قائمة مهامي البسيطة" to "خطّط يومك في قائمة واحدة قصيرة.",
                "يجمع التطبيق يومك كله في صفحة واحدة. اكتب المهمة واختر وقتها، ثم ضع علامة عليها عند الانتهاء. " +
                    "ويمكنك تكرار ما تفعله كل يوم، ومراجعة أسبوعك متى شئت، ومتابعة عاداتك الصغيرة.",
            )

        val GERMAN_WORDS =
            mapOf(
                "Closed test" to "Geschlossener Test",
                "Verified on Play" to "Auf Play bestätigt",
                "It's live on Play" to "Ist live auf Play",
                "Crew test" to "Crew-Test",
                "Before production" to "Vor der Produktion",
                "Find a crew" to "Crew finden",
                "Testing days Google asks for" to "Testtage, die Google verlangt",
                "Put in" to "Eintragen",
                "Any time" to "Jederzeit",
                "Get reviews" to "Rezensionen holen",
                "Real people try it, then review" to "Echte Tester bewerten sie",
                "Ask" to "Anfragen",
                "Update from Play" to "Von Play aktualisieren",
                "App icon" to "App-Symbol",
                "Short description" to "Kurzbeschreibung",
                "Full description" to "Vollständige Beschreibung",
                "Show all" to "Alles anzeigen",
                "Developer" to "Entwickler",
                "Update" to "Aktualisieren",
                "Play didn't answer" to "Play hat nicht geantwortet",
                "Try again" to "Erneut versuchen",
            )
    }
}
