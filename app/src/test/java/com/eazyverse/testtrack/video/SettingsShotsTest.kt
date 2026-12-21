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
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.net.ApiProfile
import com.eazyverse.testtrack.ui.BlockedMembersBody
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.SettingsBody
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

private const val NORMAL = "w360dp-h1700dp-port-xxhdpi"
private const val SMALL = "w320dp-h3400dp-port-xxhdpi"

/**
 * The Settings page, the You page that opens it, and one other page under the shared bar, each whole.
 * Written to the folder in UI_SHOTS_OUT; skipped without it. Run with -PvideoFrames.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = NORMAL, application = Application::class)
class SettingsShotsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)

    private val set = SettingsView(group = true, notifications = true, invite = inviteRow(100, 60))

    @Test fun you() = shot("built-you-light", foot = "Theme, notifications") { MeBody(profile = Sam) }

    @Test fun light() = shot("built-settings-light") { Settings(set) }

    @Test fun dark() = shot("built-settings-dark", dark = true) { Settings(set.copy(mode = ThemeMode.DARK)) }

    @Test fun signedOut() = shot("built-settings-out") { Settings(set.copy(signedOut = true)) }

    @Test fun needsYou() =
        shot("built-settings-needs") {
            Settings(set.copy(group = false, notifications = false), UpdateOffer(UpdateOffer.State.AVAILABLE, "2.7.27"))
        }

    @Test fun downloading() =
        shot("built-settings-downloading", foot = "Downloading") {
            Settings(set, UpdateOffer(UpdateOffer.State.DOWNLOADING, "2.7.27", progress = .45f))
        }

    @Test
    @Config(qualifiers = SMALL)
    fun small() =
        shot("built-settings-big", scale = 2f) {
            Settings(set.copy(group = false, notifications = false), UpdateOffer(UpdateOffer.State.READY, "2.7.27"))
        }

    /** The same bar on a page that was there before. */
    @Test fun bar() =
        shot("built-bar-blocked", foot = "A member you block") {
            BlockedMembersBody(emptyList(), failed = null, busy = null, onUnblock = {}, onRetry = {}, onBack = {})
        }

    @Composable
    private fun Settings(
        view: SettingsView,
        update: UpdateOffer? = null,
    ) = SettingsBody(view.copy(mailable = canMail(LocalContext.current)), update = update)

    /** Draws [page] and keeps it down to the text [foot], or the version at the foot of Settings. */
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

private val Sam =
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
