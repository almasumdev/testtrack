# Crew feedback in one run

Picture of it: `index.html` beside this file.

The owner's change after the first design: there is no Skip anywhere. An app is done, or the person taps
Stop. Play's own words were then read on a phone: the button is Post, and a Thanks box with Done follows.

App paths are under `app/src/main/java/com/eazyverse/testtrack/`, read at `d6af743a`.
Server lines are from `origin/main` `e8b9261` (the same commit as `origin/dev`), not from the older
branch checked out in `test_track_backend`.

## 1. Two things the brief had differently

1. **The crew feedback picture goes to the TestTrack team, not to the app's developer.** The
   developer reads the words in Play Console. `strings_crewpage.xml:45`, `docs/crew.md:326-343`,
   server `app/services/uploads.py:460` (everybody but the sender is refused) and
   `app/db/models/crew_extra.py:109`. The steps therefore say "to the TestTrack team". A Circle
   review picture does go to the developer, and its page keeps saying so.
2. **The camera has to come after Post on Play.** The old step said "Before sending, tap the round
   camera button" (`strings_crewpage.xml:55`). If the camera opens the next app at once, words not
   yet posted on Play are left behind. The new order is write, Post, Done, camera. This needs Play
   to keep showing the posted feedback on the page (see section 4).

## 2. Taps

| | Each app | 15 apps | Back in TestTrack | Android asks |
|---|---|---|---|---|
| Today | 5: Write, Start, Share screen, Camera, Send | 75 | 15 times | 15 times |
| Today, steps hidden | 4 | 62 (6, then 14 x 4) | 15 times | 15 times |
| New | 1: Camera | 19 (Start, Start, Share screen, 15 cameras, way back) | once | once |
| New, steps hidden | 1 | 18 | once | once |

Inside Play, the same in both and not counted above: Write feedback, Post and Done, 3 per app, 45 for
15, plus typing. Counted from code and Play's page on a phone, not timed. The one-time "Display
over other apps" setting is not counted either.

## 3. What was checked in the code

**One sharing session, many pictures: yes.**
- Today's one picture per session is our own choice. `data/ReviewCaptureService.kt:370-383` ends the
  projection after the first picture and brings TestTrack forward.
- `data/VisitCameraService.kt` already keeps one projection and one virtual display for a whole night
  round (`:108`, `:128`) and takes many pictures from it with `take()` (`:375`). It follows a turned
  screen and refuses blank frames.
- Android's rule (developer.android.com, media projection): from Android 14 each consent is good for
  one `createVirtualDisplay`. Many frames from that display are fine; a second display or reusing
  the consent throws `SecurityException`.
- Sharing ends when the person stops it from the status bar, when another app starts sharing, when our
  process dies, and when the phone locks (Android 15 QPR1 and later). Carrying on needs a new consent.

**Moving to the next app: the night run already does it.**
- `viewmodel/NightRound.kt:138` `drive()` goes through its stops and opens the next one from behind with
  `data/InstalledApps.kt:284` `openForRound`.
- The feedback run opens a Play page instead. `viewmodel/CrewExtrasViewModel.kt:242` `startCapture`
  already does that with the Play app named (`setPackage`, `:253`). Keep it named.
- The look to reuse: `ui/VisitDockContent.kt`, `ui/VisitDockParts.kt`, `viewmodel/VisitDockWindow.kt`.
- Going back to TestTrack ends the round there (`NightRound.kt:352`). The feedback run does the same.

**Who owes feedback, and when.**
- Every other confirmed app in the run, once. Server `app/services/crew_rules.py:130-152`.
- Due by the member's 7th night with it: `app/core/rules.py:383`, `crew_rules.py:124`. From night 8 an
  open is refused until feedback is in: `crew_rules.py:155-198`.
- Not owed: own app, reported apps, volunteers. App: `ui/CrewRunAppTile.kt` `feedbackLine`,
  `ui/CrewWire.kt:137` `feedbackLate`.

**A sent picture can be replaced: yes, already.**
- `app/repositories/crew_extra.py:171-190` updates the row in place.
  `app/services/proof_refs.py:109,139` lets go of the old picture. Nothing refuses a second send.
- The app refuses it: `viewmodel/CrewFeedbackUploads.kt:69` `send()` returns false when that seat has one.

**Limits.** 80 uploads and 60 writes an hour, 30 pictures waiting (`app/core/config.py:93,99,129`).
15 apps plus retakes fits.

**Testers group and not installed.**
- `ui/GroupSheet.kt:75` `requireToInstall` goes straight on when the copy came from Play. So the run
  takes only apps installed from Play and never stops at the group sheet.
- Apps not installed are left out of the run and shown on the closing page with Install, which goes
  through the group sheet as today.

**Faults in today's code the run must not inherit.**
- `ReviewCaptureService.kt:354-356` deletes every earlier picture before saving a new one. In a run that
  could delete one still uploading.
- `CrewFeedbackUploads` keeps its list in memory only. If the process dies, unsent pictures are forgotten.
- Crew Write never checks "Display over other apps" (only `viewmodel/NightRound.kt:106` and
  `ui/ReviewSettings.kt:23` do). Without it Play opens with no camera button.

## 4. Not proven, needs a phone

Check 1 to 3 before building. They decide the flow.

1. After Post and Done, Play shows the private feedback on the app's page, so the picture proves it was sent.
   If it does not, the camera has to come before Post and cannot open the next app by itself.
2. Opening the next Play page works when the last one, or its write screen, is still open.
3. Android lets our app open Play from behind on targetSdk 37 with the button floating. The night run
   does this for apps, not for Play pages.
4. Play shows the feedback box only for an installed app, and only to testers.
5. What locking the phone does on each test phone.

## 5. Where Android or the code limits the flow

- Sharing cannot survive a lock or a stop. The run ends on the closing page; "Carry on with 9" asks again.
- We cannot tell whether Play has a feedback box, or whether the words were sent. Nothing checks it. The
  person taps Stop, and that app comes last next time.
- The camera should work only while Play is in front. `data/UsageRepo.kt:209` `inFront` tells us, but
  it says yes when usage access is off, so those people are not protected from a picture of another app.
- An app left without a picture stays owed, and from night 8 its opens do not count.

## 6. The design

**Crew page row.** In "updates" (`ui/CrewRunUpdates.kt`), after missing installs and pictures due.
- Title "15 apps need feedback" (existing `run_attention_feedback`), note "On Google Play, by night 7",
  button Start. Counts owed apps whose picture is not sent or on its way.
- Overdue: warn tone, "Overdue. Tests don't count yet."
- Replaces today's feedback-only warning card in that place, so there is never both. A mixed warning then
  speaks only of updates.
- Hidden at zero and for volunteers. Order of the run: overdue, then soonest due, then page order.

**Steps.** The existing ask, 4 steps, one line that the whole screen is sent, Don't show again. Use a new
saved flag, so people who hid the old steps see the new order and that line once.
1. Tap Start and allow screen sharing.
2. On Play, under Private feedback to developer, tap Write feedback.
3. Write what you found, tap Post, then Done.
4. Tap the camera button. The next app opens by itself. (One app: "Tap the camera button. That's all.")

Order before a run: "Display over other apps" if it is missing, the steps, then Android's own ask, started
from the tap. Back from that setting, the steps show even when they were hidden, so there is a tap to start from.

**The control.**

| State | Shows |
|---|---|
| On the page | App icon 36, name, "3 of 15", camera. 56 high, 48 touch each |
| Play still opening | Same, camera at 45% and off |
| Just saved, about 5 seconds | Strip above: small picture, "Pocket Recipes saved", Take again |
| No picture came out | Strip in warn: "No picture taken. Tap the camera again." Stays on this app |
| Name tapped | Card: Take picture, Stop, and "No Private feedback box here? Tap Stop. This app comes last next time." |
| Away from Play | "Come back to Play" and an open button, no camera |
| Take again | That app's page, "Take it again", X to leave it. Then back to where they were |
| One app | "Private feedback", no count |

- It hides itself for the picture, then returns. A second tap during that moment does nothing.
- Drag as in the night run; keep its own saved place. It sits below the keyboard.
- At large text the strip's action goes under its words. Nothing is cut except an app's name.
- Spoken labels: "Take picture of Pocket Recipes", "3 of 15".
- The saved strip is announced politely. With animations off it appears without moving.

**Closing page.** Shown after the last app, Stop, a lock, sharing stopped, or coming back to TestTrack.
- Card: "11 of 15 sent" and a meter of 15 (sent, not sent in warn, left).
- "Still to do" first: Retry, Write, Install. "Retry all" from two failed.
- "Sent": pictures 4 across, 2 at large text. Tap opens the shared picture viewer with Take again.
- Still going up: picture dimmed with its progress. "2 more are on their way. You can leave this page."
- Main button: "Back to the crew", or "Carry on with 9" when the run was cut short.
- Nothing taken: skip this page and return to the crew.
- Offline: pictures wait and go by themselves; rows say "Picture not sent".

**One app.** Write on a tile: same control, picture saved and sent at once, back to the crew with
"Pocket Recipes saved" and Take again. No editor. A picture picked from the gallery also goes at once.

**Circle review.** A gallery pick goes straight to the Send page, as the camera picture already does.
`ui/ReviewScreen.kt:234` opens the editor today; call `onPicked(uri)` there. "Hide details" stays on the
picture (`ui/ProofBox.kt`) and still opens the editor at `:442`.

## 7. Build pieces

Every file must stay under 500 lines. `CrewPhases`, `ReviewCaptureService`, `NightRound`,
`VisitDockWindow` and `VisitDockContent` are nearly full, so new work goes in new files.

**Logic (coder)**

| File | Work |
|---|---|
| new `domain/FeedbackRunOrder.kt` | Which apps, in what order, which are left out and why |
| new `viewmodel/FeedbackRun.kt` | The run: open, take, next, take again, stop, resume |
| new `viewmodel/FeedbackDockWindow.kt` | The floating window, drag and its saved place |
| `data/VisitCameraService.kt` | A folder and width for the picture, so it is not saved as a night picture. One run or one round at a time, never both |
| `viewmodel/CrewFeedbackUploads.kt` | Kept on disk in `filesDir`, replace, retry all. On Take again, cancel or finish the send under way first, so the older one never lands last |
| `viewmodel/CrewExtrasViewModel.kt` | One-app Write and gallery pick send without the editor; overlay permission check |
| `data/Session.kt` | New flag for the new steps |
| `docs/crew.md` | The new order |

**UI (ui-coder)**

| File | Work |
|---|---|
| new `ui/FeedbackRunCard.kt` | The crew page row: `CrewCard`, `StatusLine` sizes |
| `ui/CrewRunUpdates.kt`, `ui/CrewRunAttention.kt` | Place the row, drop the feedback-only warning |
| new `ui/FeedbackDockContent.kt` | The control and its strip, from `VisitDockParts` |
| new `ui/FeedbackRunPage.kt` | Closing page: shared page bar, `AppRow`, `PictureViewer` |
| `ui/CrewExtrasAsks.kt` | New steps, no editor, `OverlayPermissionDialog` from `ui/ReviewProof.kt:75` |
| `AppRoutes.kt`, `Routes.kt` | Route for the closing page |
| `ui/ReviewScreen.kt:234` | Circle gallery pick |
| `strings_crewpage.xml` and a new `strings_feedback_run.xml` | Copy, then the other languages |

Order: phone checks 1 to 3, then logic, then UI. Circle and the one-app change can ship first, alone.

## 8. Server

Nothing is needed. One thing worth having later: a "no feedback box" answer for a crew app, as Circle
has. Without it an app whose box never shows stays owed, and from night 8 its opens do not count.
