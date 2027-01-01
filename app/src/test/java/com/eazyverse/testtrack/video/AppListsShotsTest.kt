package com.eazyverse.testtrack.video

import android.app.Application
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import com.composables.icons.lucide.BadgeCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Moon
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppCard
import com.eazyverse.testtrack.ui.AppGroupLabel
import com.eazyverse.testtrack.ui.AppHero
import com.eazyverse.testtrack.ui.AppIconSize
import com.eazyverse.testtrack.ui.AppMark
import com.eazyverse.testtrack.ui.AppRowLoading
import com.eazyverse.testtrack.ui.ChipSize
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewLobbyPhase
import com.eazyverse.testtrack.ui.CrewLobbyRow
import com.eazyverse.testtrack.ui.CrewMemberProfile
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRecordPhase
import com.eazyverse.testtrack.ui.CrewRunInstallsSheet
import com.eazyverse.testtrack.ui.CrewRunPhase
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.FeedRequestCard
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.MineCard
import com.eazyverse.testtrack.ui.PillKind
import com.eazyverse.testtrack.ui.PrivateInviteRows
import com.eazyverse.testtrack.ui.PrivateRunSection
import com.eazyverse.testtrack.ui.PrivateTestTile
import com.eazyverse.testtrack.ui.RecordPageLoading
import com.eazyverse.testtrack.ui.RowPill
import com.eazyverse.testtrack.ui.SeatAppTile
import com.eazyverse.testtrack.ui.SeatMark
import com.eazyverse.testtrack.ui.StatusChip
import com.eazyverse.testtrack.ui.Tone
import com.eazyverse.testtrack.ui.VolunteerSection
import com.eazyverse.testtrack.ui.WaitingBody
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import com.eazyverse.testtrack.video.AppListSamples as Samples

/**
 * Every place that lists apps, with the same sample apps in each, so one look shows whether they
 * are one list: light, dark, a small phone with big text, and Arabic. Written to the folder in
 * UI_SHOTS_OUT; skipped without it. The pictures of docs/design/app-lists come from here.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*AppLists*ShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h1500dp-port-320dpi", application = Application::class)
abstract class AppListsShots(
    private val look: String,
    private val dark: Boolean = false,
    private val scale: Float = 1f,
    private val translated: Boolean = false,
) {
    private val words = EnglishWords()

    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) = RuntimeEnvironment.setFontScale(scale)
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        ApiSession.load(compose.activity)
        if (translated) Words.source = AppWords(compose.activity)
        SampleIcons.putOnPhone(compose.activity)
    }

    // ------------------------------------------------------------------ the places

    @Test
    fun open() {
        val vm = CrewViewModel().apply { preview(emptyList(), open = Samples.filling, tab = CrewPhase.OPEN) }
        shot("01-open") {
            TabShell(MainTab.GROUPS) {
                CrewOpenTab(
                    vm,
                    Samples.actions,
                    CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true)),
                    VolunteerSection(listOf(Samples.spot)),
                )
            }
        }
    }

    @Test
    fun cards() =
        shot("02-cards") {
            Listed {
                CrewLobbyRow(Samples.lobby) {}
                CrewLobbyRow(
                    Samples.lobby.copy(name = "Crew 62", size = 15, seats = Samples.lobby.seats.take(9), filled = 9, taken = 10),
                ) {}
                CrewListRow(Samples.running) {}
                CrewListRow(Samples.runningNew) {}
            }
        }

    @Test fun lobby() = shot("03-lobby") { Inset { CrewLobbyPhase(Samples.lobbyPage, Samples.actions) } }

    @Test
    @Config(qualifiers = "+h2500dp")
    fun run() = shot("04-run") { Inset { CrewRunPhase(Samples.runPage, Samples.actions) } }

    @Test
    fun installsSheet() =
        shot("05-installs-sheet") {
            CrewRunInstallsSheet(Samples.runPage.apps.take(3), listOf(Samples.runPage), Samples.actions) {}
        }

    @Test
    fun privateTests() =
        shot("06-private") {
            Listed {
                PrivateInviteRows(listOf(Samples.privateInvite), {})
                val section = PrivateRunSection(Samples.privateTests, isInstalled = { it != Samples.privateTests[1].packageName })
                Samples.privateTests.forEach { PrivateTestTile(it, section) }
            }
        }

    @Test
    @Config(qualifiers = "+h2000dp")
    fun uninstall() =
        shot("07-uninstall") {
            Inset {
                CrewRecordPhase(
                    Samples.finished,
                    Samples.record,
                    failed = false,
                    busy = null,
                    onRetry = {},
                    onAnswer = {},
                    onClaim = {},
                    onMembers = {},
                    installed = { it !in Samples.uninstalled },
                    run = Samples.uninstalling,
                    now = Instant.parse("2026-11-20T10:00:00Z"),
                )
            }
        }

    @Test
    fun seat() =
        shot("08-take-a-seat") {
            Listed {
                val (ready, todo, busy, wait) = Samples.mine
                SeatAppTile(ready, "Ready for a seat", SeatMark.READY, blocked = false)
                SeatAppTile(todo, "Not checked on Google Play yet", SeatMark.TODO, blocked = false)
                AppGroupLabel(tr(R.string.seat_sheet_blocked))
                SeatAppTile(busy, "Already in Crew 64", SeatMark.LOCK, blocked = true)
                SeatAppTile(wait, "Waiting for Google Play", SeatMark.WAIT, blocked = true)
            }
        }

    @Test
    fun myApps() = shot("09-my-apps") { Listed { Samples.mine.forEach { AppCard(it) {} } } }

    @Test
    fun circle() =
        shot("10-circle") {
            Listed {
                CircleSamples.feed.forEach { FeedRequestCard(it) {} }
                FeedRequestCard(CircleSamples.habit.copy(id = "full", fullNow = true, slotsOpen = 0)) {}
                Samples.reviews.forEach { MineCard(it, {}, Samples.NOW) }
            }
        }

    @Test
    fun toCheck() =
        shot("11-to-check") {
            Inset {
                WaitingBody(
                    listOf(
                        CircleSamples.weatherCheck(System.currentTimeMillis()),
                        CircleSamples.weatherCheck(System.currentTimeMillis()).copy(
                            id = "check-2",
                            appName = Samples.LONG,
                            packageName = Samples.pkg(12),
                            icon = "",
                        ),
                    ),
                )
            }
        }

    @Test fun member() = shot("12-member") { CrewMemberProfile(Samples.member) {} }

    @Test
    fun loading() =
        shot("13-loading") {
            Column(Modifier.fillMaxSize().padding(top = 40.dp)) {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppRowLoading(end = 70.dp)
                    AppRowLoading(name = 110.dp, note = 120.dp)
                }
                RecordPageLoading()
            }
        }

    /** One of each kind of picture an app can have, at every size it is drawn at. */
    @Test
    fun icons() =
        shot("14-icons") {
            Listed {
                Samples.SIZES.map { it.dp }.forEach { size ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // A package of its own per size: the test phone hands out one shared drawable, which two sizes cannot draw at once.
                        Samples.kinds.take(if (size > 80.dp) 3 else 5 + (60 - size.value.toInt()) / 10).forEach { (pkg, name, icon) ->
                            AppMark("$pkg.at${size.value.toInt()}", name, icon, size = size)
                        }
                    }
                }
            }
        }

    /** The app at the top of its own page, with the two chips that must never be cut. */
    @Test
    fun hero() =
        shot("15-hero") {
            Listed {
                val app = Samples.mine.first()
                AppHero(
                    name = app.name,
                    pkg = app.pkg,
                    live = false,
                    onChangeIcon = null,
                    icon = { AppMark(app.pkg, app.name, app.icon, size = AppIconSize.Hero) },
                    chips = { StatusChip(tr(R.string.apps_verified_play), Tone.OK, Lucide.BadgeCheck, size = ChipSize.FACT) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(tr(R.string.lobby_not_opened_tonight), Tone.QUIET, Lucide.Moon, Modifier.weight(1f, fill = false))
                    RowPill(tr(R.string.run_tools_notify), PillKind.SOFT) {}
                }
            }
        }

    // ------------------------------------------------------------------ drawing them

    @Composable
    private fun Listed(content: @Composable () -> Unit) {
        Inset {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }

    private fun shot(
        name: String,
        page: @Composable () -> Unit,
    ) {
        val frame = Frame(compose)
        frame.show(idle = false) {
            SampleIcons.answerCoil()
            TestTrackTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().exchangeBackground()) { page() }
                }
            }
        }
        // Installed icons are read on a real background thread, so real time passes too.
        repeat(4) {
            Thread.sleep(80)
            frame.settle(400, idle = false)
        }
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name-$look.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

class AppListsLightShotsTest : AppListsShots("light")

class AppListsDarkShotsTest : AppListsShots("dark", dark = true)

@Config(qualifiers = "w360dp-h1700dp-port-320dpi")
class AppListsSmallShotsTest : AppListsShots("small", scale = 1.3f)

/** The biggest text Android offers, on a small phone: nothing may be cut. */
@Config(qualifiers = "w360dp-h2000dp-port-320dpi")
class AppListsHugeShotsTest : AppListsShots("huge", scale = 2f)

/** Long words on a small phone at the usual text size. */
@Config(qualifiers = "ru-w360dp-h1700dp-port-320dpi")
class AppListsRussianShotsTest : AppListsShots("russian", translated = true)

@Config(qualifiers = "ar-ldrtl-w411dp-h1500dp-port-320dpi")
class AppListsArabicShotsTest : AppListsShots("arabic", translated = true)

/** App pictures of every shape: adaptive and round ones on the phone, square, rounded and round ones from Play. */
internal object SampleIcons {
    private const val PX = 432

    /** A mark in the middle of an icon, drawn as an app's own artwork would be. */
    private fun mark(
        ground: Int?,
        ink: Int,
        round: Boolean,
        reach: Float,
    ): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(PX, PX, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val c = PX / 2f
        if (ground != null) {
            paint.color = ground
            if (round) canvas.drawCircle(c, c, c * 0.92f, paint) else canvas.drawRect(0f, 0f, PX.toFloat(), PX.toFloat(), paint)
        }
        paint.color = ink
        canvas.drawCircle(c, c, c * reach, paint)
        paint.color = ground ?: android.graphics.Color.WHITE
        canvas.drawRect(c - c * reach * 0.6f, c - 12f, c + c * reach * 0.6f, c + 12f, paint)
        return bitmap
    }

    fun putOnPhone(activity: ComponentActivity) {
        val phone = shadowOf(activity.packageManager)
        val res = activity.resources

        fun adaptive(
            ground: Int,
            ink: Int,
        ): Drawable = AdaptiveIconDrawable(ColorDrawable(ground), BitmapDrawable(res, mark(null, ink, false, 0.3f)))

        fun round(
            ground: Int,
            ink: Int,
        ): Drawable = BitmapDrawable(res, mark(ground, ink, true, 0.4f))

        mapOf<String, () -> Drawable>(
            Samples.pkg(1) to { adaptive(0xFF1F6FEB.toInt(), android.graphics.Color.WHITE) },
            Samples.pkg(4) to { adaptive(0xFFFFFFFF.toInt(), 0xFFE4572E.toInt()) },
            Samples.pkg(5) to { round(0xFF2A9D8F.toInt(), android.graphics.Color.WHITE) },
            Samples.pkg(7) to { round(0xFF6C4AB6.toInt(), 0xFFFFD166.toInt()) },
        ).forEach { (pkg, make) ->
            phone.setApplicationIcon(pkg, make())
            Samples.SIZES.forEach { phone.setApplicationIcon("$pkg.at$it", make()) }
        }
    }

    private val made =
        mapOf(
            "round.png" to { mark(0xFFB83280.toInt(), android.graphics.Color.WHITE, true, 0.45f) },
            "loose.png" to { mark(null, 0xFF0F766E.toInt(), false, 0.55f) },
            "white.png" to { mark(android.graphics.Color.WHITE, 0xFF1F6FEB.toInt(), false, 0.45f) },
        )

    /** The shapes above by address, and the store art for the rest. */
    @Composable
    fun answerCoil() {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.remember {
            ImageLoader
                .Builder(context)
                .components {
                    add(
                        Interceptor { chain ->
                            val name = "${chain.request.data}".substringAfterLast('/')
                            val bitmap =
                                made[name]?.invoke()
                                    ?: FrameImages.file(chain.request.data)?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
                                    ?: error("No local image for ${chain.request.data}")
                            val shaped =
                                chain.request.transformations.fold(bitmap) { now, step -> step.transform(now, chain.size) }
                            SuccessResult(BitmapDrawable(context.resources, shaped), chain.request, DataSource.DISK) as ImageResult
                        },
                    )
                }.build()
                .also { Coil.setImageLoader(it) }
        }
    }
}
