package com.eazyverse.testtrack.video

import android.app.Application
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppEntry
import com.eazyverse.testtrack.ui.AppPage
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.SnackHost
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Play's answer while its owner is typing in Edit details: the real page, sheets and snacks. Runs
 * with -PvideoFrames; a picture is kept too when UI_SHOTS_OUT names a folder.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class PlaySyncFlowTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Port : PlaySyncPort {
        override val account = "sam@example.com"
        val look = CompletableDeferred<SyncLook>()

        override suspend fun look(appId: String) = look.await()

        override suspend fun save(
            appId: String,
            fields: List<SyncField>,
            kept: List<SyncField>,
        ) = ApiApp(id = appId, packageName = "com.example.dailytasks", name = "Daily Tasks & Habits")
    }

    private val port = Port()
    private val sync = PlaySyncViewModel(port, injected = CoroutineScope(Dispatchers.Unconfined + SupervisorJob()))
    private val app =
        AppEntry(
            "tasks",
            "com.example.dailytasks",
            "Daily Tasks",
            "https://icons.testtrack.invalid/icon_tasks.png",
            shortDescription = "My simple task list",
            fullDescription = "One page for your day.",
            verifiedBy = "play",
        )
    private val apps =
        AppsViewModel().apply {
            setState("apps", listOf(app))
            setState("loading", false)
        }
    private lateinit var frame: Frame

    @Before
    fun page() {
        assumeTrue("set -PvideoFrames", videoFramesOn)
        ApiSession.load(compose.activity)
        Snacks.clear()
        frame = Frame(compose)
        val crews = CrewViewModel().apply { preview(emptyList()) }
        frame.show(idle = false) {
            TestTrackTheme {
                Box(Modifier.fillMaxSize()) {
                    Inset {
                        AppPage(apps, app.id, {}, {}, {}, {}, crews = crews, requests = emptyList(), requestsLoading = false, sync = sync)
                    }
                    SnackHost()
                }
            }
        }
    }

    @After fun quiet() = Snacks.clear()

    @Test
    fun see_opens_over_edit_details_and_nothing_typed_is_lost() {
        typeInEditDetails()
        answer(SyncLook(CHANGES))
        assertEquals("Play has changes", Snacks.showing?.text)
        tap("See")
        assertEquals("Update from Play", topSheet("Update from Play", "Edit details"))
        compose.onNode(hasText("Update from Play")).assertIsDisplayed()
        picture("05-see-over-edit-details")

        // The owner takes all of it: the server's new words reach the page under both sheets.
        sync.save()
        val synced = app.copy(name = "Daily Tasks & Habits", shortDescription = "Plan your day in one short list.")
        setApp(synced)
        frame.settle(1_200, idle = false)
        compose.onNode(hasText("Update from Play")).assertDoesNotExist()
        // Typed stays, even though Play's name came in under it. Untouched follows.
        field("My own name").assertIsDisplayed()
        field("Plan your day in one short list.").assertIsDisplayed()
        field("One page for your day.").assertIsDisplayed()
        picture("06-edit-details-after-sync")
    }

    @Test
    fun mark_it_live_asks_over_edit_details() {
        typeInEditDetails()
        answer(SyncLook(emptyList(), nowPublic = true))
        tap("Mark it live")
        assertEquals("Mark Daily Tasks live?", topSheet("Mark Daily Tasks live?", "Edit details"))
        field("My own name").assertExists()
        picture("07-mark-live-over-edit-details")
    }

    @Test
    fun a_snack_under_a_dialog_waits_for_it_to_close() {
        answer(SyncLook(CHANGES))
        focus(false)
        frame.settle(20_000, idle = false)
        assertEquals("Play has changes", Snacks.showing?.text)
        focus(true)
        frame.settle(12_000, idle = false)
        assertNull(Snacks.showing)
        // Gone, and the icon still leads to them.
        sync.check(app.id)
        frame.settle(1_200, idle = false)
        compose.onNode(hasText("Update from Play")).assertIsDisplayed()
    }

    @Test
    fun a_snack_in_the_sheet_in_front_runs_out_as_ever() {
        typeInEditDetails()
        focus(false)
        focus(true, windowRoots().last())
        answer(SyncLook(CHANGES))
        assertEquals("Play has changes", Snacks.showing?.text)
        frame.settle(12_000, idle = false)
        assertNull(Snacks.showing)
    }

    private fun typeInEditDetails() {
        // The name on the page is its own button.
        tap("Daily Tasks")
        field("Daily Tasks").performTextReplacement("My own name")
        frame.settle(400, idle = false)
    }

    /** What Play said, come while something else is open on the page. */
    private fun answer(look: SyncLook) {
        sync.pageShown(app.id, clear = false)
        sync.check(app.id)
        port.look.complete(look)
        sync.deliver()
        frame.settle(1_200, idle = false)
    }

    private fun setApp(now: AppEntry) = apps.setState("apps", listOf(now))

    private fun field(text: String) = compose.onNode(hasSetTextAction() and hasText(text))

    private fun tap(text: String) {
        compose
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick) and (hasText(text) or hasAnyDescendant(hasText(text))))
            .performSemanticsAction(SemanticsActions.OnClick)
        frame.settle(1_200, idle = false)
    }

    /** [window] comes to the front, or something else does: a dialog, a sheet, the shade. Robolectric never moves the focus itself. */
    private fun focus(
        on: Boolean,
        window: View = windowRoots().first(),
    ) = compose.runOnUiThread {
        val observer = window.viewTreeObserver
        observer.javaClass
            .getDeclaredMethod("dispatchOnWindowFocusChange", Boolean::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .invoke(observer, on)
    }

    /** Which of [texts] is in the window nearest the reader. */
    private fun topSheet(vararg texts: String): String =
        texts.maxBy { text ->
            val root: RootForTest? = compose.onNode(hasText(text)).fetchSemanticsNode().root
            windowRoots().indexOf((root as ViewRootForTest).view.rootView)
        }

    private fun picture(name: String) {
        val folder = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() } ?: return
        captureScreenRoboImage(
            File(folder, "$name.png").apply { parentFile?.mkdirs() },
            RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    private companion object {
        val CHANGES =
            listOf(
                SyncChange(SyncField.NAME, "Daily Tasks", "Daily Tasks & Habits"),
                SyncChange(SyncField.SHORT, "My simple task list", "Plan your day in one short list."),
            )
    }
}
