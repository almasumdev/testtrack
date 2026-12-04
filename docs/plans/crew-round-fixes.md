# Crew round fixes (2026-12-04)

Planner output for the owner's 7 reports: overlay landscape, credentials fill, Run all breaks, smooth progress, stale overlay, apps left open, time carry-over. Line refs are from main at 6896e02.

## Shape
- **Run all.** One sequential driver per round replaces the clock tick, `next()` and `begin()`. It runs each app through fixed phases, each with a time limit: OPENING, RUNNING, AWAY, SAVING. Every app ends with a result and the round always moves on. The retry and skip rules live in pure `domain/RoundMachine.kt` + `domain/RoundRules.kt`.
- **Carry-over.** A new store keeps each app's progress per night on the phone (`data/VisitProgress.kt`).
- **Overlay.** The window gets its own window context and absolute coordinates. It reads the real insets on all 4 sides and re-places itself on every config change. The control runs its own countdown and ring from a start point, and the camera's work moves off the main thread.
- **Closing apps.** Tested apps launch with `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`. No killing: `killBackgroundProcesses` only kills our own processes on Android 14+, and another app's task can't be removed.
- **Credentials.** Optional accessibility fill (P4) only on the owner's go. Until then, copy marks the clip sensitive.

## Root causes (summary)
1. **Landscape.**
   - The only re-placement trigger is the size listener (`VisitDockWindow.kt:170-172`), and rotation keeps the size, so the window stays off-screen (`FLAG_LAYOUT_NO_LIMITS` `:85`).
   - `OverlayScreen.kt:27-32` reads the portrait bar dimensions only.
   - Default `fitInsetsTypes` and cutout mode shift the window frame.
   - The control is built on the application context (`NightRound.kt:124`).
   - A failed `addView` leaves a ghost `view` (`:133`/`:177`).
   - The open card is taller than a landscape screen.
   - The camera virtual display is sized once, in portrait (`VisitCameraService.kt:100-115`).
2. **Credentials.** A tap only copies (`VisitDockWindow.kt:335-338`, `VisitDockParts.kt:125-135`), and there is no accessibility service.
3. **Run all.**
   - Short-record loop forever (`NightRound.kt:324-330` + `:181`).
   - A missing app ends the round (`:153-157`).
   - Unguarded `startActivity` (`InstalledApps.kt:198-200`) and no exception handler on the scope (`NightRound.kt:57`). Other throws: `acquireLatestImage` (`VisitCameraService.kt:122`), `check(compress)` (`ProofImages.kt:151`), the file write (`VisitCameraService.kt:282-286`).
   - Any network failure ends the round (`:331-335`).
   - Any return to TestTrack ends a floating round (`:423`).
   - The picture loop is endless if the app is never in front (`:223-231`), reading 6h of events each pass (`UsageRepo.kt:215`).
   - Usage access off mid-round means `inFront` is always true and `measure` is 0.
   - Overlay permission off mid-round leaves a ghost window.
   - Screen sharing stopped mid-round means later apps are counted without a picture.
4. **Jumpy fill.** The ring fill comes from the whole-second countdown (`VisitDockParts.kt:66`, `VisitDockWindow.kt:105`).
5. **Stale overlay.** The control is push-only.
   - Capture, encode and write run on Main (`VisitCameraService.kt:121-138`, `:234-287`; `NightRound.kt:57`, `:225`).
   - Nothing is published while saving (`NightRoundRecord.kt:76-87`).
   - The ghost window, and the off-screen window after rotation.
6. **Apps left open.** Launches use `NEW_TASK` only (`InstalledApps.kt:198-201`).
7. **Carry-over.**
   - `begin()` resets the start and the clock (`NightRound.kt:138-140`), and nothing is stored per app per night.
   - "Add screenshot" re-runs a full visit (`CrewRunAppState.kt:122-128`).
   - The server checks the 10s floor before the existing-visit check (`visits.py:274` vs `:318-321`), so a picture-only redo must NOT call `Api.visit`; it only queues the picture.

## Pieces

### Wave 1 (parallel, disjoint files)

**P1. Control UI**

Files: `ui/VisitDockContent.kt`, `ui/VisitDockParts.kt`, and in `viewmodel/VisitDockWindow.kt` only the constructor, `state()` and the `setContent` wiring.

- **Phase type.** `enum class DockPhase { OPENING, RUNNING, AWAY, SAVING }` in `VisitDockContent.kt`.
- **New `DockUi` fields**, all with defaults: `clockMs: Long = 0`, `clockAt: Long = 0` (elapsedRealtime), `running: Boolean = false`, `phase = RUNNING`, `skippable = false`.
- **Ring.** A `remember { mutableLongStateOf }` updated by `LaunchedEffect(ui.running, ui.clockAt)` with a `withFrameMillis` loop while running. Read it only inside the Canvas draw lambda. When `clockAt == 0L`, keep today's whole-second fill (video frame tests).
- **Countdown text.** `derivedStateOf` seconds left, so the text recomposes once a second.
- **Phase lines:**
  - OPENING: "Opening" / "Opening {app}, app i of n"
  - AWAY: "Not on screen" / "{app} isn't on screen, app i of n". The big button says "Open it".
  - SAVING: "Saving" / "Saving, app i of n"
- **Skip.** When `skippable`, a quiet "Skip this app" text button in the open card.
- **Fit.** Open bodies get `heightIn(max = (screenHeightDp - 48).dp)` + `verticalScroll`.
- **New `VisitDockContent` params:** `onSkip: () -> Unit = {}`, `onFill: (String) -> Boolean = { false }`.
- **`SignInLine` tap.** Try `onFill(value)` first, otherwise `onCopy(value)`. Show "Filled" or "Copied" for 1.2s.
- **Constructor.** `VisitDockWindow(context, onSkip: () -> Unit = {}, onPlayPause: () -> Unit)`. `onSkip` must come before `onPlayPause` (the androidTest calls `VisitDockWindow(context) {}`).
- **`state()` signature.** `state(stop, index, total, ranMs, paused, picture = null, single = false, running = false, phase = DockPhase.RUNNING, skippable = false)`. Keep the old start point when `running` is unchanged and the projection is within 300ms.
- **Check:** build, ktlint, `CrewPictureFramesTest`, `CrewVideoFramesTest`.

**P2. Camera** (`data/VisitCameraService.kt`)

- Run `grab()`, `blank()` and `save()` in `withContext(Dispatchers.Default)` inside `take()`.
- One lock guards `reader`, `lastFrame`, `width` and `height`.
- `acquireLatestImage` goes inside the try. `save` catches everything and returns null.
- **On a screen size change before a grab,** on the service handler:
  - Create a new `ImageReader`.
  - `display.resize(w, h, dpi)` and `display.surface = new.surface`.
  - Close the old reader and clear `lastFrame`.
- **`screen()`.** On API 30+ use the window context's `maximumWindowMetrics`; below that, `getRealMetrics`.

**P3. Data helpers**

- **`data/InstalledApps.kt`.** Add `sealed interface Opened { Yes; NotInstalled; NoLauncher; Failed(why) }` and `fun openForRound(context, pkg): Opened`, using `NEW_TASK or EXCLUDE_FROM_RECENTS` with `startActivity` in a try. Leave `launch()` untouched.
- **`data/UsageRepo.kt`.** `inFront(context, pkg, since, lookBackMs: Long = LOOK_BACK)`. Cache `browsers()` for 60s.
- **New `data/VisitProgress.kt`.**
  - `@Serializable data class Entry(val key: String, val date: String, val firstSince: Long, val ranMs: Long = 0L, val recorded: Boolean = false)`
  - `keyOf(seatId, day, privateTestId)` returns `"p:<id>"` or `"c:<seat>:<day>"`.
  - `get(context, key, today = LocalDate.now())`, `put(context, entry)`, `clear(context, key)`.
  - `internal fun pruned(all, today)`.
  - Stored in SharedPreferences; entries are dropped once the local date changes.
- **Check:** unit tests for `pruned` and `keyOf`.

**C1. Rules and wording**

Files: new `domain/RoundMachine.kt`, `domain/RoundRules.kt`, `viewmodel/NightRoundLines.kt`, plus the tests `RoundMachineTest`, `RoundRulesTest`, `NightRoundWordsTest`.

- **Results.**
  - `enum class StopEnd { COUNTED, COUNTED_NO_PICTURE, REFUSED, NOT_INSTALLED, NOT_OPENED, SHORT, NOT_SAVED, SKIPPED, BROKE }`
  - `data class StopResult(label, end, reason = "", ms = 0)`
- **Constants.**
  - `OPEN_WAIT_MS = 10_000`, `OPEN_TRIES = 2`
  - `AWAY_MISSES = 2`, `AWAY_GIVE_UP_MS = 30_000`
  - `RECORD_TRIES = 3` (backoff 2_000, 5_000), `RECORD_TIMEOUT_MS = 20_000`
  - `SHORT_TRIES = 2`
  - `PICTURE_ONLY_DELAY` 1_500 to 4_000
  - `RETURN_GRACE_MS = 5_000`
- **Functions.**
  - `startMs(carried, pictureOnly, visitMs)`
  - `pictureAtMs(startMs, countMs, visitMs, random)`: if `start >= visitMs`, right away (start + delay); otherwise random in [max(start + 1.5s, countMs), visitMs - 500].
  - `retryRecord(status, auth, attempt)`: retries when offline (status null), on 5xx, and once on 429. Never on auth.
  - `endsRound(status, auth)`: true on auth or 401.
  - `resumeIsReturn(seenInFront, sinceLaunchMs)`
  - `endsAfterNotOpened(streak) = streak >= 2`
  - `measureFrom(firstSince, startOfToday)`
- **`NightRoundLines.kt`.** `lastSnack(results)` keeps today's existing strings and adds:
  - "{app} isn't on this phone."
  - "{app} didn't open."
  - "{app} wasn't saved. Open it again when you're online."
  - "You skipped {app}."
  - "Stopped at {app}. Tap Open all to go on."
  - "Screen sharing stopped. Tap Open all to go on."
  - "Usage access is off. Turn it on, then tap Open all."
  - "Apps aren't opening from the timer. Tap Open all to try again."
  - "Something went wrong with {app}. It was skipped."

### Wave 2 (parallel, after wave 1)

**A. Overlay window**

Files: `viewmodel/VisitDockWindow.kt` (everything except `state()`), new `viewmodel/DockHost.kt` (moves `DockOwner` out, plus `DockFrame : FrameLayout`), `data/OverlayScreen.kt`, `domain/DockGeometry.kt`, `DockGeometryTest`, `data/ReviewCaptureService.kt`.

- **Window context.** On API 30+, one window context per `VisitDockWindow`: `createWindowContext(defaultDisplay, TYPE_APPLICATION_OVERLAY, null)`. Use it for the `WindowManager`, the `ComposeView` and `overlayScreen()`.
- **Window params.**
  - API 30+: `fitInsetsTypes = 0`, `fitInsetsSides = 0`, `layoutInDisplayCutoutMode = ALWAYS`
  - API 28-29: `SHORT_EDGES`
  - `gravity = TOP or LEFT`
- **Config change.** `DockFrame.onConfigurationChanged` posts `onScreenChanged()`, which cancels the animator, settles if a morph is running, then calls `place(view, animate = false)`.
- **Failed `addView`.** Set `view = null`, stop the owner, and log with `Telemetry.broke`.
- **Clipboard.** `copy()` marks the clip as sensitive (`EXTRA_IS_SENSITIVE`).
- **Fill hook.** Add `fill()`, returning false for now, and pass it as `onFill`.
- **`DockScreen`.** Add `left` and `right`. `stickTo` and `controlCorner` take them into account.
- **`overlayScreen()`.**
  - API 30+: `currentWindowMetrics` plus `getInsetsIgnoringVisibility(systemBars() or displayCutout())`.
  - API 29 and below: real metrics plus rotation. The nav bar goes on the right at 90°, on the left at 270°, at the bottom when smallest width is 600dp or more. The cutout comes from `display.cutout` on API 29.
- **ReviewCaptureService.** Same window context and params; re-stick the button from an `ImageView` subclass's `onConfigurationChanged`.
- **Tests.** New landscape cases in `DockGeometryTest`; the old tests pass unchanged.

**C2. Round driver**

Files: `viewmodel/NightRound.kt` (split), new `viewmodel/NightRoundStep.kt`, `viewmodel/NightRoundRecord.kt`, `data/RoundStore.kt`, `ui/CrewViewModel.kt` (one line).

- **Store.**
  - `RoundStore.Stop` gets `pictureOnly = false`, set from `app.pictureDue` in `CrewViewModel.round()`.
  - `RoundStore.Round` gets `ended: List<Ended>`.
- **Scope.** `SupervisorJob + Main.immediate + CoroutineExceptionHandler`. The handler logs with `Telemetry.broke`, ends the round and posts a line.
- **Driver.** `while (stop left) { result = try { runStop() } catch (non-cancel) { BROKE }; persist; advance }`. It replaces `tick`, `next` and `begin`.
- **`runStop()` in `NightRoundStep.kt`:**
  1. **Guards.** Usage access off ends the round with its line. No overlay permission: drop the window and continue as a plain round. If the round takes pictures and the camera is off, finish this app, then end with the screen-sharing line.
  2. **Progress.** Read `VisitProgress`. The clock starts from `startMs`. Usage is measured from `measureFrom(firstSince, startOfToday)`.
  3. **OPENING.** Call `openForRound`. NotInstalled or NoLauncher ends as NOT_INSTALLED. Then check `inFront(pkg, openedAt, 60_000)` every 700ms. After 10s, relaunch once. After that, NOT_OPENED. Two in a row ends the round.
  4. **RUNNING.** The clock is on elapsed time and only advances while the app is in front. Check every second; 2 misses means AWAY. Persist `ranMs` every second. Start the picture job at `pictureAtMs`, limited to 15s of not-in-front and the short look-back.
  5. **AWAY.** The clock stops and the control shows AWAY. Its button relaunches the app. After 30s untouched: relaunch once, wait 10s, then go to SAVING with what is in hand.
  6. **Skip.** Under 10s on the clock: SKIPPED, nothing recorded. Otherwise go to SAVING.
  7. **SAVING.**
     - If `entry.recorded` or `pictureOnly`: queue the picture only. Do not call `Api.visit`.
     - Otherwise: `record()` with `withTimeoutOrNull(RECORD_TIMEOUT_MS)` around each try, retrying per `retryRecord`.
     - Short: back to RUNNING if fewer than `SHORT_TRIES` and the app is in front, otherwise SHORT.
     - Counted: set `entry.recorded = true`.
     - Auth or 401: end the round.
  8. Publish the control on every phase change.
- **Unchanged behaviour.** A lone app still waits after 20s for Back. A non-floating round still waits for TestTrack to come to the front, then goes on.
- **`onTestTrackInFront`.**
  - A resume counts as a return only per `resumeIsReturn`. If it does, cut the current phase: record what is in hand, end, and say "Stopped at {app}..." when apps are left.
  - `OwnResume` and the restore after the process died stay, but read the start from `VisitProgress`.
- **Size.** Files stay under 500 lines: NightRound about 330, NightRoundStep about 300.

### Wave 3 (only on the owner's go)

**P4. Fill sign-ins with an accessibility service.**

- **Files.**
  - New `data/SignInFillService.kt` with `fill(pkg, text): Boolean`.
  - New `data/SignInFill.kt` (`isOn`, `fill`, `openSettings`).
  - New `res/xml/sign_in_fill.xml`.
  - The manifest entry with `BIND_ACCESSIBILITY_SERVICE`.
  - A "Fill sign-ins" row in `MeSettings`.
  - New `ui/SignInFillDialog.kt`: the disclosure before opening Settings.
- **How it fills.** `ACTION_SET_TEXT` on the focused editable node, only in this app's package and only on the user's tap. Fallback: `ACTION_PASTE`, then copy.
- **Play.** Needs the Accessibility API declaration with a video, and carries some rejection risk. Ship it in its own release.

## Rules for coders
- Files stay under 500 lines. `ui` never imports `data` or `net`. `domain` imports no `android.*`.
- Check:

  ```
  JAVA_HOME="C:\Program Files\Microsoft\jdk-17.0.20.8-hotspot" ./gradlew assembleDebug ktlintCheck lintDebug --offline
  python scripts/check_app.py
  ```

  Plus the unit tests for the touched area only.
- No em dashes. Use the given strings as they are.
- Backend calls are unchanged. Two changes in measurement, which don't change what the server accepts:
  - Usage is measured from tonight's first open, so the reported time is the total over tonight's attempts.
  - A picture-only redo skips `Api.visit`.
