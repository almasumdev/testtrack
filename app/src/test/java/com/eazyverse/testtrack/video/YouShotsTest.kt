package com.eazyverse.testtrack.video

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.ui.BlockedMembersBody
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.SettingsView
import com.eazyverse.testtrack.ui.UpdateOffer
import com.eazyverse.testtrack.ui.canMail
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.ThemeMode
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.imageio.ImageIO

private const val NORMAL = "w360dp-h2000dp-port-xxhdpi"
private const val SMALL = "w320dp-h4000dp-port-xxhdpi"

/**
 * The You page as a phone shows it, over the dock, then whole in its other states, and one other page
 * under the shared bar.
 * Written to the folder in UI_SHOTS_OUT; skipped without it. Run with -PvideoFrames.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = NORMAL, application = Application::class)
class YouShotsTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)

    private val set = SettingsView(group = true, notifications = true, invite = inviteRow(100, 60))

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun top() = phone("you-top") { You(set) }

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun end() = phone("you-end", toEnd = true) { You(set) }

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun signedOut() = phone("you-out") { You(set, signedOut = true) }

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun dark() = phone("you-dark", dark = true) { You(set.copy(mode = ThemeMode.DARK)) }

    @Test fun needsYou() =
        shot("you-needs") {
            You(set.copy(group = false, notifications = false), UpdateOffer(UpdateOffer.State.AVAILABLE, "2.7.27"))
        }

    @Test fun downloading() =
        shot("you-downloading") {
            You(set, UpdateOffer(UpdateOffer.State.DOWNLOADING, "2.7.27", progress = .45f))
        }

    @Test
    @Config(qualifiers = SMALL)
    fun small() =
        shot("you-big", scale = 2f) {
            You(set.copy(group = false, notifications = false), UpdateOffer(UpdateOffer.State.READY, "2.7.27"))
        }

    /** The same bar on a page that was there before. */
    @Test fun bar() =
        shot("built-bar-blocked", foot = "A member you block") {
            BlockedMembersBody(emptyList(), failed = null, busy = null, onUnblock = {}, onRetry = {}, onBack = {})
        }

    @Composable
    private fun You(
        view: SettingsView,
        update: UpdateOffer? = null,
        signedOut: Boolean = false,
    ) = MeBody(
        profile = Sam.takeUnless { signedOut },
        signedOut = signedOut,
        settings = view.copy(mailable = canMail(LocalContext.current)),
        update = update,
    )

    /** The whole phone: the header over [page] and the dock under it, with [toEnd] its list run to the end. */
    private fun phone(
        name: String,
        dark: Boolean = false,
        toEnd: Boolean = false,
        page: @Composable () -> Unit,
    ) {
        addMailApp()
        val frame = Frame(compose)
        frame.show(idle = false) {
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { TabShell(MainTab.PROFILE, page = page) }
                }
            }
        }
        frame.settle(800, idle = false)
        if (toEnd) {
            repeat(3) {
                compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
                frame.settle(800, idle = false)
            }
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    /** Draws [page] and keeps it down to the text [foot], or the version at the foot of You. */
    private fun shot(
        name: String,
        dark: Boolean = false,
        scale: Float = 1f,
        foot: String = "v2.",
        page: @Composable () -> Unit,
    ) {
        addMailApp()
        val frame = Frame(compose)
        frame.show(idle = false) {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                TestTrackTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().exchangeBackground()) { Inset(page) }
                    }
                }
            }
        }
        frame.settle(800, idle = false)
        val end = compose.onNode(hasText(foot, substring = true)).screenBounds().bottom
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        val raw = File(folder, "$name.raw.png")
        captureScreenRoboImage(raw, RoborazziOptions(taskType = RoborazziTaskType.Record))
        val image = ImageIO.read(raw)
        val height = (end.toInt() + 72).coerceAtMost(image.height)
        ImageIO.write(image.getSubimage(0, 0, image.width, height), "png", File(folder, "$name.png"))
        raw.delete()
    }

    /** Without one the Send feedback row is left out, as on a phone with no mail app. */
    private fun addMailApp() {
        val mail = ComponentName("com.example.mail", "com.example.mail.Compose")
        shadowOf(compose.activity.packageManager).apply {
            addActivityIfNotPresent(mail)
            addIntentFilterForActivity(
                mail,
                IntentFilter(Intent.ACTION_SENDTO).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    addDataScheme("mailto")
                },
            )
        }
    }
}

/** Whose page the You tests draw. */
internal val Sam =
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
