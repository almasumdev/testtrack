# Circle "Can't install" with paused review (GitHub issue #1)

Owner decisions, 2026-12-05:
- Build the full version.
- A request pauses at **3** open reports. That is the new `CIRCLE_REPORTS_TO_PAUSE`. Crews keep `REPORTS_TO_RETURN = 2`.
- After the developer taps Fixed, a tester may report **one more time** if it still won't install. At most 2 reports per tester per request, and the second only after a Fixed cleared the first. Today the unique constraint `uq_post_reports_post_reporter` blocks a second report, so B1 must replace it.

## Final UI decisions (mockup docs/design/circle-install-hold/index.html, frames 1-15)

The mockup wins wherever it differs from the sections below.

- **Developer report block:** option A, "Status row expands". A collapsed status row opens to show:
  - reason chips;
  - tester notes;
  - the group email as a copy row (SeatAddressRow-style, closed tests only);
  - a "Fixed it" RowPill (hidden when paused; the foot then has "I fixed it").
- **Tester rows on the developer page** show NO "can't install" marker. They read "In progress", keeping the report anonymous.
- **Reason chips** use short labels, e.g. "Stuck on pending". The server sends a `short_label` per reason; the app falls back to a local map.
- **Report dialog** keeps an optional note: "Note to the developer", 3-6 lines. There is no developer reply.
- **Tester side:**
  - The held panel is one line with an (i).
  - The My reviews ticket reads "Paused: can't install".
  - The My reviews badge excludes held reviews, both in the app and on the server.
  - The "fixed" note uses InfoLine, with the icon inline.
- **Alignment fixes in the same work:**
  - DisputeNote/ReviewBullet: no indented dot. Lines sit on the gutter.
  - ReviewProgress: the first step starts on the gutter, not centred.

## What already exists (live since 27 Oct, in prod app 2.6.0)
- **Reporting:** `POST /feed/posts/{id}/report` (`app/services/post_reports.py:30`) takes 10 reasons.
  - Only takers can report: claimed, installed or used review (`post_reports.py:61`).
  - One report per person; `limits.spend` applies.
  - The developer gets a push.
  - At `REPORTS_TO_RETURN = 2` the post's `unlisted_at` is set.
- **Relist:** `POST /relist` ("I fixed it, relist it") restarts the count.
- **What a report does to the review:** it ends it as `abandoned`, `ended_reason=reported` (`feed.py:414`). There is no penalty today.
- **The problem:** the only entry point is a grey link, "Can't install? Report a problem" (`ui/ReviewTrouble.kt:35`). It only shows for a claimed review with no Play install seen (`ui/ReviewModels.kt:104`). People don't find it.

## Approach
- New app builds send the header `X-TT-Features: install-hold`.
- With the header, a report on a **claimed** review keeps the review and sets `install_blocked_at`:
  - The expiry sweep skips it.
  - The review shows "Waiting for the developer".
  - The tester can drop it with no fault.
- Without the header, a report ends the review exactly as today.
- **"Fixed"** is the new `POST /feed/posts/{id}/fixed`. The old `/relist` and the admin relist do the same. Fixed:
  - clears the open reports;
  - unpauses the request;
  - resumes held reviews with a fresh clock;
  - pushes every open reporter.

## B1. Backend schema
- **Worktree:** create one from `feat/dev-next`:
  `git worktree add H:/_group_projects/tt_wt_holds -b feat/install-holds feat/dev-next`
  Never stash. Find the backend's main repo or worktree under `H:/_group_projects` (`test_track_backend`, `tt_wt_review`).
- **Migration `0049_install_holds`** (`down_revision 0048_chat_safety_indexes`):
  - Add nullable timestamptz columns `install_reported_at` and `install_blocked_at` to `reviews`.
  - Replace `uq_post_reports_post_reporter` so a tester can file a second report after a Fixed. For example, add `cleared_at` on `post_reports` and a partial unique index on `(post_id, reporter_id) WHERE cleared_at IS NULL`. Cap it in code at 2 reports total per tester per post.
  - Downgrade reverses all of it. Write the test `tests/db/test_install_holds_migration.py`: up, down, up.
- **Models and schemas:**
  - `app/db/models/review.py`: add the columns.
  - `app/schemas/feed.py`:
    - `ReviewOut`: `install_blocked_at`, `install_reported_at`.
    - `PostReportOut`: `open: bool = True`.
    - `MyPostOut`: `open_reports: int = 0`, `reports_to_pause: int = 3`.
  - `app/services/review_views.py`: emit `install_blocked_at` only when `state == CLAIMED`.

## B2. Backend rules, routes, tests
`services/feed.py` and `services/views.py` are both at 500 lines. Add nothing to them.

1. **`app/core/rules.py`:** `CIRCLE_REPORTS_TO_PAUSE = 3`, `INSTALL_HOLD_DAYS = 7`, `INSTALL_REPORTS_PER_DAY = 5`.
2. **New `app/services/install_holds.py`** (must not import `post_reports`):
   - `clear(db, post, *, now=None, require_unlisted=False)`:
     - Read the open reports, mark them cleared, set `unlisted_at = None` and `relisted_at = now`.
     - For each locked held review (`CLAIMED` with `install_blocked_at` set): set `install_blocked_at = None` and `created_at = now`, push `install_fixed`, and publish `review.claimed`.
     - Push `install_back` to each other open reporter whose review already ended, unless the post is closed.
   - `fixed(db, *, post_id, owner, now=None)`. Errors:
     - 404 "That post is gone."
     - 403 "That is not your post."
     - 409 "That request is closed."
     - 409 "There's nothing to fix on this one."
   - `drop(db, *, review, reviewer)`: `feed.abandon(..., ended=REPORTED if review.install_reported_at else None)`, then set `install_blocked_at = None`.
   - `sweep(db, *, now)`: end held reviews that are older than `INSTALL_HOLD_DAYS` or whose post is closed or deleted. Set `ABANDONED` with `REPORTED`, call `release_slot(held=False)`, and push `hold_ended`.
   - `held_count(db, reviewer_id)`.
   - Repository helpers in `repositories/reviews.py`: `held_of_post` (locked), `held_due`, `held_count`.
3. **`post_reports.report(..., hold: bool = False)`:**
   - Set `install_reported_at`.
   - If `hold` and the review is `CLAIMED`, set `install_blocked_at` and don't abandon. Otherwise abandon as today.
   - Pause at `CIRCLE_REPORTS_TO_PAUSE`, counting open reports only.
   - Allow a second report only when the tester's first report was cleared. Otherwise return 409.
   - `relist` calls `install_holds.clear(require_unlisted=True)`. Remove `put_back` once nothing uses it.
   - Add `owner_fields(db, post)`, which returns `unlisted_at`, `reports` (each with `open`), `open_reports` and `reports_to_pause`. Use it in `views.my_post_view` in place of the inline code. If that creates an import cycle, put it in a new `post_report_views.py`.
4. **Routes:**
   - `report_post` takes `features: Features`, spends the `install_report_day` limit, and passes `hold = INSTALL_HOLD in features`.
   - New `POST /posts/{id}/fixed`, returning `MyPostOut`. It spends the limit, publishes `post.changed`, and commits.
   - `deps.py`: `INSTALL_HOLD = "install-hold"`.
   - `limits.py`: buckets ending in `_day` use an 86400s window. Message for the daily cap: "You have reported a lot of apps today. Try again tomorrow."
5. **Wire-up elsewhere:**
   - `api/v1/reviews.py` abandon calls `install_holds.drop`.
   - `admin_circle.py:173` calls `install_holds.clear(require_unlisted=True)`.
   - `repositories/reviews.py stale()` excludes held claimed reviews.
   - `sweeper._money` calls `install_holds.sweep` (key `holds_ended`).
   - `actions.reviews_going` subtracts `held_count`.
6. **Tests:**
   - Hold and push text.
   - A report on an installed review still ends it.
   - Two reports don't pause; three do.
   - `expire_stale` skips held reviews.
   - `fixed` resets the count, resumes held reviews and pushes both kinds.
   - The `fixed` errors.
   - Relist and admin relist resume and notify.
   - `drop` sets the end reason.
   - The sweep ends holds after 7 days and on closed requests.
   - Claim again keeps `install_reported_at`.
   - `reviews_going`.
   - The daily cap.
   - Second report allowed after Fixed, refused before it, and refused for a third.
   - API tests with and without the header, the `/fixed` contract and the new fields.
   - Update the Circle threshold tests from 2 to 3. Do NOT touch the crew test `test_report_withdraw.py:407`.
7. **Docs:** update `docs/circle.md`.
- **Checks:** `pytest`, `mypy --strict`, `ruff`, `import-linter`, `scripts/check_routes.py`, and the 500-line rule.
- **Release:** dev first. Prod only on the owner's "promote backend". Live also ships chat migrations 0046 to 0048.

## A1. App data and viewmodel
`net/Wire.kt` (499 lines), `net/Api.kt` (498) and `ui/FeedViewModel.kt` (495) are near the limit. Move whole classes out into new files.
- `net/ApiFeatures.kt`: `LIST` adds `"install-hold"`.
- Move `ApiPostReport` and `ApiMyPost` to a new `net/CircleReportWire.kt`. Then add:
  - `ApiReview`: `installBlockedAt`, `installReportedAt`.
  - `ApiMyPost`: `openReports: Int?`, `reportsToPause: Int?`.
  - `ApiPostReport`: `open: Boolean = true`.
- New `net/InstallFixApi.kt`: `Api.fixPost(postId, unlisted)` posts to `/feed/posts/$id/fixed`. If the server answers `unknown` with 404 or 405 (the live server before promote), it falls back to `relistPost` when `unlisted`.
- `domain/Request.kt`:
  - `openReports`, `reportsToPause`, and `canFix = !closed && (unlisted || openReports > 0)`.
  - `InstallReport.open`.
  - A held flag on `MyReview`.
- `viewmodel/CircleWire.kt`: map the new fields. Defaults for an old server: `openReports = reports.size`, `reportsToPause = 2`.
- `ui/ReviewModels.kt` `ReviewJob`:
  - `held = claimed && installBlockedAt != null`
  - `reported = installReportedAt != null`
  - `canReportInstall = claimed && (!reported || firstReportCleared)`
  - `canDrop = claimed && reported`
- `viewmodel/ReviewAnswerSteps.kt report()`: if the review is held, keep the job and show the snack "Sent. We'll tell you when it's fixed."
- `ui/FeedViewModel.kt`: `relistRequest` becomes `fixRequest(context, id, unlisted)`, with the snack "Done. The testers were told."
- `ui/MineCopy.kt`: a held review shows "Waiting on the developer".

## A2. Reviewer UI (after A1 and the mockup)
- New `ui/InstallHold.kt` holds:
  - `CantInstallButton`: a full-width `Secondary` under the main button on the INSTALL step.
  - `InstallHoldPanel`
  - `FixedNote`
  - `DropDialog`
- `ReviewScreen.kt`:
  - When held, the main button reads "Try Google Play again".
  - Add the drop dialog.
  - Hide `DisputeNote` when held.
- `ReviewStepGuide.kt`: show the hold panel when held, and `FixedNote` after a Fixed.
- `ReviewTrouble.kt`: when `canDrop`, show "Don't want to wait? Drop it" (held) or "Still can't install? Drop it". Remove the old report link.

## A3. Developer UI (after A1 and the mockup)
- `ui/InstallReport.kt`: new dialog copy, plus `InstallReports(request, busy, onFixed)`:
  - Lists open reports only.
  - Amber when there are open reports, red when paused.
  - An inline Fixed action when not paused and `openReports > 0`.
- `ui/RequestScreen.kt`:
  - `onRelist` becomes `onFixed`.
  - When paused, the foot shows `Primary("I fixed it")`, which opens a confirm.
- `ui/WaitingDetail.kt`: calls `feed.fixRequest`.

## Copy

**Reviewer side**

| Where | Text |
|---|---|
| Report button | Can't install |
| Report dialog | The developer sees why, not your name. Your time stops until they fix it, and nothing counts against you. |
| Hold panel | **Waiting for the developer**. You told them it won't install. Your time is paused and nothing counts against you. We'll tell you when it's fixed. |
| After Fixed | The developer says it's fixed. Try installing it again. |
| Drop dialog | **Drop this review?** Nothing counts against you, and you can take it again once it's fixed. Buttons: Drop it / Keep waiting. |

**Developer side**

| Where | Text |
|---|---|
| Banner | **{n} tester(s) can't install it**. Then the reasons, then "Check {group} is on your closed test's testers and a release is rolled out." |
| Paused banner | **Paused: {n} testers can't install it.** New testers can't take it until you fix it. |
| Fixed confirm | **Fixed it?** We'll tell the testers who couldn't install it to try again. Buttons: Yes, it's fixed / Not yet. |

**Pushes** (all `kind=feedback`)

| Push | Title | Body |
|---|---|---|
| reported | A tester can't install {app} | "{reason}. Check your testers list." |
| unlisted | {app} is paused | 3 testers can't install it. New testers can't take it until you fix it and tap Fixed. |
| install_fixed | {app} should install now | The developer fixed it. Open your review to carry on. |
| install_back | {app} should install now | The developer fixed it. It's back on Circle if you want to try again. |
| hold_ended | We let your review of {app} go | The developer didn't fix it within 7 days. Nothing counts against you. If the request was closed instead: "The developer closed the request. Nothing counts against you." |

## Risks
- **Old builds:** they work exactly as today. Their copy still says "Two reports take it off Circle", which is now wrong. Accepted.
- **Promote:** this is coupled to the chat go-live migrations.
- **Rollback:** a held claimed review expires quietly with no penalty.
- **Crews:** untouched.
- **Play:** no new permissions or data types.
