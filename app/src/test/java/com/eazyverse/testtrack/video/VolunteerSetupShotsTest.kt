package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.CantStart
import com.eazyverse.testtrack.domain.GroupCheck
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.SetupView
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.CantStartSheet
import com.eazyverse.testtrack.ui.CrewActions
import com.eazyverse.testtrack.ui.CrewGuide
import com.eazyverse.testtrack.ui.CrewJoinState
import com.eazyverse.testtrack.ui.CrewListRow
import com.eazyverse.testtrack.ui.CrewMembersBody
import com.eazyverse.testtrack.ui.CrewOpenTab
import com.eazyverse.testtrack.ui.CrewPhase
import com.eazyverse.testtrack.ui.CrewRunAppTile
import com.eazyverse.testtrack.ui.CrewRunPhase
import com.eazyverse.testtrack.ui.CrewViewModel
import com.eazyverse.testtrack.ui.GiveBackAsk
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.SetupReportSheet
import com.eazyverse.testtrack.ui.VolunteerDealSheet
import com.eazyverse.testtrack.ui.VolunteerSection
import com.eazyverse.testtrack.ui.VolunteerSetupBody
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.video.VolunteerSetupSamples.app
import com.eazyverse.testtrack.viewmodel.SpotState
import com.eazyverse.testtrack.viewmodel.StartRefusal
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
import java.time.Duration
import com.eazyverse.testtrack.video.AppListSamples as Apps
import com.eazyverse.testtrack.video.VolunteerSetupSamples as Setup

/**
 * A volunteer's setup in every state it has, from the Open tab to the first night. The main ones are
 * drawn in the other looks too. The pictures of docs/design/volunteer-setup/built.html come from here.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*VolunteerSetup*ShotsTest*"
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h915dp-port-320dpi", application = Application::class)
abstract class VolunteerSetupShots(
    private val look: String,
    private val dark: Boolean = false,
    private val scale: Float = 1f,
    private val translated: Boolean = false,
    /** Only the pictures worth seeing in every look. */
    private val mainOnly: Boolean = true,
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

    // ------------------------------------------------------------------ the deal

    @Test fun dealDepends() = shot("01-deal-depends", main = true) { Deal(Setup.dependsSpot, needsGroup = true) }

    @Test fun dealCounts() = shot("02-deal-counts") { Deal(Setup.spot) }

    @Test fun dealOptional() = shot("03-deal-optional") { Deal(Setup.optionalSpot) }

    @Test fun dealMorning() = shot("04-deal-until-morning") { Deal(Setup.lateSpot) }

    @Test fun dealTomorrow() = shot("05-deal-tomorrow") { Deal(Setup.tomorrowSpot) }

    // ------------------------------------------------------------------ the setup

    @Test
    fun group() =
        shot("06-join-the-group") {
            Page(Setup.view(0, Setup.setup.copy(groupCheck = GroupCheck.MISSING, missingGroups = Setup.setup.groups)))
        }

    @Test
    fun groupNotYet() =
        shot("07-not-in-the-group") {
            Page(
                Setup
                    .view(0, Setup.setup.copy(groupCheck = GroupCheck.MISSING, missingGroups = Setup.setup.groups))
                    .copy(groupTried = true),
            )
        }

    @Test fun install() = shot("08-install", main = true) { Page(Setup.view(9)) }

    /** Won't install, reported, added and not from Play, in one list. */
    @Test
    fun rows() =
        shot("09-rows", main = true) {
            val setup = Setup.setup.app(9) { copy(added = true) }.app(10) { copy(reported = true) }
            val seats = setup.apps
            Page(
                Setup.view(9, setup).let {
                    it.copy(tried = setOf(seats[11].seatId), phone = it.phone + (seats[12].packageName to PhoneCopy.SIDELOADED))
                },
            )
        }

    @Test fun hurry() = shot("10-hurry") { Page(Setup.view(11, Setup.setup.copy(endsAt = Setup.now + Duration.ofMinutes(42)))) }

    @Test fun offline() = shot("11-offline") { Page(Setup.view(9).copy(offline = true)) }

    @Test
    fun google() = shot("12-google-away") { Page(Setup.view(14, Setup.setup.copy(paused = true, groupCheck = GroupCheck.UNREACHABLE))) }

    @Test fun finishing() = shot("13-all-installed") { Page(Setup.view(14).copy(checking = true)) }

    @Test
    fun notCounted() =
        shot("14-not-counted") {
            val view = Setup.view(14)
            val last = view.setup.apps.last()
            Page(view.copy(setup = view.setup.app(13) { copy(installed = false) }, tried = setOf(last.seatId)))
        }

    @Test fun otherPhone() = shot("15-other-phone") { Page(Setup.view(0).copy(otherPhone = true)) }

    @Test fun loading() = shot("16-loading") { Inset { VolunteerSetupBody(null) } }

    // ------------------------------------------------------------------ the sheets over it

    @Test
    fun report() =
        shot("17-report", main = true) {
            Page(Setup.view(9))
            SetupReportSheet("Pixel Weather", last = true, busy = false, onSend = { _, _, _ -> }, onDismiss = {})
        }

    @Test
    fun giveBack() =
        shot("18-give-back") {
            Page(Setup.view(9))
            GiveBackAsk(Setup.setup.copy(giveBackWait = Setup.now + Duration.ofHours(20)), false, {}, {})
        }

    // ------------------------------------------------------------------ the ends

    @Test fun joined() = shot("19-joined", main = true) { Page(Setup.over(SetupState.JOINED, installed = 14)) }

    @Test
    fun joinedOptional() =
        shot("20-joined-optional", main = true) {
            val over = Setup.over(SetupState.JOINED, installed = 14)
            Page(over.copy(setup = over.setup.copy(firstOptional = true, firstOwedBefore = null)))
        }

    @Test fun expired() = shot("21-time-ran-out", main = true) { Page(Setup.over(SetupState.EXPIRED)) }

    @Test
    fun expiredWait() = shot("22-time-ran-out-wait") { Page(Setup.over(SetupState.EXPIRED, retryIn = 20.0)) }

    @Test
    fun unfit() =
        shot("23-unfit") {
            val over = Setup.over(SetupState.UNFIT)
            Page(over.copy(setup = over.setup.copy(apps = over.setup.apps.mapIndexed { i, app -> app.copy(reported = i > 9) })))
        }

    @Test fun closed() = shot("24-spot-closed") { Page(Setup.over(SetupState.RELEASED, "place_closed")) }

    @Test fun crewEnded() = shot("25-crew-ended") { Page(Setup.over(SetupState.RELEASED, "crew_ended", installed = 0)) }

    @Test fun googleDown() = shot("26-google-too-long") { Page(Setup.over(SetupState.RELEASED, "google_down", installed = 0)) }

    @Test fun unknownEnd() = shot("27-any-other-end") { Page(Setup.over(SetupState.RELEASED, "something_new", installed = 0)) }

    @Test fun gaveBack() = shot("28-gave-back") { Page(Setup.over(SetupState.GIVEN_BACK, retryIn = 30.0, all = true)) }

    // ------------------------------------------------------------------ why it can't start

    @Test
    fun cantTaken() = shot("29-spot-taken") { Refused(StartRefusal("Crew 65", CantStart.NO_ROOM)) }

    @Test
    fun cantTwo() = shot("30-one-at-a-time") { Refused(StartRefusal("Crew 65", CantStart.SETTING_UP, setupId = "s")) }

    @Test
    fun cantWait() = shot("31-opens-later") { Refused(StartRefusal("Crew 65", CantStart.WAIT_CREW, Setup.now + Duration.ofHours(20))) }

    // ------------------------------------------------------------------ the crew tab

    @Test
    fun openTab() =
        openTabShot(
            "32-open-tab",
            VolunteerSection(
                Setup.spots.map { if (it.crewId == "crew-65") it.copy(state = SpotState.SETTING_UP) else it },
                setup = Setup.open,
                setupView = Setup.view(9),
            ),
            main = true,
        )

    private val joined = Setup.spot.copy(crewId = "crew-60", name = "Crew 60", day = 11, firstNight = 8, state = SpotState.VOLUNTEERING)

    /** The pictures of docs/design/card-and-settings. */
    @Test fun openJoined() = openTabShot("open-joined", VolunteerSection(listOf(joined, Setup.spot)), main = true)

    @Test
    fun openSetup() =
        openTabShot(
            "open-setup",
            VolunteerSection(
                listOf(Setup.spot.copy(state = SpotState.SETTING_UP), joined),
                setup = Setup.open,
                setupView = Setup.view(9),
            ),
        )

    @Test fun openJoinedOnly() = openTabShot("open-joined-only", VolunteerSection(listOf(joined)))

    @Test fun openTabBefore() = openTabShot("33-open-tab-before", VolunteerSection(Setup.spots))

    @Test
    fun openTabWait() = openTabShot("34-open-tab-wait-all", VolunteerSection(Setup.waiting, waitUntil = Setup.now + Duration.ofDays(4)))

    @Test
    fun runTile() =
        shot("35-run-tile") {
            Listed {
                CrewListRow(Setup.optionalCrew) {}
                CrewListRow(Setup.optionalCrew.copy(optional = Setup.optionalCrew.optional.map { it.copy(done = true) })) {}
            }
        }

    @Test
    fun runPage() = shot("36-run-page-optional", main = true) { Inset { CrewRunPhase(Setup.optionalCrew, Apps.actions) } }

    /** Night two: an app that would not install is asked for again, with the report one tap away. */
    @Test
    fun reportedBefore() =
        shot("38-reported-before", main = true) {
            val crew = Setup.optionalCrew
            val missing = crew.optional[0].packageName
            val actions = CrewActions({}, {}, {}, {}, {}, {}, isInstalled = { it != missing }, localVersion = { 1L })
            Listed {
                crew.optional.take(2).forEach { app ->
                    val seat = crew.seats.first { it.id == app.id }
                    CrewRunAppTile(app.copy(reportedEarlier = true), seat, actions, {}, volunteer = true, canReport = true)
                }
            }
        }

    @Test
    fun testers() =
        shot("37-testers", main = true) {
            Inset { CrewMembersBody(Setup.testersCrew, Setup.nights, null, false, {}, {}) }
        }

    // ------------------------------------------------------------------ drawing them

    @Composable
    private fun Page(view: SetupView) = Inset { VolunteerSetupBody(view) }

    @Composable
    private fun Deal(
        spot: VolunteerSpot,
        needsGroup: Boolean = false,
    ) = VolunteerDealSheet(spot, needsGroup, busy = false, onStart = {}, onDismiss = {})

    @Composable
    private fun Refused(why: StartRefusal) = CantStartSheet(why, {}, {}, {})

    private fun openTabShot(
        name: String,
        section: VolunteerSection,
        main: Boolean = false,
    ) {
        val vm = CrewViewModel().apply { preview(emptyList(), open = Apps.filling.copy(name = "Crew 68"), tab = CrewPhase.OPEN) }
        shot(name, main) {
            TabShell(MainTab.GROUPS) {
                CrewOpenTab(
                    vm,
                    Apps.actions,
                    CrewGuide(CrewJoinState(member = true, closedApp = true, tix = 150, permissions = true)),
                    section,
                )
            }
        }
    }

    @Composable
    private fun Listed(content: @Composable () -> Unit) {
        Inset { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }
    }

    private fun shot(
        name: String,
        main: Boolean = false,
        page: @Composable () -> Unit,
    ) {
        assumeTrue("only the main pictures in this look", main || !mainOnly)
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

class VolunteerSetupLightShotsTest : VolunteerSetupShots("light", mainOnly = false)

class VolunteerSetupDarkShotsTest : VolunteerSetupShots("dark", dark = true)

/** A small phone with big text. */
@Config(qualifiers = "w360dp-h740dp-port-320dpi")
class VolunteerSetupSmallShotsTest : VolunteerSetupShots("small", scale = 1.5f)

/** The biggest text Android offers, tall enough to see where everything goes. */
@Config(qualifiers = "w360dp-h1900dp-port-320dpi")
class VolunteerSetupHugeShotsTest : VolunteerSetupShots("huge", scale = 2f)

@Config(qualifiers = "ar-ldrtl-w411dp-h915dp-port-320dpi")
class VolunteerSetupArabicShotsTest : VolunteerSetupShots("arabic", translated = true)

/** Long words on a small phone. */
@Config(qualifiers = "ru-w360dp-h915dp-port-320dpi")
class VolunteerSetupRussianShotsTest : VolunteerSetupShots("russian", translated = true)
