package com.eazyverse.testtrack.video

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.eazyverse.testtrack.EnglishWords
import com.eazyverse.testtrack.Inset
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.AppWords
import com.eazyverse.testtrack.domain.FixedAccount
import com.eazyverse.testtrack.domain.Words
import com.eazyverse.testtrack.domain.inviteRow
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.ui.AccountChangeBody
import com.eazyverse.testtrack.ui.MainTab
import com.eazyverse.testtrack.ui.MeBody
import com.eazyverse.testtrack.ui.MovedLead
import com.eazyverse.testtrack.ui.PickerSheet
import com.eazyverse.testtrack.ui.SettingsView
import com.eazyverse.testtrack.ui.SignInSheetActions
import com.eazyverse.testtrack.ui.SignInSheetBody
import com.eazyverse.testtrack.ui.StartReason
import com.eazyverse.testtrack.ui.movedTitle
import com.eazyverse.testtrack.ui.theme.TestTrackTheme
import com.eazyverse.testtrack.ui.theme.exchangeBackground
import com.eazyverse.testtrack.viewmodel.AccountChangeUi
import com.eazyverse.testtrack.viewmodel.AccountFace
import com.eazyverse.testtrack.viewmodel.AccountNote
import com.eazyverse.testtrack.viewmodel.ChangeFacts
import com.eazyverse.testtrack.viewmodel.MovedUi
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
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Changing the Google account: every state of its page, of the sheet the old account gets, and what
 * the You page says of it. Written to the folder in UI_SHOTS_OUT; skipped without it.
 *
 *     UI_SHOTS_OUT=C:/out ./gradlew :app:testDebugUnitTest -PvideoFrames --tests "*AccountChangeShotsTest*"
 *
 * With UI_SHOTS_LANG, such as ar, in that language on a phone 360dp wide.
 */
@RunWith(VideoFramesRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [Phone.SDK], qualifiers = "w411dp-h891dp-port-420dpi", application = Application::class)
class AccountChangeShotsTest {
    private val words = EnglishWords()

    private val language: String? = System.getenv("UI_SHOTS_LANG")?.takeIf { it.isNotBlank() }

    /** Before the activity starts, so its sheets have the text size and the language too. */
    @get:Rule(order = 0)
    val textSize =
        object : TestWatcher() {
            override fun starting(description: Description) {
                if (description.methodName.endsWith("BigText")) RuntimeEnvironment.setFontScale(1.3f)
                language?.let { RuntimeEnvironment.setQualifiers("+$it-w360dp-h800dp") }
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

    private val old = AccountFace(Sam.email, "Sam Taylor")
    private val new = AccountFace("sam.taylor.dev@example.com", "Sam Taylor")
    private val undoUntil = Instant.parse("2027-01-15T12:00:00Z").toEpochMilli()
    private val nextAt = Instant.parse("2027-01-31T12:00:00Z").toEpochMilli()
    private val facts = ChangeFacts(crewsRunning = 1, closesEmpty = false, closedTix = 0, undoUntil = undoUntil, nextAt = nextAt)
    private val plain = facts.copy(crewsRunning = 0)

    // ------------------------------------------------------------------ the page

    @Test fun opening() = page("01-opening", AccountChangeUi.Loading(old))

    @Test fun confirm() = page("02-confirm", AccountChangeUi.Confirm(old))

    @Test fun wrongAccount() = confirm("03-wrong-account", AccountNote.WrongAccount("sam.work@example.com", old.email))

    @Test fun noGoogleAccount() = confirm("04-no-google-account", AccountNote.NoGoogleAccount)

    @Test fun offline() = confirm("05-offline", AccountNote.Offline)

    @Test fun confirmNoAnswer() = confirm("06-confirm-no-answer", AccountNote.NoAnswer)

    @Test fun tookTooLong() = page("07-took-too-long", AccountChangeUi.Confirm(old, new, AccountNote.TookTooLong))

    @Test fun choose() = page("08-choose", AccountChangeUi.Choose(old))

    @Test fun chooserClosed() = page("09-chooser-closed", AccountChangeUi.Choose(old, note = AccountNote.ChooserClosed))

    @Test fun sameAccount() = page("10-same-account", AccountChangeUi.Choose(old, note = AccountNote.SameAccount))

    @Test fun usedAccount() = page("11-used-account", AccountChangeUi.Choose(old, new, AccountNote.AlreadyUsed))

    @Test fun checking() = page("12-checking", AccountChangeUi.Loading(old, new))

    @Test fun review() = page("13-review", AccountChangeUi.Review(old, new, facts))

    @Test fun reviewPlain() = page("14-review-no-crew", AccountChangeUi.Review(old, new, plain))

    @Test fun reviewEmpty() = page("15-review-empty-account", AccountChangeUi.Review(old, new, plain.copy(closesEmpty = true)))

    @Test fun working() = page("16-working", AccountChangeUi.Working(old, new, plain))

    @Test fun noAnswer() = page("17-no-answer", AccountChangeUi.Review(old, new, plain, AccountNote.NoAnswer))

    @Test fun failed() = page("18-failed", AccountChangeUi.Review(old, new, plain, AccountNote.Failed()))

    @Test fun done() = page("19-done", AccountChangeUi.Done(new, undoUntil, listOf("g2")))

    @Test fun doneInGroup() = page("20-done-in-group", AccountChangeUi.Done(new, undoUntil, emptyList()))

    @Test fun tooSoon() = page("21-too-soon", AccountChangeUi.TooSoon(nextAt, undoUntil))

    @Test fun tooSoonOver() = page("24-too-soon-over", AccountChangeUi.TooSoon(nextAt, null))

    @Test fun chosenAgain() = page("25-chosen-again", AccountChangeUi.Choose(old, new, AccountNote.Offline))

    @Test fun limited() = page("26-limited", AccountChangeUi.Review(old, new, plain, AccountNote.Limited(limit)))

    @Test fun notPossible() = page("22-not-possible", AccountChangeUi.NotPossible())

    @Test fun teamAccount() = page("23-team-account", AccountChangeUi.NotPossible(FixedAccount.TEAM))

    @Test fun mainAdminAccount() = page("27-main-admin-account", AccountChangeUi.NotPossible(FixedAccount.SUPER_ADMIN))

    @Test fun reviewDark() = page("40-review-dark", AccountChangeUi.Review(old, new, facts), dark = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun reviewBigText() = page("41-small-big-text", AccountChangeUi.Review(old, new, facts), thenEnd = "42-small-big-text-end")

    // ------------------------------------------------------------------ the sheet

    private val moved = MovedUi.CanChangeBack(old, "sa***@example.com", undoUntil)

    @Test fun canChangeBack() = sheet("30-can-change-back", moved)

    @Test fun changingBack() = sheet("31-changing-back", moved.copy(busy = true))

    @Test fun backNoAnswer() = sheet("32-back-no-answer", moved.copy(note = AccountNote.NoAnswer))

    @Test fun tooLate() = sheet("33-too-late", MovedUi.Over(old, "sa***@example.com", undoUntil))

    @Test fun changedBack() = sheet("34-changed-back", MovedUi.ChangedBack(old))

    private val unnamed = moved.copy(account = AccountFace(""), movedTo = "")
    private val limit: String get() = tr(R.string.srv_limit_account_change)

    @Test fun askedFor() = sheet("35-choose-old", unnamed)

    @Test fun notTheOldOne() = sheet("36-not-the-old-one", unnamed.copy(note = AccountNote.NotTheOldAccount))

    @Test fun signInWithTheNew() = sheet("37-sign-in-with-new", moved.copy(signInWith = new.email))

    private val otherPicked = AccountNote.WrongAccount("other@example.com", new.email)

    @Test fun signInOtherPicked() = sheet("68-sign-in-other-picked", moved.copy(signInWith = new.email, note = otherPicked))

    @Test fun tooLateOtherPicked() = sheet("69-too-late-other-picked", MovedUi.Over(old, "", undoUntil, new.email, otherPicked))

    @Test fun undone() = sheet("38-undone", MovedUi.Undone(new, "sa***@example.com"))

    @Test fun tooLateFromYou() = sheet("39-too-late-from-you", MovedUi.Over(AccountFace(""), "", undoUntil))

    @Test fun limitedBack() = sheet("60-limited-back", moved.copy(note = AccountNote.Limited(limit)))

    @Test fun failedBack() = sheet("61-failed-back", moved.copy(note = AccountNote.Failed()))

    @Test fun youNoAnswer() = sheet("62-you-no-answer", unnamed.copy(note = AccountNote.NoAnswer))

    @Test fun canChangeBackDark() = sheet("63-can-change-back-dark", moved, dark = true)

    @Test fun backNoAnswerDark() = sheet("64-back-no-answer-dark", moved.copy(note = AccountNote.NoAnswer), dark = true)

    @Test fun failedBackDark() = sheet("65-failed-back-dark", moved.copy(note = AccountNote.Failed()), dark = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun canChangeBackBigText() = sheet("66-can-change-back-big", moved.copy(signInWith = new.email))

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun notTheOldOneBigText() = sheet("67-not-the-old-one-big", unnamed.copy(note = AccountNote.NotTheOldAccount))

    // ------------------------------------------------------------------ the You page

    @Test fun youNotice() = you("50-you-notice", thenEnd = "51-you-row")

    @Test fun youNoticeDark() = you("52-you-notice-dark", dark = true)

    @Test
    @Config(qualifiers = "w360dp-h640dp-port-xxhdpi")
    fun youNoticeBigText() = you("53-you-notice-big")

    private fun you(
        name: String,
        dark: Boolean = false,
        thenEnd: String? = null,
    ) = shot(name, dark, thenEnd, swipes = 1) {
        val until = Instant.now().plus(9, ChronoUnit.DAYS).toString()
        TabShell(MainTab.PROFILE) {
            MeBody(
                profile = Sam.copy(canChangeAccount = true, accountUndoUntil = until),
                settings = SettingsView(group = true, notifications = true, invite = inviteRow(100, 60)),
            )
        }
    }

    // ------------------------------------------------------------------ drawing them

    private fun confirm(
        name: String,
        note: AccountNote,
    ) = page(name, AccountChangeUi.Confirm(old, note = note))

    private fun page(
        name: String,
        ui: AccountChangeUi,
        dark: Boolean = false,
        thenEnd: String? = null,
    ) = shot(name, dark, thenEnd) { Inset { AccountChangeBody(ui) } }

    private fun sheet(
        name: String,
        ui: MovedUi,
        dark: Boolean = false,
    ) = shot(name, dark) {
        TabShell(MainTab.PROFILE) { MeBody(profile = null, signedOut = true) }
        PickerSheet(
            title = movedTitle(ui),
            onDismiss = {},
            leading = { MovedLead(ui) },
            footer = { SignInSheetActions(moved = ui) },
        ) { SignInSheetBody(StartReason, moved = ui) }
    }

    private fun shot(
        name: String,
        dark: Boolean = false,
        /** A second picture, further down the page. */
        thenEnd: String? = null,
        swipes: Int = 3,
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
        capture(name)
        if (thenEnd == null) return
        repeat(swipes) {
            compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            frame.settle(800, idle = false)
        }
        capture(thenEnd)
    }

    private fun capture(name: String) {
        val folder = File(requireNotNull(out)).apply { mkdirs() }
        captureScreenRoboImage(File(folder, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
}
