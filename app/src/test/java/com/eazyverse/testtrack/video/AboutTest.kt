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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.ui.AboutScreen
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val ASK = "Tell us what could be better"

/**
 * The About page: where each star and link goes, and, into the folder in UI_SHOTS_OUT, its pictures.
 * Run with -PvideoFrames.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-xxhdpi", application = Application::class)
class AboutTest {
    private val words = EnglishWords()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun the_fifth_star_opens_play_by_name() {
        open()
        compose.onNodeWithContentDescription("5 stars").performClick()
        assertPlay(sent(), "market://details?id=com.eazyverse.testtrack")
        compose.onNodeWithText(ASK).assertDoesNotExist()
    }

    @Test
    fun a_lower_star_asks_first_and_then_opens_the_mail() {
        open()
        compose.onNodeWithContentDescription("4 stars").performClick()
        compose.onNodeWithText(ASK).assertIsDisplayed()
        compose.onNodeWithText("Never").assertDoesNotExist()
        assertNull(sent())
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText(ASK).assertDoesNotExist()
        assertNull(sent())

        compose.onNodeWithContentDescription("2 stars").performClick()
        compose.onNodeWithText("Send feedback").performClick()
        assertEquals("mailto:hello@eazyverse.com", mailed()?.dataString)
        compose.onNodeWithText(ASK).assertDoesNotExist()
    }

    @Test
    fun with_no_mail_app_every_star_opens_play() {
        open(mailApp = false)
        compose.onNodeWithContentDescription("1 star").performClick()
        assertPlay(sent(), "market://details?id=com.eazyverse.testtrack")
        compose.onNodeWithText(ASK).assertDoesNotExist()
    }

    @Test
    fun every_link_goes_where_it_says() {
        open()
        listOf(
            "WhatsApp" to "https://eazyverse.com/testtrack/community/whatsapp",
            "Telegram" to "https://eazyverse.com/testtrack/community/telegram",
            "Facebook" to "https://eazyverse.com/testtrack/community/facebook",
            "GitHub" to "https://github.com/almasumdev/testtrack",
            "Nurullah Al-Masum" to "https://almasum.dev",
            "eazyverse.com" to "https://eazyverse.com",
            "Privacy" to "https://eazyverse.com/apps/testtrack/privacy",
            "Terms" to "https://eazyverse.com/terms",
        ).forEach { (name, url) ->
            tap(name)
            assertEquals(name, url, sent()?.dataString)
        }
        tap("More apps on Google Play")
        assertPlay(sent(), "market://dev?id=5795337481821127926")
        tap("Start a project")
        assertEquals("A project, from TestTrack", mailed()?.getStringExtra(Intent.EXTRA_SUBJECT))
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    fun a_community_link_is_a_whole_touch_target_at_large_text() {
        open(scale = 2f)
        listOf("WhatsApp", "Telegram", "Facebook", "GitHub").forEach {
            compose
                .onNodeWithText(it)
                .performScrollTo()
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun light() = shot("about-light")

    @Test
    @Config(qualifiers = Phone.QUALIFIERS)
    fun dark() = shot("about-dark", dark = true)

    @Test
    @Config(qualifiers = "w360dp-h2000dp-port-xhdpi")
    fun large_text() = shot("about-text-200", scale = 2f)

    @Test
    @Config(qualifiers = "w320dp-h568dp-port-xhdpi")
    fun small_phone() = shot("about-small")

    private fun shot(
        name: String,
        dark: Boolean = false,
        scale: Float = 1f,
    ) {
        val folder = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }
        assumeTrue("set UI_SHOTS_OUT", folder != null)
        open(dark = dark, scale = scale)
        val file = File(requireNotNull(folder), "$name.png").apply { parentFile?.mkdirs() }
        captureScreenRoboImage(file, RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun open(
        mailApp: Boolean = true,
        dark: Boolean = false,
        scale: Float = 1f,
    ) {
        if (mailApp) addMailApp()
        val frame = Frame(compose)
        frame.show {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                TestTrackTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize().exchangeBackground()) { Inset { AboutScreen(onBack = {}) } }
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = true
    }

    /** A kit button joins its icon to its first word, so its text is more than the label. */
    private fun tap(text: String) {
        compose.onNodeWithText(text, substring = true).performScrollTo().performClick()
    }

    /** What the page has just handed to another app, if anything. */
    private fun sent(): Intent? {
        compose.waitForIdle()
        return shadowOf(compose.activity).nextStartedActivity
    }

    /** The mail behind the chooser. */
    @Suppress("DEPRECATION")
    private fun mailed(): Intent? = sent()?.getParcelableExtra(Intent.EXTRA_INTENT)

    private fun assertPlay(
        intent: Intent?,
        url: String,
    ) {
        assertEquals(url, intent?.dataString)
        assertEquals("com.android.vending", intent?.`package`)
    }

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
