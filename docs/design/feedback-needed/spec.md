# Asking for the Play feedback a crew owes

Picture of it: `index.html` beside this file.

App paths are under `app/src/main/java/com/eazyverse/testtrack/`, read at `97b79b4c` (dev).
Server lines are from `H:\_group_projects\tt_wt_cases` at `e8b9261`, read only.
Nothing here was run on a phone. It comes from reading the code.

## 1. What happens today when feedback is late

**When.** Feedback is due by the member's 7th night with an app: server `app/core/rules.py:383`,
`app/services/crew_rules.py:124-127`. From the night after, an open of that app is refused with
`feedback_needed`: `crew_rules.py:187-198`. For a crew that started together that is every unsent app
at once, on day 8. The app works it out itself: `ui/CrewWire.kt:137`.

**The buttons.**

| Where | What the code does | What the person sees |
|---|---|---|
| Run tab | `openAllOf` drops late apps, `ui/CrewCopies.kt:98`. `ready` is 0, `ui/CrewRunSummary.kt:49` | "9 apps left tonight" over a grey "Run all" that does nothing, `CrewRunSummary.kt:139-143`. No reason in the card |
| Run tab, lower | `FeedbackRunCard` in Updates, `ui/CrewRunUpdates.kt:53` | One 13sp line, "9 apps need feedback", with a small Start pill |
| Crew page | `here.isEmpty() -> null`, `ui/CrewRunHero.kt:111` | The button is gone. The card says "9 left tonight" and "No missed days" |
| Crew page, rest | No feedback card at all. `CrewRunUpdates` is used only by `ui/CrewTabs.kt:102` | Nothing, until the app tiles under Your app and Tell your crew |
| App tile | `lateFeedbackState`, `ui/CrewRunAppState.kt:169,177` | "Feedback overdue" and a text button Write. No Open |
| App's sheet | `ui/CrewRowSheet.kt`, the `SheetKind.TONIGHT` branch never asks about feedback | A filled "Open Lingo Cards". It opens, and the server refuses it |
| 8 PM note | Feedback is only noted on the due night and the one before, `app/services/evening_note.py:176` | Nothing about feedback from day 8. They get "9 apps left today. Open them before midnight so today counts.", which is not true for a late app |

Two missed days in a row take the member's app out, so this hole can cost a seat.

**The note that does exist.** `push.feedback_due_*` (`app/core/words/pushes.py:207-211`), nights 6 and 7.
It says "from the crew's page", where no start exists. It carries no `ref`, so a tap only opens the Crew
tab (`domain/PushRules.kt`, `TappedNote.kt`). On the first visit of an app open that tab starts on Open
and moves to Run only when tests are left (`ui/CrewTabState.kt:95,170`). Somebody done with tests lands
on Open, with no word about feedback.

## 2. Every other reason the button goes away today

| Reason | Run tab today | Crew page today | New, in the same place |
|---|---|---|---|
| Not installed (locks the whole crew, `CrewCopies.kt:108-130`) | Grey "Run all" | Grey "Install 2 to open all", `CrewRunHero.kt:110,117` | "Install 2 apps" opens the existing installs sheet |
| Old version past 24 hours | Grey | Button gone, one line of text | "Update 3 apps" opens the existing updates sheet |
| Copy not from Play | Grey | Button gone, one line of text | "Install from Google Play" |
| Tonight's picture missing | Counts as ready, button says Run all or Open | Same | "Take 2 pictures". Same round, honest label |
| Tonight's pictures going up | Grey | Button gone | Busy "Sending 2 pictures" |
| Tonight's pictures did not go | Grey | Button gone | "Send again" |
| Feedback pictures going up (late stays true until the server has them) | Grey, and the feedback row goes too | Button gone | Busy "Sending 9 pictures" |
| Feedback pictures did not go | Counted as owed again | Button gone | They stay in the ask. Start feedback, or Retry on the tile |
| Done, nights over, or out | Grey "Run all" | Done card or its own card | No button at all, unless feedback is owed |
| Night not open | Cannot happen here: day 0 is the Lobby, `CrewWire.kt:40-41`. The next day opens at midnight | Same | No change |

## 3. The design

The card has two parts. **The top is tonight's tests. The foot is feedback.** Both pages use the same foot.

**`FeedbackAsk`, one component, four looks**

| Look | When | Shows |
|---|---|---|
| Quiet | Tests left, soonest due more than one night away | One row on the soft band: count, "By night 7", Start pill |
| Clear | Nothing else to do tonight | Soft band, icons, filled "Start feedback" |
| Soon | Due tonight or tomorrow | Warn tint, icons, button outlined while tests are left, filled once done |
| Late | Any app overdue | Warn tint, icon on a solid warn tile, title in warn. Filled when no test can be run, outlined when one can |

- Foot: edge to edge in the card, 16 at the sides, 14 above, 16 below. Title 17/22 bold, line 13.5/19, button 52.
  Not a card in a card.
- Icons: `CrewAppIconStrip`, always one line. Up to 8 apps, else 7 and "+2". Order of the feedback run.
- One app: "Pocket Recipes needs your feedback" and "Write feedback", no strip.
- Count: what the run will really take (`feedbackStops`): installed from Play, not sent, not on its way.
- If some are late and some are not, the look is Late and the count is all of them. The line is
  "9 are late. Their tests count once it is sent."
- "Soon" and its words only when the due night is before the run's last night. Later than that no open is ever
  refused, so it stays Quiet or Clear with "Send it before the run ends."
- More than one crew: the soonest due decides the look. The quiet line adds the crew: "By night 7 in Crew 64".
- Volunteers, out, and nights over: never drawn.
- No Skip, no pop-up. The button starts the existing run (`actions.onFeedbackRun`) with its own steps.

**Order of the main button** (first that applies): run the ready tests, take missing pictures, install, update or get
the Play copy, send again, feedback, sending. Install is before feedback because an app that is not installed is
usually late too, so one feedback run then covers all of them. The feedback foot is still there with its own button.

**What the main card asks is not said twice.** `CrewRunUpdates` drops the feedback row for good, and its installs or
updates row while the main button is that step. Missed yesterday and picture rows stay. The crew page keeps its order
and its installs card.

**Crew row on the Run tab.** Late apps get a warn mark on their icon, and one line: "9 need your feedback first".

**Tiles.** Nights 1 to 5 as today. Soon: "Feedback due tonight" (or "tomorrow") in warn with a soft pill. Late: warn band,
"Needs your feedback", "Tests count once it is sent.", filled Write. Not installed or not from Play: no Write, since Play
shows its box only for an installed app. It says "Feedback comes after you install it".
The app's sheet for a late app: main button "Write feedback", not Open.

**Loading, error, offline.** The card's skeleton does not change. With kept data offline the ask shows as last known. If the
run cannot start, the existing "Feedback didn't start. Try again." shows.

**Large text.** Over 1.3x the Start and Write pills go under their words. The guide button goes under "Tonight". The icon
line stays one line. Nothing is cut except a package name.

**Spoken.** The strip reads as "9 apps need your feedback: Pocket Recipes, Steps Daily..." and is one stop. The busy button
says "Sending 9 pictures".

## 4. Words

- "%d apps need your feedback" / "%s needs your feedback"
- "By night %d" / "Send it by night %d so tests keep counting." / "Send it by tomorrow night so tests keep counting."
- "Send it tonight so tomorrow's tests count." / "Tests count again once it is sent."
- "Start feedback" / "Write feedback"
- "%d apps aren't on your phone yet", "Install them to run all %d.", "Install %d apps"
- "%d apps need an update", "Their old versions no longer count.", "Update %d apps"
- "%s needs its Google Play copy", "A copy from anywhere else doesn't count.", "Install from Google Play"
- "%d apps still need a picture", "Your time is saved. Only the picture is missing.", "Take %d pictures"
- "Almost done", "They count as soon as the pictures are in.", "Sending %d pictures"
- "%d pictures are still on your phone", "Check your connection, then send them again.", "Send again"
- "Sending your feedback", "Your tests open as soon as it is in."

The Arabic in the picture is partly mine and needs the translator.

## 5. Build pieces

Files stay under 500 lines. `ui/CrewPhases.kt` has 498, so nothing is added there beyond the changed call.

**Logic (coder), first**

| File | Work |
|---|---|
| new `domain/NightStep.kt` | The main step and the feedback look, from plain facts. Pure, no Android |
| new `ui/NightStepOf.kt` | Reads those facts from crews and `CrewActions`, for one crew or all |
| `ui/CrewRunUpdates.kt` | Drop the feedback row, hide the row the main button already is |
| `domain/PushRules.kt`, `TappedNote.kt` | Feedback notes open the Run tab. The new late note takes the slot of "apps left today" |
| `domain/ServerWordsPush.kt`, `strings_server_push.xml` | The new push words |

**UI (ui-coder), after it**

| File | Work |
|---|---|
| `ui/FeedbackRunCard.kt` becomes `ui/FeedbackAsk.kt` | The four looks. Name check: `AskFeedback.kt` and `FeedbackAsks.kt` exist already |
| `ui/CrewRunSummary.kt` | Reason and button from the step, foot, no dead button |
| `ui/CrewRunHero.kt`, `ui/CrewDoneCard.kt`, `CrewHero` in `ui/CrewPageParts.kt` | Same step, and a `foot` slot that reaches the card's edges |
| `ui/CrewPhases.kt:360` | Pass the step to the hero |
| `ui/CrewRunAppState.kt`, `ui/CrewRunAppTile.kt` | Tile states |
| `ui/CrewRowSheet.kt` | Write feedback in place of Open when late |
| `ui/CrewRunRow.kt`, `ui/CrewRunAppIcons.kt` | The mark and the line |
| `ui/Common.kt` `Secondary` | An outlined look on the page colour, for the tinted foot |
| `strings_run.xml`, `strings_feedback_run.xml` | Words, then the translator |
| Tests that call the changed parts | `CrewUpdatesFramesTest`, `CrewVideoFramesTest`, `FeedbackRunShotsTest` |

**Server (coder), apart. The app part works without it**

| File | Work |
|---|---|
| `app/services/evening_note.py` | Count late apps still unopened tonight. All of what is left is late: the late note in place of "apps left". Some are: the same note as today with "{n} of them need your feedback first." One note, never two. Keep the last-chance words when an app would leave. |
| `app/core/words/pushes.py` | `push.feedback_first_title` "9 apps need your feedback first", body "Send it, then open them before midnight." Last chance: "Send it, then open them before midnight, or {app} leaves {crew}." New bodies for nights 6 and 7 |
| Both notes | Event `feedback_due`, or `feedback_first`. No `ref`: they count over all crews, so they open the Run tab |

An app too old to know the new words shows the server's English, as for any new push.

## 6. Not certain

1. An app whose Play page has no private feedback box can never be sent, so its tests stay refused. This design asks for
   it every night and cannot fix that. It needs a server answer ("no feedback box"), or a report.
2. How long a feedback picture takes to reach the server and turn the tests back on was not measured.
3. Night numbers are the crew's day. For an app that joined part-way, "By night 9" is right for it but may surprise.
