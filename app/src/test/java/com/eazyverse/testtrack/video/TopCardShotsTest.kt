package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.NoticeButton
import com.eazyverse.testtrack.domain.NoticeTarget
import com.eazyverse.testtrack.domain.TeamNotice
import com.eazyverse.testtrack.domain.TopCard
import com.eazyverse.testtrack.domain.VolunteerNeed
import com.eazyverse.testtrack.domain.WordSource
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AppsBody
import com.eazyverse.testtrack.ui.AskPrice
import com.eazyverse.testtrack.ui.CommunityAsk
import com.eazyverse.testtrack.ui.CommunityFace
import com.eazyverse.testtrack.ui.CrewJoinChecklist
import com.eazyverse.testtrack.ui.FakeTopCardHost
import com.eazyverse.testtrack.ui.Gutter
import com.eazyverse.testtrack.ui.JoinStep
import com.eazyverse.testtrack.ui.LocalTopCard
import com.eazyverse.testtrack.ui.LocalVolunteerOffer
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.Prop
import com.eazyverse.testtrack.ui.RobotState
import com.eazyverse.testtrack.ui.TopCardFace
import com.eazyverse.testtrack.ui.VolunteerOffer
import com.eazyverse.testtrack.ui.VolunteerRow
import com.eazyverse.testtrack.ui.VolunteerTicket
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The card at the top of the lists, the community dialog and the volunteer rows. Written to the
 * folder in UI_SHOTS_OUT; skipped without it. Shown in docs/design/cards-and-community/built.html.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*TopCardShotsTest*"
 *
 * The app has no German, so those pictures take the few words below: the longest a card has to hold.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w360dp-h800dp-port-420dpi", application = Application::class)
class TopCardShotsTest {
    private val words = EnglishWords()

    @get:Rule(order = 0)
    val look =
        object : TestWatcher() {
            override fun starting(description: Description) {
                if (description.methodName.endsWith("BigText")) RuntimeEnvironment.setFontScale(1.3f)
                if (description.methodName.startsWith("small")) {
                    RuntimeEnvironment.setQualifiers("+w320dp-h640dp")
                    RuntimeEnvironment.setFontScale(1.5f)
                }
                if (description.methodName.startsWith("small") && description.methodName.endsWith("Arabic")) {
                    RuntimeEnvironment.setQualifiers("+ar-w320dp-h640dp")
                } else if (description.methodName.endsWith("Arabic")) {
                    RuntimeEnvironment.setQualifiers("+ar-w360dp-h800dp")
                }
                when (description.methodName) {
                    "ticketRussian" -> RuntimeEnvironment.setQualifiers("+ru-w360dp-h800dp")
                    "ticketLarge" -> RuntimeEnvironment.setFontScale(1.5f)
                    "ticketNarrow" -> RuntimeEnvironment.setQualifiers("+w320dp-h640dp")
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val out: String? = System.getenv("UI_SHOTS_OUT")?.takeIf { it.isNotBlank() }

    @Before
    fun onlyWhenAsked() {
        assumeTrue("set -PvideoFrames and UI_SHOTS_OUT", videoFramesOn && out != null)
        ApiSession.load(compose.activity)
    }

    // ------------------------------------------------------------------ the samples

    private val need = VolunteerNeed(crewId = "c19", crew = "Crew 19", nights = 12, nightTix = 20, totalTix = 240)
    private val bare = TopCard.Notice(TeamNotice(id = "n2", title = "Short pause on Sunday"))
    private val notice =
        TopCard.Notice(
            TeamNotice(
                id = "n1",
                title = "Short pause on Sunday",
                text =
                    "We move to a new server on Sunday from 2:00 to 2:30 UTC. The app may not load for a few minutes. " +
                        "Everything you opened that night still counts, and no night is marked as missed because of it. " +
                        "If something looks wrong on Monday, write to us from the You tab and we will put it right.",
                button = NoticeButton("See the crews", NoticeTarget.Link("https://eazyverse.com/testtrack")),
            ),
        )

    private val arabicNotice =
        TopCard.Notice(TeamNotice("n", "توقف قصير يوم الأحد", "ننقل الخادم يوم الأحد. قد لا يفتح التطبيق لبضع دقائق."))

    // ------------------------------------------------------------------ on the tabs

    @Test fun volunteer() = circle("01-volunteer", need = need)

    @Test fun places() = circle("02-two-places", need = two)

    @Test fun notice() = circle("03-notice", notice)

    @Test
    fun noticeOpen() =
        circle("04-notice-open", notice) {
            compose.onNodeWithText("Show more").performClick()
        }

    @Test fun community() = circle("05-community", TopCard.Community)

    @Test fun noticeAndVolunteer() = circle("13-notice-and-volunteer", notice, need)

    @Test fun noCard() = circle("06-no-card", null)

    @Test
    fun emptyTab() =
        shot("07-notice-on-an-empty-tab") {
            CompositionLocalProvider(LocalTopCard provides FakeTopCardHost(bare)) {
                TabShell(MainTab.APPS) { AppsBody(apps = emptyList(), onAdd = {}) }
            }
        }

    @Test fun volunteerDark() = circle("20-volunteer-dark", need = need, dark = true)

    @Test fun noticeDark() = circle("21-notice-dark", notice, dark = true)

    @Test fun volunteerBigText() = circle("30-volunteer-big-text", need = need)

    @Test fun noticeBigText() = circle("31-notice-big-text", notice)

    // ------------------------------------------------------------------ the volunteer ticket, docs/design/card-and-settings

    private val two = need.copy(free = 2)

    @Test fun ticketLight() = circle("card-light", need = need)

    @Test fun ticketDark() = circle("card-dark", need = need, dark = true)

    @Test fun ticketTwo() = circle("card-two-spots", need = two)

    @Test
    fun ticketArabic() {
        Words.source = AppWords(compose.activity)
        circle("card-arabic", need = two)
    }

    @Test
    fun ticketRussian() {
        Words.source = AppWords(compose.activity)
        circle("card-russian", need = two)
    }

    @Test fun ticketLarge() = circle("card-text-1.5", need = two)

    @Test fun ticketNarrow() = circle("card-320dp", need = two)

    // ------------------------------------------------------------------ the dialog

    @Test fun ask() = dialog("10-community-dialog", CommunityFace.ASKED)

    @Test fun askLast() = dialog("11-community-third-time", CommunityFace.LAST)

    @Test fun askDark() = dialog("22-community-dialog-dark", CommunityFace.ASKED, dark = true)

    @Test fun askBigText() = dialog("32-community-dialog-big-text", CommunityFace.ASKED)

    @Test
    fun askArabic() {
        Words.source = AppWords(compose.activity)
        dialog("51-community-dialog-arabic", CommunityFace.ASKED)
    }

    // ------------------------------------------------------------------ where tix are short

    @Test
    fun rows() =
        shot("12-ask-and-steps") {
            Offered {
                Inset {
                    Column(Modifier.padding(Gutter), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        Column { AskPrice(reviews = 6, cost = 120, tix = 45, onOpenCircle = {}) }
                        CrewJoinChecklist(listOf(JoinStep.TIX), signedOut = false, tix = 45, onNext = {})
                    }
                }
            }
        }

    @Test
    fun emptyRun() =
        shot("13-empty-run") {
            Offered {
                TabShell(MainTab.GROUPS) {
                    RobotState(
                        Prop.Kite,
                        tr(R.string.seat_run_none_title),
                        tr(R.string.seat_run_none_line),
                        footer = { VolunteerRow(VolunteerOffer(20) {}) },
                        footerGap = 22.dp,
                    )
                }
            }
        }

    // ------------------------------------------------------------------ the smallest phone, text 1.5

    @Test fun smallCard() = circle("60-small-volunteer", need = need)

    @Test fun smallNotice() = circle("61-small-notice", notice)

    @Test fun smallAsk() = dialog("62-small-community-dialog", CommunityFace.ASKED)

    @Test
    fun smallCardArabic() {
        Words.source = AppWords(compose.activity)
        circle("63-small-volunteer-arabic", need = need)
    }

    @Test
    fun smallNoticeArabic() {
        Words.source = AppWords(compose.activity)
        circle("64-small-notice-arabic", arabicNotice)
    }

    @Test
    fun smallAskArabic() {
        Words.source = AppWords(compose.activity)
        dialog("65-small-community-dialog-arabic", CommunityFace.ASKED)
    }

    // ------------------------------------------------------------------ every card in other words

    @Test fun cards() = cards("08-cards")

    @Test fun cardsDark() = cards("23-cards-dark", dark = true)

    @Test fun cardsBigText() = cards("33-cards-big-text")

    @Test
    fun cardsGerman() {
        Words.source = German(words)
        cards("40-cards-german")
    }

    @Test
    fun cardsArabic() {
        Words.source = AppWords(compose.activity)
        cards("50-cards-arabic", arabic = true)
    }

    private fun cards(
        name: String,
        dark: Boolean = false,
        arabic: Boolean = false,
    ) = shot(name, dark) {
        val told = if (arabic) arabicNotice else notice
        Offered {
            Inset {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    VolunteerTicket(need) {}
                    VolunteerTicket(two) {}
                    TopCardFace(TopCard.Community, {}, {})
                    TopCardFace(told, {}, {})
                    VolunteerRow(VolunteerOffer(20) {})
                }
            }
        }
    }

    // ------------------------------------------------------------------ drawing them

    @Composable
    private fun Offered(page: @Composable () -> Unit) =
        CompositionLocalProvider(LocalVolunteerOffer provides VolunteerOffer(20) {}, content = page)

    private fun circle(
        name: String,
        card: TopCard? = null,
        need: VolunteerNeed? = null,
        dark: Boolean = false,
        then: () -> Unit = {},
    ) {
        val feed = feedWith(compose.activity, CircleSamples.feed)
        shot(name, dark, then) {
            CompositionLocalProvider(LocalTopCard provides FakeTopCardHost(card, need)) { CircleShell(feed) }
        }
    }

    private fun dialog(
        name: String,
        face: CommunityFace,
        dark: Boolean = false,
    ) = shot(name, dark) {
        TabShell(MainTab.CIRCLE) {}
        CommunityAsk(face, {}, {}, {})
    }

    private fun shot(
        name: String,
        dark: Boolean = false,
        then: () -> Unit = {},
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
        then()
        frame.settle(1_200, idle = false)
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}

/** English with the cards' own words in German. */
private class German(
    private val rest: EnglishWords,
) : WordSource by rest {
    override fun text(id: Int): String =
        when (id) {
            R.string.lobby_join_title -> "Als Freiwilliger bei %1\$s mitmachen"
            R.string.vset_a_night -> "pro Nacht"
            R.string.card_volunteer_see -> "Zur Crew"
            R.string.card_volunteer_row -> "Verdiene tix als Freiwilliger"
            R.string.card_volunteer_row_note -> "Öffne die Apps einer Crew, %1\$d tix pro Nacht"
            R.string.card_community_title -> "Komm in unsere Community"
            R.string.card_community_join -> "Beitreten"
            R.string.card_notice_more -> "Mehr anzeigen"
            else -> rest.text(id)
        }

    override fun quantity(
        id: Int,
        count: Int,
    ): String =
        when (id) {
            R.plurals.run_summary_nights_left -> "Noch %1\$d Nächte übrig"
            R.plurals.lobby_vol_spots -> "%1\$d freie Plätze"
            else -> rest.quantity(id, count)
        }
}
