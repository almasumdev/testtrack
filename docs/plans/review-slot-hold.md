Status: approved by the owner on 2026-12-22. Where it differs from docs/mockups/review-flow.html, the page wins.

# Fair slot rule for Circle reviews

I read backend `origin/dev` at afa55aa and app `main` at 67ac524c. There is no `feat/review-page-fix` branch, but its fix is already on app `main` as bc4f755e, unreleased.

## Approach

- The review row stays `claimed`. It gains a stored end time, `held_until`, and a claim counts against the slots while that time is ahead.
- Nothing has to run for a hold to end. The count simply stops including it.
- **Rejected:** a new `held` state, or expiring the row after 1 hour. Old apps do not know a new state. They would show an expired review as "It sat unfinished for a day", and a late install could no longer be accepted.

## Problems with the proposed rules, ranked

**1. Money: a hold must not count as a sold slot.**
- `refund_due` uses `counted()`, and `release_slot(held=False)` pays nothing back for a claimed review. If holds simply joined `HOLDING`, an owner who closed during a hold would lose that reward for good.
- **Answer:** keep two counts. `counted()` stays as it is, for refunds and the owner's and admin pages. A new `taken()` (installed plus live holds) decides who can get in.

**2. 30 minutes of grace is too short for the phones out there.**
- `FeedbackWatch.schedule` runs every **2 hours**, in 2.7.26 too. The "half-hourly" comment in `ReviewChecks.kt` is out of date.
- It needs a connection. It also returns early when notifications are off, so those phones never check in the background.
- Doze and phone makers' battery savers can delay it further. I have not measured that on Samsung or Xiaomi.
- **Answer:** 30 minutes for the new app, which gets its own checks at 10, 25, 50 and 75 minutes. Builds that cannot do that get 90 minutes of grace, so 2.5 hours in total.

**3. Very old builds claim when the page is opened.**
- Builds up to 73 claimed just by looking. A hold there would block slots for nothing.
- **Answer:** only builds that send `multi-crew` (86 and up) get a hold. Older ones keep today's behaviour.

**4. Hold, expire, restart can block a small request forever.**
- **Answer:** 2 holds per person per request, then a 24 hour wait. Giving up does not reset the count. The most one person can block is 3 hours, or 5 on an old app.

**5. One phone with several accounts.**
- The database already refuses two accounts on one phone for the same request.
- **Answer:** make the limit of 2 count the account **or** the phone. Two accounts claiming in the same instant could reach 3, which is harmless.

**6. The owner closes during a hold.**
- Today the tester's row lingers as "Install from Play" for up to 3 days, and the install is then refused. That is the same complaint again.
- **Answer:** closing ends un-installed reviews at once, tells people with a live hold, and refunds the owner in full.

**7. "Full right now" conflicts with the October decision.**
- The feed hides requests nobody can take.
- **Answer:** a request full of installs stays hidden. One full only because of holds is shown with "Full right now", in the new app only. Old apps and visitors do not see it.

**8. "Can't install" and Fixed.**
- **Answer:** reporting frees the slot at once. Fixed does not hold a slot automatically, because the tester may be asleep. Tapping the button takes a new hold.

**9. The refusal text tells people to give up when 2.7.26 has no such button.**
- **Answer:** change the server text, which fixes it in every version.

**10. A phone with the wrong clock.**
- **Answer:** the server decides everything. The app corrects its displayed time from the server's `Date` header.

**11. "10 minutes left" reminder.**
- **Answer:** worth it, but sent by the phone, because only the phone knows whether the app is installed. No push when a hold ends.

## Final rules

1. Starting a review holds a slot for 1 hour. The page shows the time.
2. If the app is already installed from Play, the review starts at once, in one call.
3. Installing in time makes the slot yours. The 24 and 72 hour limits and the pacing do not change.
4. The server quietly waits 30 more minutes, or 90 for older apps, then the slot opens to others.
5. A late install still gets a slot if one is free.
6. You can start again, twice per request, then wait 24 hours.
7. At most 2 apps waiting to be installed per person and per phone.
8. If every slot is held, others see "Full right now" before downloading anything.
9. You can give up any time before sending, and the slot is free at once.
10. Reporting "can't install" frees the slot at once.
11. If the owner closes the request, un-installed reviews end, testers are told, and the owner gets those tix back.

## How it meets the rest of the app

| Case | What happens |
|---|---|
| Claims already open at go-live | `held_until` is empty, so they hold nothing and work as today. They clear within 3 days. The new app can take a hold on one with "Start again". |
| 2.7.26 | A full request is refused before Play opens. No timer is shown, and the review leaves the list after 24 or 72 hours. If the 2.5 hours pass and someone else takes the slot, the install is refused with the new text. |
| Request paused by reports | A live hold may still install. New starts and restarts are refused. |
| Owner's page | No change. Open slots and refund count installs only, and a hold costs nothing. |
| Request closing when complete | No change, since it counts approved reviews. |
| Admin panel | No change. "In progress" already includes claimed reviews. |
| Team takedown | Keeps its own messages and counts. |
| Offline | Starting needs a connection, as now. An install made offline is reported when the phone reconnects, then rule 3 or 5 applies. |

## API contract (additions only)

**`X-TT-Features`**
- Adds `slot-hold`: 30 minute grace, and full-by-hold requests appear in the feed.
- `multi-crew` without it: a hold with 90 minute grace.
- Neither: no hold.

**`POST /feed/posts/{id}/claim`**
- New body field `installed: bool = false`.
- The answer has state `claimed`, or `installed` when true.
- Repeating it within the shown hour, on the same phone, returns the same review.
- Repeating it after the hour takes a new hold.

**`ReviewOut`**, only while `claimed`
- `slot_hold`: `"held"` or `"ended"`. Null otherwise, and absent from an older server.
- `install_by`: `held_until` minus 30 minutes, null when there never was a hold. It never reveals the grace.

**`PostOut`**
- `full_now: bool = false`. `slots_open` now uses `taken`.

**409 answers**

| `details.reason` | When | Message |
|---|---|---|
| `full` | Claim, slots installed for | Every slot on this one is taken. |
| `full` | Claim, slots only held | Full right now. A slot may open within the hour, so try again later. |
| `full` | Install | Someone else took the last slot before your install reached us. Pick another app. This one leaves your list by itself. |
| `hold_cap` | 2 already waiting | You have 2 apps waiting to be installed. Install one first, then start another. |
| `hold_limit` | Third hold within 24 hours | You started this one twice without installing it. Try again tomorrow, or pick another app. |
| `closed` | Install after a close | The developer closed this request before you installed it. Pick another app. |

## Backend plan (one coder)

`feed.py` is exactly 500 lines and the limit is 500, so the claim code has to move. `repositories/reviews.py` is at 480, so new queries go in a new file.

**B1. Schema and numbers**
- `alembic/versions/0051_slot_holds.py`, after `0050_invites`:
  - `reviews.held_until`: nullable timestamptz.
  - `reviews.hold_count`: integer, not null, server default 0.
  - No backfill and no new index. Include a working downgrade.
- `db/models/review.py`: the same two columns.
- `core/rules.py`:
  - `HOLD_MINUTES = 60`, `HOLD_GRACE_MINUTES = 30`, `HOLD_GRACE_OLD_MINUTES = 90`
  - `HOLDS_AT_ONCE = 2`, `HOLDS_PER_POST = 2`, `HOLD_AGAIN_HOURS = 24`
- `core/deps.py`: `SLOT_HOLD = "slot-hold"`.

**B2. New `repositories/slot_holds.py`** (every function takes `now`)
- `held_clause(now)`: state is `CLAIMED`, `held_until > now`, and `install_blocked_at` is null.
- `taken_clause(now)`: state in `HOLDING`, or `held_clause`.
- `taken(db, post_id, now, but=None)`: `but` leaves out one review id.
- `taken_by_others(db, post_ids, now, reader_id)`: grouped by post, for the feed.
- `active_holds(db, reviewer_id, device_fp, now, but)`: matches the account or the phone.
- `claimed_of_post(db, post_id)`: `CLAIMED` and not blocked, in id order, `FOR UPDATE`, `populate_existing`.

**B3. New `services/claims.py`**

Move `claim` and `report_installed` here and re-export both from `feed.py`, since tests and scripts import them there. This module must not import `feed`.

`claim(..., installed=False, holds=True, timed=True)`:
1. Keep the post lock and every existing check. Read `now` after the lock.
2. If my row is `CLAIMED`, the shown hour is not over, it is the same phone and `installed` is false, return it unchanged.
3. `CLAIMED` on another phone with the hour still running: "You have already taken this one." An ended hold can restart from either phone.
4. My row past claimed and not `left_unstarted`: refuse as today.
5. If `taken(but=my row) >= reviews_bought`, refuse as `full`. Pick the text by whether `counted()` alone fills it.
6. For a hold, lock my existing review row first, then call `user_repo.lock_balance(reviewer)`. Then check `hold_cap` and `hold_limit`.
   - The limit applies when `hold_count >= 2` and `now < held_until + 24h`. Past that, reset the count to 0.
7. Start or restart the row with today's field resets, `created_at = now`, `held_until = now + 60 + grace`, and `hold_count + 1`.
8. If `installed`, set `INSTALLED` and `installed_at`, flush, then call `feedback_asks.hand_out`. No cap and no hold count.
9. If `holds` is false, leave `held_until` empty.

`report_installed`:
- If the row is `left_unstarted`, answer `closed` when the post is closed. Otherwise answer "This review ended before the install. Start it again from Circle." with reason `ended`.
- Then use `taken(but=this review)` for the full check. A live hold always passes.

`end_for_closed(db, post, now)`:
- For each `claimed_of_post` row, set `ABANDONED` with the existing reason `REQUEST_DELETED`. Old apps already show the right sentence for it.
- Publish `review.abandoned` on the reviewer's channel.
- If the hold was live, also push "{app} closed its request" / "You don't need to install it. Nothing counts against you."

**B4. Existing files**
- `feed.close_post`: new argument `end_claims=True`. Call `end_for_closed` after computing the refund and before `tix.move`, so accounts are still locked last.
- `takedown.take_down_post`: pass `end_claims=False`.
- `feed.abandon`: return the review as it is when it is already `left_unstarted`.
- `post_reports.report`: in the hold branch, set `held_until = when`, so clearing the block later cannot bring the old hold back.
- `repositories/posts.py`: `_not_full` and both page functions take `now` and `show_held`. With `show_held` use `HOLDING`, otherwise `taken_clause`.
- `feed_order.page`: pass both through.
- `feed_views.py` and `views.post_view`: `slots_open` from `taken`. `full_now` is true when the slots taken by others reach `reviews_bought`.
- `review_views.py`: the two new fields.
- `schemas/feed.py`: the contract above.
- `api/v1/reviews.py` claim: read `Features`, and publish `post.changed`, which it does not do today.
- `api/v1/feed.py` list: read `Features`, with `show_held` for signed-in readers only.
- `docs/circle.md`: the rules and errors.
- Leave `circle_views.my_post_view`, `refund_due`, `release_slot` and the sweeper alone. Circle already reloads every 5 minutes while open, which clears an outdated "Full right now".

## App plan (one coder)

`ReviewScreen`, `ReviewViewModel` and `FeedViewModel` are all over 480 lines with a limit of 500, so new code goes in new files.

**A1. Data**
- `net/ApiFeatures.kt`: add `slot-hold`.
- New `net/ServerClock.kt`: the offset from the `Date` header of our own host, read in the existing interceptor. It is 0 until the first answer.
- `net/Wire.kt`: `slotHold` and `installBy` on `ApiReview`, `fullNow` on `ApiPost`.
- `net/ReviewTimingApi.kt`: `installed` on `ClaimIn` and `claimTimed`.
- `FeedRules`: `HOLD_MINUTES = 60`.

**A2. Taking a review**
- Move `take` to a new `viewmodel/ReviewTake.kt`, making the few members it needs `internal`.
- Send `installed` from a fresh `InstalledApps.read(...).fromPlay`.
- For a review already claimed:
  - Claim again before opening Play when `slotHold == "ended"` or `installBy` has passed.
  - Go straight to Play when `slotHold` is null (older server) or the review is blocked.
- A refusal never opens Play.
- `ReviewJob.canGiveUp`: any claimed review with an id that was not reported. Reported ones keep "Drop it".

**A3. Background check**
- New `data/HoldCheck.kt`, modelled on `VisitPicturesWork`.
- On a hold, queue four one-time jobs at 10, 25, 50 and 75 minutes. They need a connection, have unique names per review, and share a tag.
- Each job stops if the account changed. If the app is there from Play it calls `Api.installed`. It ignores a 409 and retries when there is no connection.
- The 50 minute job, when the app is not installed, the server still says `held` and notifications are allowed, shows "10 minutes left to install {app}" / "After that your slot can go to someone else."
- Cancel on give up, on "can't install" and on sign-out.
- `FeedbackWatch.doWork`: run `ReviewChecks.report` before the notification permission check. Correct the "half-hourly" comment.

**A4. Screens**
- New `ui/ReviewHold.kt`, shown from `ReviewStepGuide` for a claimed review that is not installed or blocked:
  - Running: "Slot held for you" / "Install it by 3:40 PM, or the slot opens to others." Button "Get it on Play".
  - Over: "Your hour is up" / "Start again to hold a slot, if one is still free." Button "Start again".
- `rememberReviewNow`: also tick while a hold runs.
- `ReviewStartRules`: first line "Install it within 1 hour to keep your slot." Leave it out when the app is already on the phone.
- `GiveUpDialog` for a claimed review: "Your slot opens to others. Nothing counts against you."
- `FeedRequestCard`: note "Full right now" when `fullNow`.
- Preview page: the line "Full right now. A slot may open within the hour." The button stays on, since the server decides.
- `MineCopy.mineDeadline`: show the time left while held. When over, `mineNext` says "Start again for a slot".

## Tests

**Backend rules**
- Two people claim the last slot at once on real connections, and one gets it.
- A claim and a late install race for the last slot, and one gets it.
- An install in grace succeeds on a full request.
- After grace, another person can claim. A late install works if a slot is free and is refused if not.
- `installed=true` on the last slot, and with a ready-written text.
- A repeated claim returns the same review and does not add to the count.
- A third hold is refused by account and by phone. Two claims at once by one account on different requests respect the cap.
- `hold_limit` survives a give up and clears after 24 hours.
- Grace is 30, 90 or none by header.
- "Can't install" frees the slot, and Fixed does not bring the hold back.

**Backend money and views**
- Closing during a hold refunds in full, once, and the ledger adds up.
- A takedown during a hold sends one message.
- The feed shows, hides and marks a held-full request by header, and hides it from visitors.
- The owner's page does not change during a hold.
- Migration up, down and up.

**Existing tests to update**
- `test_play_reviews.py`, "opening a review holds no slot…"
- `test_audit_races.py`, the last slot test. Both assert today's rule.

**App unit tests**
- When to claim again: held, over, null, blocked.
- `canGiveUp` in every state.
- Clock offset, My reviews lines, and decoding an older server's answer.

Follow your compile-only rule for the app. I would run the backend tests, since CI requires them before dev.

## Order and rollback

1. Build B1 to B4 in order. The app can be built at the same time against the contract.
2. Codex review of the backend: locks, money and a migration.
3. Push to dev, rehearse the migration on a live copy, and try it with the debug app and with 2.7.26.
4. Promote the backend on your word. It protects 2.7.26 users straight away.
5. Release the app. It also works against the old backend.

**Rolling back** means putting the previous image back and leaving the new columns. The old code ignores them, claims go back to holding nothing, and no tix are affected. The new app hides the timer when the fields are missing.

**Remaining risks**
- Every claim now makes open Circle screens reload.
- Deleting a member while they claim could deadlock. `deadlock_retry` covers the claim.
- There is no Play policy or new permission impact.

## For the owner to confirm

1. Older apps hold for 2.5 hours in total. A shorter time means more people refused after downloading.
2. Closing a request ends reviews that are not installed yet, even inside their hour.
3. "Full right now" appears only when holds are the reason. Requests full of installs stay hidden.
