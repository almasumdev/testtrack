package com.eazyverse.testtrack.video

import android.app.Application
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.domain.HowToVideo
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.ui.HowToBody
import com.eazyverse.testtrack.ui.HowToTopic
import com.eazyverse.testtrack.ui.HowToTopicBody
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.SettingsView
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.imageio.ImageIO

private const val NORMAL = "w360dp-h2000dp-port-xxhdpi"
private const val SMALL = "w320dp-h2400dp-port-xxhdpi"

/**
 * The settings on the You page, and How to use: its list and its topics, each whole.
 * Written to the folder in UI_SHOTS_OUT; skipped without it. Run with -PvideoFrames.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = NORMAL, application = Application::class)
class HowToShotsTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() = assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)

    @Test fun settings() = shot("settings-light", foot = "v2.") { You() }

    @Test fun settingsDark() = shot("settings-dark", foot = "v2.", dark = true) { You(ThemeMode.DARK) }

    @Test fun settingsSignedOut() = shot("settings-signed-out", foot = "v2.") { You(signedOut = true) }

    @Test fun list() = shot("howto-list-light", LAST) { Topics() }

    @Test fun listDark() = shot("howto-list-dark", LAST, dark = true) { Topics() }

    @Test fun listBig() = shot("howto-list-big", LAST, scale = 1.5f) { Topics() }

    @Test
    @Config(qualifiers = SMALL)
    fun listSmall() = shot("howto-list-320", LAST) { Topics() }

    @Test fun listRtl() = shot("howto-list-rtl", LAST, rtl = true) { Topics() }

    @Test fun video() = shot("howto-topic-video", "see posts") { Topic(HowToTopic.JOIN_GROUP) }

    @Test fun videoDark() = shot("howto-topic-video-dark", "once every seat", dark = true) { Topic(HowToTopic.TAKE_SEAT) }

    @Test fun noVideo() = shot("howto-topic-no-video", "and you're out") { Topic(HowToTopic.VOLUNTEER) }

    @Test fun offline() = shot("howto-topic-offline", "see posts") { Topic(HowToTopic.JOIN_GROUP, online = false) }

    @Test
    @Config(qualifiers = SMALL)
    fun small() = shot("howto-topic-320-big", "come back", scale = 1.5f) { Topic(HowToTopic.ASK) }

    @Composable
    private fun You(
        mode: ThemeMode = ThemeMode.SYSTEM,
        signedOut: Boolean = false,
    ) = MeBody(
        profile = Sam.takeUnless { signedOut },
        signedOut = signedOut,
        settings =
            SettingsView(
                mode = mode,
                group = true,
                notifications = true,
                invite = inviteRow(100, 60),
                mailable = canMail(LocalContext.current),
            ),
    )

    @Composable
    private fun Topics() = HowToBody(HowToVideo.Default, onTopic = {}, onBack = {})

    @Composable
    private fun Topic(
        topic: HowToTopic,
        online: Boolean = true,
    ) = HowToTopicBody(topic, HowToVideo.Default.parts[topic.id], online, onWatch = {}, onBack = {})

    /** Draws [page] and keeps it down to the text [foot]. */
    private fun shot(
        name: String,
        foot: String,
        dark: Boolean = false,
        scale: Float = 1f,
        rtl: Boolean = false,
        page: @Composable () -> Unit,
    ) {
        compose.activity.addMailApp()
        val frame = Frame(compose)
        frame.show(idle = false) {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, scale),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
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
        val height = (end.toInt() + 96).coerceAtMost(image.height)
        ImageIO.write(image.getSubimage(0, 0, image.width, height), "png", File(folder, "$name.png"))
        raw.delete()
    }
}

private const val LAST = "I missed a night"
