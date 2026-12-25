# App in more languages: build plan (25 December 2026)

# SUMMARY

**Approach.** Text outside composables is already plain `String` in about 40 pure functions, enums, view models and services. So the pattern is one global resolver, `tr(R.string.x, args)` and `trn(R.plurals.x, count, args)`, that returns a `String` in the app's current language. A language change recreates the activity, so nothing on screen goes stale.

**Rejected: a `UiText` type resolved at the edge.** It would change about 200 field and parameter types that cross piece borders, so coders could not work in parallel. It would also force about 55 test files to be rewritten, and those tests are our best proof that the English did not change.

**No new dependency.** `LocaleManager` covers Android 13+. A saved choice plus a wrapped context covers Android 8 to 12. AppCompat was rejected because it changes the activity base class and window theme, and does not cover services on 8 to 12.

**Order**
1. A0 foundation: one coder, alone.
2. A1 "stop parsing our own text": one coder, alone. English stays the same.
3. P1 to P10 in parallel, one worktree each.
4. B1 (RTL, icons, line heights), then B2 (Language row, manifest, bundle). S1 (server) can run any time after A0, then S2 (app side of S1).
5. T: one translator per language, using `docs/glossary-<lang>.md`, which already exists for ko, vi, ja, ar, tr and id.

**Risks, ranked**
1. **Text sent or stored gets translated by mistake.** Sign-in notes ("Username: ") are written and parsed back. Refusal and report reasons go to other members. A1 separates the sent value from the label first.
2. **English drifts during extraction.** Glued fragments and plurals are the danger. Guarded by `--same`, unchanged test assertions and diff review.
3. **Text frozen in one language.** Top-level `val`/`const`, notification channels, and services or the overlay on Android 8 to 12.
4. **Clipping.** 94 fixed `lineHeight` uses, single-line rows, and lines limited to 24 characters.
5. **RTL.** Ticket shapes, chat swipe, tab slide, popup anchors, Lucide icons.
6. **Server key drift.** The English message is always sent too and is the fallback.
7. **Parallel edits and the 500-line rule.** Solved by worktrees, exact file ownership and splitting `MainActivity.kt` first.
8. **Play.** No new permission, no data-safety change, slightly larger download. A language ships only when complete, because a missing translation is fatal in release lint.

**Data and existing users.** There is no migration. After the update, a phone set to a shipped language switches by itself, so say so in What's new.

**Deliberate English differences**
- The weekday in "on Friday at 9:40 AM" currently follows the phone, so a German phone shows "on Freitag at". It will match the app's language.
- Dates and times stay in English while the app shows English.

**Not verified**
- Whether Lucide 1.1.0 icons auto-mirror. I assume not.
- The exact number of distinct push texts. I count about 70 real send sites.
- Whether `localeFilters` wants "id" or "in" for Indonesian. Check when that language is added.

## Piece table

Files are in `ui/` unless prefixed: r/ = package root, a/ = data, n/ = net, d/ = domain, v/ = viewmodel. All are `.kt` under `H:\android\onGoing\test_track\app\src\main\java\com\eazyverse\testtrack`. I checked the table against the directory: 257 files, no duplicates, no missing files. The remaining files with text are `d/When` (A0) and the allowlist.

| Piece | Literals | Strings file, prefix | Files |
|---|---|---|---|
| **P1** shell, sign-in, services | 237 | `strings_sys.xml`, `sys_` | r/AppRoutes, r/MainActivity, a/AppUpdateService, a/AuthRepo, a/ChatNotifications, a/EmulatorGate, a/Errors, a/FeedbackWatch, a/GroupGate, a/HoldCheck, a/OldDriveGrant, a/ProofImages, a/ProofStore, a/ProofUpload, a/PushRepo, a/ReviewCaptureService, a/ServerUpload, a/VisitCameraService, a/VisitPictures, n/Api, n/ApiAuth, n/ApiFeatures, n/ApiRefresh, n/ChatWire, n/Live, n/ReportApi, n/SessionBound, d/RoundRules, v/NightRoundLines, v/AuthViewModel, VisitDockContent, VisitDockParts, SignInParts, SignInSheet, MainSignInReasons, GroupSheet, GroupSheetParts, GroupHowToDialog, TestingAccess, EmulatorBlockScreen |
| **P2** chat, pictures, waiting | 244 | `strings_chat.xml`, `chat_` | ChatImageDoc, ChatImageEditor, ChatImageRender, ChatImageTools, ChatReportDialog, ChatRulesDialog, CrewChatBubble, CrewChatComposer, CrewChatComposerPicture, CrewChatEntry, CrewChatJump, CrewChatMentions, CrewChatOffline, CrewChatPage, CrewChatParts, CrewChatPicture, CrewChatSafetyAsks, CrewChatSheets, CrewChatView, BlockedMembersPage, PhotoCrop, PictureEditor, PictureEditorParts, PictureViewer, PickerSheet, ProofBox, Snack, SnackHost, ThreadBubble, ThreadParts, WaitingDetail, WaitingScreen, d/ChatReport, d/ChatThread, v/CrewChatQueue, v/CrewChatSafety, v/CrewChatSend, v/CrewChatViewModel |
| **P3** Circle | 290 | `strings_circle.xml`, `circle_` | FeedDialogs, FeedLoading, FeedMine, FeedModels, FeedRows, FeedScreen, FeedViewModel, CheckParts, CheckQueue, CheckReview, CheckThread, AskFeedback, AskScreen, AskSections, AskViewModel, RequestScreen, MineCards, MineCopy, MinePunches, d/AfterRefusal, d/InstallReasons, d/Request, d/Waiting, v/FeedDecisions |
| **P4** review job | 318 | `strings_review.xml`, `review_` | ReviewDialogs, ReviewDone, ReviewHold, ReviewInvestment, ReviewModels, ReviewNoPlayOption, ReviewParts, ReviewProgress, ReviewProof, ReviewReply, ReviewReturnVisit, ReviewScreen, ReviewSections, ReviewStartRules, ReviewStepGuide, ReviewText, ReviewTrouble, ReviewUsageProgress, ReviewViewModel, ReviewWaitThread, ReviewWritten, v/ProofGate, v/ReviewAnswerSteps, v/ReviewSend, v/ReviewTake, v/ReviewUpdateSteps |
| **P5** My apps, add, updates, install reports | 269 | `strings_apps.xml`, `apps_` | AppAbout, AppAddPick, AppAddScreen, AppCrewBlock, AppFeedbackCard, AppHero, AppIconParts, AppModels, AppPage, AppPicker, AppTileParts, AppVerifyCard, AppsLoading, AppsScreen, ProblemCallout, SeatReports, UpdateChip, UpdatePrompts, InstallReport, InstallReportBlock, InstallHold, NoPlayOptionSheet, v/AppLookup, v/AppsViewModel |
| **P6** You, About, invites, ranks, shared parts | 232 | `strings_you.xml`, `you_` | AboutScreen, CommunityBlock, CommunityLinks, LevelRobotBadge, MainAddMenu, MainBar, MainShell, MeEditDialog, MeRecord, MeScreen, MeSettings, InvitesPage, InviteShare, RanksPodium, RanksScreen, RatingAsk, StandingViewModels, StudioLinks, TopHud, CommonDialogs, CommonLoading, DialogRobot, DropdownField, InfoLine, OutlinedField, PageBar, RobotState, SegmentedTabs, TicketStub, theme/TestTrackKit, d/InviteLink, d/InviteRow, d/InvitedPeople |
| **P7** crew: open tab, rules, taking a seat | 248 | `strings_seat.xml`, `seat_` | CrewEstimate, CrewJoinChecklist, CrewOpenGuide, CrewOpenRules, CrewOpenTab, CrewScreen, CrewSeatDetails, CrewSeatParts, CrewSeatRules, CrewSeatScreen, CrewSeatSections, CrewSeatSheet, CrewSignIn, CrewTabs, v/CrewSeatAndPermissions |
| **P8** crew: tonight's run | 248 | `strings_run.xml`, `run_` | CrewCopies, CrewMissingInstalls, CrewPictureAsks, CrewPictureView, CrewPicturesDue, CrewRowSheet, CrewRunAppIcons, CrewRunAppState, CrewRunAppTile, CrewRunAttention, CrewRunAttentionSheet, CrewRunCards, CrewRunHero, CrewRunInstallsSheet, CrewRunPictureUpdates, CrewRunRow, CrewRunSummary, CrewRunUpdates, CrewScreenshotChoice, v/CrewRounds, v/CrewPicturesViewModel, v/CrewAnswers |
| **P9** crew: page, members, record, uninstall | 280 | `strings_crewpage.xml`, `cpage_` | CrewDoneCard, CrewExtrasAsks, CrewLeftRun, CrewLoading, CrewMemberProfile, CrewMembersPage, CrewModels, CrewPage, CrewPageParts, CrewRecordModel, CrewRecordParts, CrewRecordTile, CrewTesterTile, CrewTesters, CrewTestersCard, CrewTrackingGrid, CrewUninstallAll, v/CrewExtrasViewModel |
| **P10** crew: lobby, private tests, volunteers | 244 | `strings_lobby.xml`, `lobby_` | CrewPhases, CrewLobbyRow, CrewLobbyAppIcons, CrewPageRows, CrewPrivateTesters, CrewVolunteerParts, CrewVolunteerRows, PrivateAddSheet, PrivateInvites, PrivateRunSection, PrivateTestPage, PrivateTesterRows, VolunteerJoinSheet, VolunteerStintTile, v/PrivateTests, v/PrivateTestsViewModel, v/VolunteerViewModel |

**Allowlist, stays English:** DebugNotifications, ui/DebugLooks, ui/MeDebug, d/ChatTlds (a domain list), d/EmulatorSigns, `src/debug`, telemetry names, logs, request headers, exception text nobody sees, the clipboard label in v/VisitDockWindow.

---

# PLAN

## 1. The pattern

**New file `domain/Words.kt`** (no android or androidx imports, so no `@StringRes`; importing `com.eazyverse.testtrack.R` passes `check_app.py`):

```kotlin
interface WordSource { fun text(id: Int): String; fun quantity(id: Int, count: Int): String; val locale: Locale }
object Words {
    @Volatile var source: WordSource? = null
    val locale: Locale get() = need().locale
    fun need(): WordSource = source ?: error("Words not installed")
}
fun tr(id: Int, vararg args: Any): String
fun trn(id: Int, count: Int, vararg args: Any): String   // args empty means count is the only arg
```

- With no args, return the raw text without formatting. With args, use `String.format(Words.locale, raw, *args)`. Never use `getString(id, args)`, which gives Arabic digits.
- `Words.locale` comes from a string `app_language_tag` in every values folder ("en", "ko", "ar-u-nu-latn"). Dates therefore always match the text on screen. Never use `Locale.getDefault()` for text: on Android 8 to 12 the system resets it.
- `grouped()` in `domain/Figures.kt` keeps the phone's own separators, with Latin digits.

**New file `data/AppWords.kt`** implements `WordSource` from a localised `Resources`. It is installed in `App.attachBaseContext`, and rebuilt in `App.onConfigurationChanged`, `MainActivity.attachBaseContext` and on a language choice.

**Rules for coders**
- Use `tr()` everywhere, including composables and click lambdas. Existing `stringResource(id)` calls without args may stay.
- An enum keeps its call sites: `enum class RequestState(private val labelRes: Int) { ON_CIRCLE(R.string.apps_state_on_circle), ...; val label get() = tr(labelRes) }`.
- `const val` or top-level `val` text becomes `val X get() = tr(..)`. The same applies to `remember`ed lists built outside a composable.
- View models hold data, not finished sentences, except the message of a failure that just happened.

**Example A, `ui/MineCopy.kt`**
```kotlin
// before
"approved" -> on?.let { "Paid on $it" } ?: "Paid"
// after
"approved" -> on?.let { tr(R.string.circle_mine_paid_on, it) } ?: tr(R.string.circle_mine_paid)
```
"Given up on Nov 9" is glued from `"$how on $it"`. It becomes four strings: closed, closed_on, given_up, given_up_on.

**Example B, `ui/AppModels.kt` (the crew name may be cut, the text may not)**
```kotlin
// before
AppStatusLine("Day ${crew.day} of ${crew.runDays} in ", name)
// after: apps_status_day = "Day %1$d of %2$d in %3$s"
aroundCrew(R.string.apps_status_day, name, crew.day, crew.runDays)
```
- `aroundCrew` formats the template with a private marker character in the crew slot and splits there: `text` = before, `crew`, new field `tail` = after (default "").
- The crew slot is always the last arg. The tile draws text, crew (ellipsis), tail.
- In English `text` is still "Day 3 of 14 in ", so `AppTileStatusTest` stays as it is.

**Example C, `ui/CrewOpenRules.kt`**
```kotlin
// before: append("Each app is open "); withStyle(bold) { append(n(OPEN_SECONDS)) }; append(" seconds. It counts with "); ...
// after: seat_rule_open = "Each app is open [b]%1$s[/b] seconds. It counts with [b]%2$s[/b] in front and its picture."
RuleLine(styled(R.string.seat_rule_open, n(CrewRules.OPEN_SECONDS), n(CrewRules.VISIT_SECONDS), b = bold))
```

### Places where code compares, parses, stores or sends displayed text

A1 fixes these before the pieces start. It keeps the English inline (the pieces extract it later), except the time words, which go straight to `strings_common.xml`.

| # | Where | Problem | Fix |
|---|---|---|---|
| 1 | `ui/MineCopy.kt` `opensShort`, `ui/CrewCopies.kt:26` | `replace("today at ")` plus a regex on `opensWhen` | Move `opensWhen` from `ui/ReviewModels.kt:314` to new `domain/WhenWords.kt` with `form` = FULL, NO_TODAY, SHORT, ROW |
| 2 | `ui/ReviewHold.kt:107`, `ui/ReviewScreen.kt:292-293`, `ui/ReviewReturnVisit.kt:99` | `removePrefix("today ")`, then "Back ", "Opens ", "From " | Same forms, with a whole template per sentence |
| 3 | `domain/When.kt` `timeLeft(.., suffix)`: `AfterRefusal.kt:48`, `CheckReview.kt:134,157`, `MineCopy.kt` `shortLeft`, `Waiting.kt:75`, `WaitingScreen.kt:85`, `a/FeedbackWatch.kt:168` | Glued suffix; "Due now" has none | Replace `suffix` with `wrap: Int?`, a string id such as "%1$s left" |
| 4 | `CheckReview.kt:129,136`, `ReviewDone.kt:163`, `ReviewWaitThread.kt:69,81,90`, `CheckThread.kt:81,94`, `RequestScreen.kt:277`, `PictureViewer.kt:123`, `CrewPictureView.kt:88` | First letter case changed after joining | One full string per case |
| 5 | `CheckParts.kt:94`, `CrewTrackingGrid.kt:352`, `CommunityLinks.kt:50-51`, `CrewScreen.kt:321`, `domain/ChatThread.kt:297-306` | `lowercase()`, `uppercase()` or " AT " on labels | Separate strings |
| 6 | `CrewRunAppTile.kt:99` `action == "Add screenshot"` | Compares a label | Action enum on `CrewRunAppState` |
| 7 | `PrivateRunSection.kt:147` `label == "Install"` | Same | Flag on the band result |
| 8 | `VisitDockParts.kt:173,199`, `VisitDockContent.kt:488` `label == PASSWORD_LABEL` | Same | Boolean `secret` |
| 9 | `CrewScreen.kt:344,368,372` `reason == SOMETHING_ELSE`; the reason lists | Compared, sent to the server, shown to the owner | `Reason(wire, label)`; `wire` stays English |
| 10 | `FeedDialogs.kt` `refuseProblems` | Set ids, joined with ". " and sent | Same |
| 11 | `CrewSeatSections.kt` `info == SeatBoxCopy.COUNTRIES` | Text used as an id | Enum |
| 12 | `CrewSignIn.kt:59-61` "Username: ", "Password: ", "Also: " | Stored format, written and parsed | **Never translate.** Separate display labels |
| 13 | `GENERAL_ASK` (`ReviewModels.kt:381`, `ReviewParts.kt:57,75`, sent at `AskViewModel.kt:223`) | Sent and compared | English constant for the wire, separate label for display |
| 14 | `domain/InvitedPeople.kt` `invitedLead`, used at `InvitesPage.kt:266` | Finds the first comma or full stop | `[b]` markup |
| 15 | `a/GroupGate.kt:86`, compared in `v/MembershipViewModel.kt:52` | Error text as a flag | `offline: Boolean` or enum |
| 16 | `a/ChatNotifications.kt:62-64` | `removePrefix("$count new messages. ")` on server text | Build from server args, old path as fallback |
| 17 | `CrewRecordModel.kt` `cleanReason` | Strips "." from server prose | Keep for server text; own text through a template |
| 18 | `AskViewModel.kt:299` | `lowercase()` on what the user typed | `Locale.ROOT` |

- **Reasons shown to other members.** New `domain/WirePhrases.kt` maps a known English phrase to a string id. Use it where such text is displayed: MineCopy "Refused. ...", `RequestScreen.kt:233`, `ReviewWaitThread.kt:100`, CheckThread, SeatReports, and the reports in CrewModels. Unknown text is shown as written.
- **Harmless, leave alone.** `Snack.look` equality, the `(title+body).hashCode()` id in FeedbackWatch, and the RoundStore reason kept for one night.
- **Support mail bodies stay English** (StudioLinks, EmulatorBlockScreen). Only chooser titles are translated.

### Tests

- New `app/src/test/.../EnglishWords.kt` reads `app/src/main/res/values/*.xml`, maps names to ids by reflection on `R.string` and `R.plurals`, applies English plural rules and installs itself in `Words.source`.
- Each affected test class (about 55) gets `private val words = EnglishWords()` as its first field. **Assertions must not change.** An assertion that needs editing means the English drifted.
- Robolectric tests with their own `Application` need the same line.

## 2. Resource files and the kit

- One `res/values/strings_<area>.xml` per piece, keys `<prefix><screen>_<what>`. A0 creates them all empty, plus `strings_common.xml` (`common_`), which only A0 and A1 edit. Existing `strings.xml` and `onboarding.xml` keep their keys, and no piece edits them.
- `strings_common.xml` holds: Try again, Retry, Install, Open, Cancel, Remove, Copy, Close, Back, Loading; tix, night, day, app, crew, member and review plurals; the list and join templates; date patterns; time-left strings; `app_language_tag`. If a word is missing there, the coder adds it to their own file.
- `translatable="false"` for app name, brand, studio and developer names. "Google Play" and "Play Console" stay as names inside sentences.
- Escape `'` and `%`. Leading and trailing spaces are lost in XML, so text with an edge space must become a template.
- Add a translator comment wherever length matters, for example "at most 24 characters".

**Kit (`app/src/main/java/mkit/ui`).** It has no resources; all text comes in as parameters. Nothing in the kit needs editing.
- `ui/theme/TestTrackKit.kt`: the private top-level `val Words` (a `KitStrings`) becomes a getter, renamed `kitWords` so it does not clash with `domain.Words`.
- `ui/MeSettings.kt`: `UpdateWords` (`UpdateRowLabels`) becomes a getter.
- About, Rating and ThemeCard labels are already passed by their callers.
- The English defaults "Pro" and "See Pro" are never shown in this app. Any kit bug goes to mkit.

## 3. Sentences, styling, plurals, dates, lists

- **One sentence, one resource.** Never join fragments. Two finished sentences join with `common_join_sentences` ("%1$s %2$s"; Japanese has no space).
- **Always positional args** (`%1$s`), even for one.
- **Styled text: new `ui/StyledWords.kt`.** `styled(id, vararg args, b, a, onA, inline)` returns an `AnnotatedString`; `styledN` does the same for plurals. Markers are `[b]..[/b]`, `[a]..[/a]` for a link, and `[i]` for an inline icon.
  - Split the raw template by markers **first**, then format each segment with the full arg list. A user or app name containing brackets is then safe.
  - Inline icon alternate text must never be `""`. `check_app.py` enforces this because it crashes.
  - It replaces `strong(text, phrase)` in `CheckParts.kt:48`, `highlights` in `ReviewSections.kt`, `inkParts`, and every `append` + `withStyle` chain. `strong` and `ReviewBullet` get `AnnotatedString` overloads in A0. Old forms are deleted once unused.
- **Plurals.** `<plurals>` + `trn`. This covers 41 `pluralOf` calls and about 27 `if (n == 1)` spots.
  - English `one` keeps `%1$d` wherever the number shows today.
  - Two counts in one sentence: format each as its own plural, then pass both as args.
  - Categories: ar needs all six; ko, ja, vi and id only `other`; tr `one` and `other`; pt-BR `one`, `many`, `other`.
  - `pluralOf` is deleted after the last piece.
- **Dates.** Patterns are resources, formatted with `Words.locale`: `common_date_month_day` "MMM d", plus weekday, with year, month and year, `common_clock_12` "h:mm a", `common_clock_24` "HH:mm". Suggested: ko "M월 d일" and "a h:mm"; ja "M月d日" and "a h:mm"; vi, tr and ar "d MMM". When `opensWhen` gets no `hour24`, keep today's format in English and use `.withLocale(Words.locale)` in other languages.
- **Numbers.** `grouped()` for display, passed as `%s`.
- **Lists.** `common_list_pair`, `common_list_sep`, `common_list_end` through one helper `listed(items)`. It replaces the `joinToString` calls that build prose.
- **Case.** Never change the case of display text in code.

## 4. RTL (piece B1)

**Must change**
- `TicketShape.kt`: TicketShape, tearLine and TornTicketShape ignore `layoutDirection`.
- `TicketCard.kt`, stub `graphicsLayer`: `translationX`, `rotationZ` and `transformOrigin` must flip.
- `CrewChatSwipe.kt` with `domain/ChatSwipe.kt`: swipe sign ignores RTL. Add an `rtl` parameter.
- `CrewScreen.kt:177`: tab slide sign.
- `ReviewProgress.kt`: the line in `drawBehind`; its circles already mirror.
- Popup anchors: `DropdownField.kt` BelowAnchor, `CrewChatMentions.kt` MentionAnchor, `CrewChatComposerPicture.kt` AboveAnchor.
- Check the drawing in ReviewUsageProgress, CrewTrackingGrid, SegmentedTabs, CrewChatBubble and CrewRecordParts. MinePunches draws only centred circles and is fine.

**Icons.** Add one shared `mirrored()` helper that flips only in RTL. Use it for:
- ChevronRight: AppPicker, CrewOpenTab, CrewPageRows, CrewRecordParts, CrewSeatTile, CrewTestersCard, CrewVolunteerRows, FeedRows, MeRecord, ProblemCallout, RequestScreen, TileRow.
- ArrowRight: CrewJoinChecklist, CrewUninstallAll. ArrowUpRight: AppPage. ExternalLink: GroupSheet. Undo2: CrewPhases.
- Reply: CrewChatSheets, CrewChatSwipe. Send: ChatImageTools, CrewChatComposer. LogIn, LogOut and Text everywhere.
- Kit icons already mirror. If Lucide turns out to auto-mirror, skip this, or they flip twice.

**Already fine:** MainBar, MainAddMenu, OnboardingScreen, PageBar, everything using `placeRelative` or `Modifier.offset(x = dp)`, SnackHost swipe (symmetric), CalloutShape.

**Stays left to right on purpose:** the visit dock window, the screenshot capture button, picture editor, crop and zoom, robot art, undo in ChatImageTools.

**Mixed text:** package names, emails, links and passwords get left-to-right isolates (`\u2066..\u2069`) for display only, never in what is copied or sent.

## 5. Fonts

| Font | Used for | vi, tr, pt | ar, ja, ko |
|---|---|---|---|
| Barlow | words | complete | not covered |
| Plex Mono | figures | complete | not covered |
| Roboto Medium | Google button | complete | not covered |

- I checked the glyph tables. Android falls back to its system Noto fonts for each missing letter, including in `ChatImageRender`. Nothing needs bundling.
- The real problem is height. Arabic and stacked Vietnamese marks clip under tight fixed `lineHeight` (94 uses) and fixed-height rows. B1 adds one helper that loosens line height only when the language is ar, vi, ja or ko. English values stay untouched.

## 6. Language choice

**Mechanism: new `data/AppLanguage.kt`** (in `data/` because services need it), in the style of `ThemeChoice.kt`.
- **Android 13+:** `LocaleManager.setApplicationLocales(..)`, empty list for the phone's language. The system stores it and recreates the activity.
- **Android 8 to 12:** preference `testtrack.language`. `AppLanguage.wrap(context)` returns `createConfigurationContext` with the chosen locale. Call it in `App.attachBaseContext` and in every service's `attachBaseContext`: PushService, VisitCameraService, ReviewCaptureService, RoundGuardService.
  - In `MainActivity`, use `applyOverrideConfiguration(Configuration().apply { fontScale = 0f; setLocales(..) })`. `fontScale = 0f` keeps the user's text size. Then `recreate()` on a choice.
- **Phone upgraded to 13+:** hand the saved choice to `LocaleManager` once, then clear the preference.
- **On a choice:** rebuild Words, clear Snacks, recreate the notification channels.

**Outside the activity**
- Workers and notifications use `tr()`, so they follow automatically.
- Overlay (`v/VisitDockWindow.kt` through `data/OverlayScreen.kt`): wrap its context too, so layout direction is right.
- Channels: `PushRepo.ensureChannel` and `ChatNotifications.ensureChannels` return early when the channel exists, so the name would stay in the old language. Always call `createNotificationChannel` at app start and on a language change. It updates only the name and description. Also cover FeedbackWatch, ReviewCaptureService, VisitCameraService and HoldCheck. Channel ids must not change.

**Build and manifest (B2)**
- `android:localeConfig="@xml/locales_config"`, written by hand, listing only finished languages.
- `androidResources { localeFilters += listOf("en", ...finished) }`.
- `bundle { language { enableSplit = false } }`, so a chosen language is present even if the phone does not have it.

**Settings row.** "Language" in `ui/MeSettings.kt` opens the existing `PickerSheet`. The first option is "Phone language", then each language in its own script, never translated. The row's value shows the current choice.

## 7. Server text (`H:\_group_projects\tt_wt_cases`)

**Errors.** There is no `HTTPException`. Everything is a `DomainError`, rendered once in `app/main.py:80-93`. There are 578 raise sites; 117 are admin only and stay English. That leaves **461 member-facing sites with 332 distinct messages**.

| Code today | Sites |
|---|---|
| Only a generic code (conflict, not_found, not_allowed, ...) | 320 |
| Generic code plus `details.reason` | 54 |
| Own stable code | 87 |

**Per file, total (generic / reason / own code)**
- **api/v1:** crews 3 (3/0/0), disputes 1 (0/0/1), feed 2 (1/1/0), icons 1 (1/0/0), me 1 (0/1/0), photos 1 (1/0/0), reviews 1 (1/0/0), uploads 2 (0/1/1), volunteers 1 (1/0/0).
- **core and deps:** body_limit 1 (1/0/0), deps 3 (1/1/1), security 7 (7/0/0).
- **services, own codes throughout or mostly:** app_checks 1 (0/0/1), chat_limits 7 (1/0/6), chat_marks 2 (0/0/2), group_gate 5 (0/0/5), icons 2 (0/0/2), packages 1 (0/0/1), photos 1 (0/0/1), play_listing 9 (0/0/9), report_withdraw 16 (4/0/12), upload_images 1 (0/0/1), seat_gate 5 (1/1/3).
- **services, mixed:** apps 10 (9/0/1), app_claim 1 (0/1/0), auth 7 (6/0/1), blocks 2 (1/1/0), chat_reports 13 (8/4/1), claims 23 (10/12/1), crew_appeals 14 (10/4/0), crew_chat 17 (11/0/6), crew_rules 18 (14/4/0), crew_visits 2 (1/1/0), crews 20 (17/0/3), dispute_evidence 6 (5/0/1), drive 11 (7/1/3), install_holds 5 (3/2/0), moderation 15 (12/0/3), post_reports 10 (8/2/0), private_tests 26 (15/0/11), private_visits 14 (10/1/3), uploads 24 (19/0/5), visit_pictures 3 (2/0/1), volunteer_reports 5 (1/4/0), volunteers 17 (4/12/1).
- **services, generic only:** activity 1, app_details 1, chat_access 1, chat_post 2, crew_perfect_claim 7, crew_prod_access 6, crew_records 2, crew_votes 9, crew_withdraw 7, dispute_settle 4, feed 18, feed_kept 2, feed_order 2, feedback_asks 11, group_membership 1, limits 3, lock_order 7, proof_refs 1, reports 6, review_check 9, review_update 8, tix 3, visit_record 13.

**Notifications.** All go through `notify.tell(db, ids, title=, body=, kind=, ref=, event=)`. `event` is missing on crew_sweep, crews and crew_votes, and one event can have several texts, so it cannot be the message key. Call sites that push to members:
- admin_circle 1, admin_delete 2, admin_seat_acts 2, admin_seats 3, admin_volunteers 1, admin_chat_reports 1, tix_gift 1, claims 1
- crew_appeals 3, crew_rules 3, crew_sweep 6, crew_votes 3, crews 4, dispute_evidence 1, dispute_settle 1
- feed 1, feed_deadlines 2, feed_kept 1, install_holds 3, invite_pay 2, invites 1, moderation 1, post_reports 2
- private_ends 3, private_tests 6, report_withdraw 1, reports 2, review_check 5, review_update 1, seat_out 1, takedown 1, volunteer_sweep 2, volunteers 1, app_transfer 1
- plus `chat_push.py`: mention title, "n new messages.", "sent a picture"

Notes to admins and the team stay English.

**English inside successful answers:** seat `out_reason`, private and volunteer `end_reason`, `why_not_delete`, install report labels (the code is sent already), chat bot lines (the event is sent, the args are not), "Deleted account", "A developer", "Crew bot".

**Design: the server sends a key and args, the app renders**
- **S1, server.** New `app/core/wording.py`: a catalogue of key to English template, and `say(key, **args)`, which returns a `str` subclass carrying `.key` and `.args`. Old apps and tests see the same English.
  - `DomainError.__init__` picks up the key and args; `main.py` adds `"key"` and `"args"` beside code, message and details.
  - `notify.tell` adds `title_key`, `title_args`, `body_key`, `body_args` as JSON strings. Keep the FCM payload under 4 KB; drop the args first if it goes over.
  - Stored reasons: match known templates when reading and send `*_key` and `*_args` beside the prose. No migration. Team-typed text is shown as written.
- **S2, app.** New `domain/ServerWords.kt` with an explicit Kotlin map from key to R id (no `getIdentifier`, because release resources are shrunk). `ServerWords.text(key, args) ?: message` is used in `net/Api.kt` `failure()`, PushService, `FeedbackWatch.fromPush` and `ChatNotifications.show`. Strings go in `strings_server.xml`, prefix `srv_`. An unknown key or missing arg falls back to the English message.
- **Compatibility.** The app's JSON ignores unknown fields and PushService ignores unknown keys, so old apps are safe.
- **Rollout.** First all pushes, the 141 sites with a reason or own code, and the most seen generic errors. The rest follow. Server goes to dev first, production only on the owner's word.

## 8. Work order and ownership

**A0, foundation (alone)**
1. `domain/Words.kt`, `data/AppWords.kt`, `data/AppLanguage.kt` (mechanism only, no row yet), wiring in App, MainActivity and services.
2. `ui/StyledWords.kt`, the `AnnotatedString` overloads, `listed()`.
3. Extract `When.kt`; create `strings_common.xml` and the empty area files.
4. Move `NotConfigured()` out of `MainActivity.kt` (496 lines) into its own root file. P1 owns that file too.
5. `EnglishWords` test helper and `scripts/i18n_check.py`.
6. Check: compile, then `WhenTest` only.

**A1, stop parsing text (alone, after A0).** All 18 rows from section 1, `WhenWords.kt`, `WirePhrases.kt`. Check: compile, then only the test classes covering changed functions (MineCopyTest, InvitedPeopleTest, WhenTest and those for rows 6 to 12). Get a second review of rows 9, 10, 12 and 13.

**P1 to P10 (parallel).** Each coder edits only its own files, its own strings file and its matching tests (the one helper line).

Must not touch:
- `strings.xml`, `onboarding.xml`, `strings_common.xml`, another area's strings
- `mkit/ui`, `Tokens.kt`, build files, manifest, baseline file
- any signature used by another piece, any colour, size or layout

Notes:
- One worktree per piece in `H:\android\onGoing\test_track\.claude\worktrees\`. Files do not overlap, so merges are clean. Copy the gitignored build files a compile needs (such as `local.properties`) and delete worktrees afterwards. No `git stash`.
- Files close to 500 lines: FeedViewModel 494, VisitDockContent 491, CrewChatViewModel 489, ReviewCaptureService 488, Api 485, ReviewViewModel 483, CrewModels 478. If one goes over, split out a cohesive function. Never extend the baseline.
- P1: many literals in net/ and data/ are headers, logs or exception text. Leave those.
- `aroundCrew` belongs to P5.

**After all P pieces**
- **B1** RTL, icons, line heights.
- **B2** Language row, `locales_config`, filters, bundle setting. Runs after B1. The row stays hidden while English is the only language.
- **S2** after S1 and P1.
- **T** one language per translator, in `values-ko`, `values-vi`, `values-ja`, `values-ar`, `values-tr`; later `values-pt-rBR` and `values-in`. A language is added to `locales_config` and `localeFilters` only when `--res` passes for it.
- Last: delete `pluralOf` and other unused old helpers.

## 9. Proof

**`scripts/i18n_check.py`** (standard library only, same style as `check_app.py`)
1. `--literals [files]`: reads Kotlin properly (comments, `"""`, nested `${}`) and flags any literal containing a word of two or more letters that has a space, is capitalised, or goes to Text, append, contentDescription, label, title or Snack. It must also catch lowercase fragments such as `"$count new"`. Allowlist in `scripts/i18n-allow.txt`, one reason per line.
2. `--same <base-rev>`: takes old literals from `git show`, turns `${..}` and `%1$s` into the same slot, and compares them with the new English values both ways. Prints only what does not match, for a human to look at.
3. `--res`: every language has the same keys, placeholders and markers, the right plural categories, no em dash, no unused key, and each key has its file's prefix. `H:\android\onGoing\time_lapes\app\src\test\java\com\eazyverse\timelapse\TranslationCompletenessTest.kt` is a good model.

**Per piece**
- `python scripts/i18n_check.py --literals <own files>` prints nothing.
- `--same dev` exceptions are listed in the coder's report.
- `python scripts/check_app.py` passes.
- `ANDROID_SERIAL=none-device ./gradlew :app:compileDebugKotlin` once.
- `:app:testDebugUnitTest --tests "<class>"` only for classes that assert moved text.
- No installs, emulator, lint or full suite.

**What the reviewer looks for in each diff**
- A test assertion that changed.
- An English value that differs from the old sentence.
- A label compared with `==`.
- A top-level `val x = tr(..)`.
- Anything translated that is sent to the server.

**What this cannot prove.** Clipping and RTL need eyes. When the owner asks for a phone check, look at four screens in Arabic and Vietnamese: My apps, crew run, a review in progress, and chat.
