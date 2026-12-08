# Invite a developer (invite link with tix reward)

Plan for the ASO plan's week 2 agent item 2 (docs/aso-plan-2026-11.md). Built in week 3, reviewed by Codex because it moves tix, shipped on the owner's word (week 7).

## Approach

A signed-in member taps "Invite a developer" on the You page. The system share sheet opens with a short text and the Play link. The link carries an invite code in Play's `referrer` parameter. On the new phone the app reads that code once through the Play Install Referrer API and sends it with its first `POST /auth/session`. The server links the two accounts only when this sign-in creates the account and this phone is new: the starter tix claim succeeded and no other account has ever signed in on this phone. A sweeper stage pays both people once the new person's first crew seat reaches its day 1. The inviter's reward has a cap per rolling 30 days. Every payment is one ledger row per person, keyed on the invite id.

**Rejected alternative:** pay at sign-in, or at the first seat taken, and claw it back if the crew never starts. Paying on install is what the ASO plan's "Don't" list forbids, and Play's policy names incentivised installs as manipulation. Claw-backs also write negative rows that can fail on a spent balance. Paying late, from the sweeper, needs no reversal at all.

## Amounts (owner-tunable constants, `app/core/rules.py`)

| Constant | Value | Why |
|---|---|---|
| `INVITE_REWARD_NEW` | 50 | The new member: 120 starter minus a 100 seat leaves 20; 50 more covers a first feedback request or half the next seat. |
| `INVITE_REWARD_INVITER` | 50 | Half a seat. Two invites that start a crew earn a free seat. |
| `INVITE_MONTHLY_CAP` | 5 | Inviter rewards paid per rolling 30 days, so at most 250 tix (2.5 seats) a month. |
| `INVITE_CAP_DAYS` | 30 | The rolling window for the cap. A rolling window avoids a burst on the 1st. |
| `INVITE_START_DAYS` | 60 | The new member has this long from account creation to start a crew, then the invite expires. |

For scale: a whole fortnight of volunteering pays 70 (14 x 5). The app never hardcodes these numbers. The server sends them (`GET /me/invite`, `SessionOut.invite_tix`), so a change needs no app build, and there is no mirror to keep in step.

## Rules (what the code must do)

**Link** (at `POST /auth/session`, same transaction as the sign-in). All of these must hold, otherwise do nothing and still sign in normally:
1. The account was created by this call. A signed-in user who existed before the install is never linked.
2. `device_fp` is 64 chars, and `starter.claim` returned True in this same call, so this is the phone's first account.
3. No other account, deleted ones included, has a session or a starter grant on this `device_fp`. This catches phones from before starter grants existed, and the inviter's own phone.
4. The code matches `^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}$` after `strip().upper()`, belongs to a live (not deleted) account, and that account is not the invitee.
5. The insert uses `on_conflict_do_nothing` on `uq_invites_invitee` and `uq_invites_device`, so two racing sign-ins make one row.

**Pay** (sweeper stage, one transaction per invite):
1. The trigger is "first crew starts": one of the invitee's seats has `state = confirmed`, or `state = removed` with `decided_at >= start`. It must be in a crew with `filled_at` not null, have `owner_since` null (not moved to them by an admin transfer), and have `days.seat_start(crew.filled_at, seat.joined_at, seat.timezone) <= now`. That is the invitee's own day 1, at their midnight. A crew sent back to filling has `filled_at = None` and does not count. Volunteering does not count: only a seat they paid for with their own app.
2. Void `same_phone` if any phone of the invitee (session fingerprints plus `seat.device_fp`) is one the inviter has a session on.
3. Void `inviters_app` if the inviter has ever had a seat, in any state, with the same `package_name`.
4. Void `invitee_gone` if the invitee is deleted.
5. Otherwise pay the invitee `INVITE_REWARD_NEW`. Pay the inviter `INVITE_REWARD_INVITER` unless the inviter is deleted (outcome `inviter_gone`) or already has `INVITE_MONTHLY_CAP` paid inviter rewards with `closed_at > now - 30 days` (outcome `capped`). The new member is still paid when the inviter is capped.
6. Expire: pending invites with `created_at < now - INVITE_START_DAYS` become `void` / `expired`. This runs after paying in the same stage, so a sweeper outage never expires an invite that already qualified.

**Ledger reasons** (both added to `tix.ONCE_PER_CAUSE`, `ref_id = str(invite.id)`): `invite_joined` (invitee) and `invite_sent` (inviter). Notes: "Invite reward: your first crew started." and "Invite reward: a developer you invited started their first crew."

## Backend

Branch: **`feat/invite-link` off `origin/main` (d273e06)**. The working tree is on `feat/vps-pictures`, which is already fully merged into `origin/main` and 192 commits behind it. Local `main` is stale (086b035). Do not branch from either. `git fetch && git switch -c feat/invite-link origin/main`; the tree is clean, and no stash is needed. For the dev server, merge into `dev` (`origin/dev` = `origin/main` plus 5 video-seed commits, same alembic head 0049). Production only on the owner's word via `scripts/promote.sh` (note that promote also carries those 5 seed commits).

### B1. Schema, model, constants, labels

Files:
- `app/db/models/invite.py` (new): `Invite(Base, Timestamped)`, table `invites`:
  - `id` uuid7 pk.
  - `inviter_id` FK users RESTRICT, not null.
  - `invitee_id` FK users RESTRICT, not null, `UniqueConstraint uq_invites_invitee`.
  - `device_fp` String(64), not null, `UniqueConstraint uq_invites_device`.
  - `code` String(12), not null.
  - `state` String(16), not null, default `"pending"`, `CheckConstraint state in ('pending','paid','void')`.
  - `outcome` String(24), default `""`. Values: `paid`, `capped`, `inviter_gone`, `same_phone`, `inviters_app`, `invitee_gone`, `expired`.
  - `seat_id` FK seats SET NULL, nullable.
  - `invitee_tix` Integer, default 0.
  - `inviter_tix` Integer, default 0.
  - `closed_at` timestamptz, nullable.
  - Indexes: `ix_invites_inviter (inviter_id, closed_at)`, `ix_invites_seat (seat_id)`, and partial `ix_invites_pending (created_at) where state = 'pending'`. Each gets an `# EXPLAIN:` comment.
- `app/db/models/user.py`: `invite_code: Mapped[str | None] = String(12), nullable`, plus `UniqueConstraint("invite_code", name="uq_users_invite_code")`. It is minted lazily, so existing users need no backfill.
- `app/db/models/__init__.py`: export `Invite`.
- `alembic/versions/0050_invites.py`, `down_revision = "0049_install_holds"`. Upgrade: add the column and the unique constraint, then create the table and its indexes. Downgrade: drop the table, then the constraint and the column. Write a docstring in the style of 0045/0049 (why, the lock behaviour, the downgrade). No data moves.
- `app/core/rules.py`: a new `# --- invites` section with the five constants above and why-comments.
- `app/services/tix.py`: add `"invite_joined"` and `"invite_sent"` to `ONCE_PER_CAUSE`.
- `app/services/admin_ledger.py` `LABELS`: `"invite_joined": "Joined by invite, first crew started"`, `"invite_sent": "Invited a developer who started a crew"`.

Check: `alembic upgrade head`, then `downgrade -1`, then `upgrade` on a scratch DB. Also `mypy --strict`, `ruff`, import-linter, and the tests/db migration tests.

### B2. Link at sign-in, and `GET /me/invite`

Files:
- `app/repositories/invites.py` (new, SQL only):
  - `by_code(code) -> User | None` (live users only).
  - `set_code_if_missing(user_id, code) -> str | None`: `UPDATE users SET invite_code=:c WHERE id=:id AND invite_code IS NULL RETURNING invite_code`, inside `db.begin_nested()`, returning None on `IntegrityError`.
  - `phone_known_elsewhere(device_fp, user_id) -> bool`: any `Session` or `StarterGrant` on the fp with `user_id !=` the given one, deleted users included.
  - `insert(...) -> bool`: `on_conflict_do_nothing`, returns whether a row was made.
  - `pending_for_invitee(user_id) -> Invite | None`.
  - `counts_for_inviter(user_id, since) -> (paid_recent, waiting)`.
- `app/services/invites.py` (new):
  - `CODE_ALPHABET`, `new_code()` (`secrets.choice`, 8 chars), `normal(code) -> str | None`.
  - `link(db, *, invitee, code, device_fp) -> bool`: Link rules 3 to 5. It never raises for a refusal; it logs `invite_refused reason=...` without the code. On success, `notify.tell(inviter, title=f"{name} joined from your invite", body=f"You both get {INVITE_REWARD_INVITER} tix when their first crew starts.", kind="invite", ref=str(invite.id))`. The name comes from `names.py`, falling back to "Someone". The title uses the inviter amount; the body says "You both get" only when the two amounts are equal, otherwise it states each.
  - `code_for(db, user) -> str`: return the existing code, else up to 5 tries of `set_code_if_missing`, then re-read.
  - `view(db, user) -> InviteOut`.
  - `state_for(db, user) -> tuple[Literal["linked","none"], int]`: `"linked"` with `INVITE_REWARD_NEW` while the user has a pending invite as invitee.
- `app/services/auth.py` `sign_in`: add the `invite_code: str = ""` kwarg. Track `created = True` in the `user is None` branch. Refactor the starter block to `claimed = len(device_fp) == 64 and await starter.claim(...)` with the same move. Then `if created and claimed and invite_code: await invites.link(db, invitee=user, code=invite_code, device_fp=device_fp)`, before `_issue`. Add `async def invite_state(db, user)` delegating to `invites.state_for`.
- `app/schemas/auth.py`:
  - `SessionIn.invite_code: str = Field(default="", max_length=16)`.
  - `SessionOut.invite: Literal["linked","none"] = "none"` and `invite_tix: int = 0`.
  - `Wire` does not forbid extra fields, so an old server ignores the new field, and old apps simply do not send it.
- `app/api/v1/auth.py`: pass `invite_code=body.invite_code`; read `invite_state` before the commit, like `starter_state`.
- `app/schemas/invite.py` (new):
  - `InviteOut`: `code`, `reward_new`, `reward_inviter`, `monthly_cap`, `paid_recent`, `waiting`.
- `app/api/v1/invites.py` (new): `GET /me/invite`, `response_model=InviteOut`, with a docstring (check_routes). It calls `invites.view`, then `db.commit()` (it may have minted the code). Register it in `app/api/v1/router.py`.

Edge cases: an empty or garbage code; a code of a deleted account; a code from the person's own other account on the same phone (refused by rule 3); a phone with no fingerprint; two sign-ins at once (unique constraints); code-mint collision (retry). The sign-in must never fail because of the invite.

Tests: `tests/services/test_invite_link.py`, `tests/api/test_invite_api.py`. Model them on `tests/services/test_same_phone.py`, which monkeypatches `security.verify_google_token`.

### B3. Payment sweep

Files:
- `app/repositories/invite_pay.py` (new):
  - `due_ids(now)`: pending invites joined to invitee seats in (`confirmed`, `removed`) with `owner_since is null`, joined to crews with `filled_at is not null`; distinct ids. Add an EXPLAIN comment.
  - `locked(invite_id)`: `with_for_update`.
  - `candidate_seats(invitee_id)`: seats plus crews.
  - `phones_of(user_id) -> set[str]`: non-empty session fingerprints.
  - `inviter_had_package(inviter_id, package) -> bool`.
  - `paid_recent(inviter_id, since) -> int`.
  - `expire(before, now) -> int`: a bulk UPDATE.
- `app/services/invite_pay.py` (new): `due_ids`, `pay_one(db, invite_id, *, now) -> Invite | None`, `expire(db, *, now) -> int`. The order inside `pay_one` is fixed:
  1. Lock the invite row; return None unless it is `pending`.
  2. Find the earliest qualifying seat (rule Pay 1); return None if there is none yet.
  3. Run the void checks in order: `invitee_gone`, `same_phone`, `inviters_app`. A void sets `state='void'`, `outcome`, `closed_at` and pays nobody.
  4. `user_repo.lock_balances([inviter_id, invitee_id])`. Accounts are locked last, in id order, per `services/lock_order.py`.
  5. Count the cap after the inviter's row is locked. This is what makes two payouts for one inviter serial.
  6. `tix.move(invitee, ...)`, then `tix.move(inviter, ...)` unless `capped` or `inviter_gone`.
  7. Set `state='paid'`, `outcome`, `seat_id`, `invitee_tix`, `inviter_tix`, `closed_at=now`.
  8. Notify both, and return the invite.
- Push copy:
  - Invitee: title `"Invite reward: 50 tix"`, body `"Your first crew started. You and the friend who invited you both got tix."` If the inviter got nothing, the body is `"Your first crew started, so your invite tix are here."`
  - Inviter: title `"Invite reward: 50 tix"`, body `"{name} started their first crew. Thanks for inviting them."`
  - Capped inviter: title `"Invite limit reached"`, body `"{name} started their first crew. You've had 5 invite rewards in the last 30 days, so only they got tix this time."`
  - Amounts and the cap come from the rules constants. All pushes use `kind="invite"`; the app's `PushService` opens the app for an unknown kind, so check that it does nothing odd.
- `app/services/sweeper.py`:
  - New stage `_invites(db, now)`, built like `_money`: `_each(db, "invite", await invite_pay.due_ids(db, now=now), lambda i: invite_pay.pay_one(db, i, now=now), failed)`. Then `expire` and `commit`, and raise `ItemsFailedError` if anything failed. It returns `{"invites_paid": n, "invites_expired": m}`.
  - Insert it in `_STAGES` right after `_volunteers`. It is not in `_NEEDS`.
  - Mention it in the module docstring.

Tests: `tests/services/test_invite_pay.py`. Use the crew helpers in `tests/services/test_mid_run_seats.py` and `test_crew_prod_access.py`.

### B2 and B3 run in parallel after B1

They touch separate files. `auth.py` belongs to B2 only, and `sweeper.py` to B3 only. B3's tests make invite rows directly through the model.

### Backend tests (named, Postgres)

`test_invite_link.py`:
1. A new account on a fresh phone with a valid code makes one pending invite, and `SessionOut.invite == "linked"` with `invite_tix == 50`.
2. An existing account signing in with a code: no invite (rule Link 1).
3. A second account on a phone that already gave starter tix: no invite.
4. A phone with sessions from another account but no starter grant (the pre-grant era): no invite.
5. No fingerprint, or a short one: no invite, sign-in still works.
6. Unknown code, malformed code, lowercase code (accepted), deleted inviter's code: the right outcome each, sign-in still works.
7. Two concurrent first sign-ins racing on one phone: at most one invite row (two sessions, like other race tests).

`test_invite_pay.py`:
1. The crew is full but before the invitee's day 1: nothing paid. After their midnight: both paid. The ledger rows have reasons `invite_joined` and `invite_sent` with `ref_id == invite.id`, and `tix.audit` balances equal the ledger sums.
2. The crew is sent back to filling (`filled_at None`): not paid.
3. `pay_one` twice, and two concurrent sweeps: paid exactly once (state check plus idempotency key).
4. Cap: with 5 inviter rewards in 30 days, the 6th pays the invitee only (outcome `capped`). Thirty days later the next one pays the inviter again.
5. The invitee later signs in on the inviter's phone: void `same_phone`, nobody paid.
6. The invitee's seat is for a package the inviter once had a seat for: void `inviters_app`.
7. Invitee deleted: void. Inviter deleted: invitee paid, outcome `inviter_gone`.
8. Past `INVITE_START_DAYS` with no start: void `expired`, and a later start pays nothing.
9. A seat removed mid-run (`decided_at` after its start) qualifies. A seat rejected before the run does not. A seat with `owner_since` set does not.
10. A volunteer stint alone never pays.

`test_invite_api.py`:
1. `GET /me/invite` returns a stable code across calls and the five numbers.
2. Code collision: monkeypatch `new_code` to return a taken code first; the second try wins.
3. `POST /auth/session` with `invite_code` through the wire.
4. A request without the field still works.

The sweeper test asserts that `run_once` returns `invites_paid`.

## App

Branch: `feat/invite-link` off `main` (a42fee13). It merges to `main` only when the owner says to ship (ASO plan week 7). Follow docs/app-rules.md: layers, 500 lines, `Tt.colors` only, 48dp tap areas through the shared row (`TileRow` already does this).

### A1. Link and referrer rules (pure, `domain/`)

- `app/src/main/java/com/eazyverse/testtrack/domain/InviteLink.kt` (new, no `android.*`):
  - `const val INVITE_PARAM = "tt_invite"`.
  - `const val INVITE_LISTING = ""`: the custom store listing's URL name, once the owner creates it (ASO item 3). Blank means it is left out.
  - `fun inviteLink(packageName: String, code: String?): String`. With a code: `https://play.google.com/store/apps/details?id=<pkg>&referrer=<urlencoded "utm_source=invite&utm_medium=app&utm_campaign=invite_a_developer&tt_invite=CODE">`, plus `&listing=<INVITE_LISTING>` when not blank. Without a code: the same URL with no referrer. Use `java.net.URLEncoder` (UTF-8), which is not Android.
  - `fun inviteCodeFrom(referrer: String?): String?`. Split on `&`, then on `=`. If there is no `=` but there is a `%3D`, URL-decode once first. Uppercase the value and match `^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}$`. Return null for organic installs (`utm_source=google-play&utm_medium=organic`), blank or garbage.
  - `fun inviteShareText(link: String, rewardEach: Int?): String`:
    - With a reward: `"I use TestTrack to run Google Play closed tests with other developers. Join with my link, and when your first crew starts we both get $rewardEach tix: $link"`.
    - Without (signed out, or info not loaded): `"I use TestTrack to run Google Play closed tests with other developers. Get it here: $link"`.
    - Never say "install" with a reward, and never promise production access.
- `app/src/test/java/com/eazyverse/testtrack/domain/InviteLinkTest.kt`: build, then parse round trip; still-encoded referrer; organic referrer gives null; lowercase is normalised; wrong length gives null; the listing param appears only when set; share text contains no em dash (U+2014), no middle dot (U+00B7) and no "install".

### A2. Read the referrer and send it at sign-in

- `gradle/libs.versions.toml`: add `installReferrer = "2.2"` (use the latest stable on Maven at build time) and the library `com.android.installreferrer:installreferrer`. `app/build.gradle.kts`: add `implementation(libs.install.referrer)`.
- `data/InstallInvite.kt` (new), prefs `"install_invite"`, keys `read`, `code`, `sent`:
  - `suspend fun pending(context): String?` returns null once `sent`. If not yet `read`, it connects `InstallReferrerClient` inside `withTimeoutOrNull(3_000)` and `suspendCancellableCoroutine`:
    - `OK`: parse with `inviteCodeFrom` and store `read = true` and the code.
    - `FEATURE_NOT_SUPPORTED` or `DEVELOPER_ERROR`: store `read = true` with no code.
    - `SERVICE_UNAVAILABLE`, a disconnect or the timeout: leave `read` false so a later launch retries.
    - Always `endConnection()`, and catch everything. It must never throw into sign-in.
  - `fun warm(context)`: on `AppScope`, call `pending` once if not `read`. Called from `App.onCreate`. The Play referrer is kept about 90 days, and a guest may sign in much later.
  - `fun markSent(context)`.
  - Debug only (`BuildConfig.DEBUG`): `fun debugSet(context, code)`. `MainActivity` calls it when the launch intent has the extra `debug_invite`, so it can be tested on our own AVD with `adb shell am start ... --es debug_invite ABCD2345`. It compiles away in release.
- `net/Wire.kt`:
  - `SessionIn` gets `@SerialName("invite_code") val inviteCode: String = ""`. The default is not encoded, so it is omitted when blank.
  - `Tokens` gets `val invite: String = "none"` and `@SerialName("invite_tix") val inviteTix: Int = 0`.
- `net/Api.kt` `signIn(idToken, deviceFp, inviteCode: String = "", generation)`: pass the code through.
- `net/ApiAuth.kt` `exchangeOrThrow`:
  - `val invite = InstallInvite.pending(context).orEmpty()`, then pass it to `Api.signIn`.
  - After success, `InstallInvite.markSent(context)` (any account: the server only links a new one, so the code is spent either way) and `StarterNotice.heardInvite(context, user.uid, tokens.invite, tokens.inviteTix)`.
- `data/StarterNotice.kt`: extend the existing helper rather than adding a second one.
  - `@Volatile private var invited: Pair<String, Int>?`.
  - `heardInvite(context, account, invite, tix)`: set when `invite == "linked"`, `tix > 0`, and this account was not yet told (own prefs key `"invite:$account"`).
  - `takeInvite(context, account): Int`: returns the tix and marks the account told, or 0.
  - Update the class doc to cover both notices.

Edge: a phone with no Play Store, or a sideloaded install, gives `FEATURE_NOT_SUPPORTED` and no code. That is fine.

### A3a. The You page row (parallel with A3b once A1 is done; needs B2 on dev to try)

- `net/InviteApi.kt` (new): `@Serializable data class InviteInfo(code, @SerialName("reward_new") rewardNew, @SerialName("reward_inviter") rewardInviter, @SerialName("monthly_cap") monthlyCap, @SerialName("paid_recent") paidRecent, waiting)` and `suspend fun Api.invite(): InviteInfo = get("/me/invite")`. Follow `RecordApi.kt`, and check that `get` is reachable from an extension. If not, add the call inside `Api` the way the other `me` calls are.
- `viewmodel/InviteViewModel.kt` (new):
  - `var info by mutableStateOf<InviteInfo?>(null)`.
  - `fun load(context)`: only when `ApiAuth.ensureIfPossible`; it fails quietly.
  - `suspend fun shareText(context, signedIn: Boolean): String?`:
    - Signed out: the plain text.
    - Signed in: use `info`, or load it with a 5 s timeout, then `inviteShareText(inviteLink("com.eazyverse.testtrack", code), rewardNew.takeIf { it == rewardInviter })`. Use the release package literally (move `PACKAGE` from `ui/StudioLinks.kt` into `domain/InviteLink.kt` as `const val PLAY_PACKAGE` and have StudioLinks use it), never `BuildConfig.APPLICATION_ID`, which differs in debug.
    - Return null on failure.
- `ui/StudioLinks.kt`: add `internal fun shareText(context, chooserTitle, text)`, using `ACTION_SEND` `text/plain` and `Intent.createChooser(...)` with `FLAG_ACTIVITY_NEW_TASK` in `runCatching`. It is the only share helper in the app; none exists today. Do not touch `openStoreLink`: it already names `com.android.vending`, and any new code that opens a Play listing must go through `openStoreLink`/`openPlayListingOf`.
- `ui/MeSettings.kt` `SupportGroup`:
  - Add `SupportRow.INVITE` right after `RATE`.
  - The row is `TileRow(Lucide.UserPlus, "Invite a developer", subtitle = ..., end = RowEnd.OUT, onClick = onInvite)`.
  - Subtitles: signed in with info `"They get $rewardNew tix when their first crew starts, and so can you"` (different amounts: `"They get $rewardNew tix when their first crew starts, and you can get $rewardInviter"`); signed in and capped (`paidRecent >= monthlyCap`) `"Friends still get $rewardNew tix when their first crew starts"`; signed out, or info missing, `"Send TestTrack to a developer friend"`.
  - New params: `inviteLine: String?` and `onInvite: () -> Unit`, passed down from `MeSettings` and from the signed-out branch of `MeBody`. `MeBody` stays stateless.
- `ui/MeScreen.kt`:
  - Own `val invite: InviteViewModel = viewModel()`, and `LaunchedEffect(vm.signedOut) { if (!vm.signedOut) invite.load(context) }`.
  - Build the line with a small pure function, and pass `onInvite`.
  - The `onInvite` coroutine calls `invite.shareText(...)`, then `shareText(context, "Invite a developer", it)`. On null it shows `Snacks.show(...)` with "Your invite link didn't load. Try again."
- Check: open the You page signed in and signed out; tap the row; the share sheet shows the text; paste the link into a note and check the referrer is encoded. Run analyze and `check_app.py`.

### A3b. "You were invited" card on the sign-in sheet (after A2)

- `viewmodel/SignInUi.kt`: `SignedIn` gets `invitedTix: Int = 0`.
- `viewmodel/AuthViewModel.kt`: `invitedTix = StarterNotice.takeInvite(context, AuthRepo.uid)`.
- `ui/SignInSheet.kt`: the auto-close `LaunchedEffect` waits for OK when `ui.starterUsed || ui.invitedTix > 0`.
- `ui/SignInParts.kt`:
  - Turn `StarterCard`'s frame into one `NoticeCard(icon, tone, title, body)`, used by `StarterCard` and the new `InvitedCard(tix)`. One shared component, not a copy.
  - `InvitedCard`: `Lucide.Ticket`, `Tone.OK`, title "You were invited", body "When your first crew starts, you and the friend who invited you both get $tix tix."
  - `SignedIn` shows whichever applies. The two cannot both be true, because an invite needs the starter claim.
- Check: on our own AVD, with a debug build against dev, `--es debug_invite <code of a dev account>`, then a fresh dev account. The card shows once; signing out and in again does not show it again.

## Order

```
B1 ──┬── B2 ──┐
     └── B3 ──┴── merge to dev, CI, Deploy dev ── device check of A2/A3 against dev
A1 ──┬── A2 ── A3b
     └── A3a
```

- A1 can start at once, in parallel with B1.
- B2 and B3 run in parallel after B1: one coder each, separate files.
- A2 and A3a run in parallel after A1 (A2 owns `Wire.kt`, `Api.kt`, `ApiAuth.kt`, `StarterNotice.kt`; A3a owns `MeSettings.kt`, `MeScreen.kt`, `StudioLinks.kt`, plus new files).
- A3b goes after A2.
- Then Codex reviews backend and app together.
- Production backend before any app release that shows the row. An old server makes the row fall back to the plain share, so nothing breaks, but nobody would be paid.

## Risks

- **Play policy.** "Incentivized installs" is named as manipulation under User Ratings, Reviews and Installs. We pay only on a started crew (a seat bought with tix, for a real app on Play closed testing), never on install, rating or review. The share text never ties tix to installing. Codex should confirm the current wording of the policy.
- **Fake phones.** A factory reset or a second Android user gives a new `ANDROID_ID`. The reward still needs a new Google account, a real app visible to the testers group, a 100 tix seat and a crew that fills, and the inviter side is capped at 5 per 30 days. `tix_watch` can later flag an inviter with many links from new accounts in a day (not in this build).
- **Existing users.** The column is nullable and minted on first use; there is no backfill, and existing accounts can invite at once. Existing accounts can never be linked as invitees.
- **Migration.** One nullable column, one unique constraint on a small `users` table, and one new table. It is reversible and runs behind `env.py`'s `lock_timeout`. Rehearse on dev first.
- **Data.** The invite row holds two account ids, the phone hash (already kept in `starter_grants`) and the code. Erasing an account keeps the row, like the ledger it explains. Ask the owner to glance at Data safety: no new data type is collected (the referrer is not personal data), so no change is expected.
- **Sign-in.** It must never wait more than 3 s on the referrer, or fail because of an invite. Both points are in the tests and the review.
- **Permissions.** The Install Referrer library adds `BIND_GET_INSTALL_REFERRER_SERVICE` (normal, not runtime). No new runtime permission.

## For the Codex review

1. `invite_pay.pay_one`: the lock order (invite row, then accounts in id order, nothing else after), the cap counted after the inviter's lock, idempotency on rerun and on two concurrent passes, and no payment on a voided or expired invite.
2. The "first crew starts" check: `seat_start` with `joined_at` and the seat's own zone, removed versus rejected seats, `owner_since`, and crews sent back to filling.
3. `invites.link`: only on account creation plus a starter claim in the same call; the phone checks include deleted accounts; race-safe inserts; sign-in never fails.
4. The migration: up and down, unique constraint naming, an FK index on every foreign key.
5. The app: the referrer read cannot block or crash sign-in; the code is sent once; no personal data in the link; the debug hook is release-dead; the share text and the Play policy wording.
6. Copy: no em dashes, no middle dots, nothing that rewards an install.

## Owner decisions (defaults chosen, change any)

1. Amounts: 50 for the new member, 50 for the inviter, inviter cap 5 per rolling 30 days, 60 days to start a crew.
2. When the inviter is capped, the new member is still paid (default yes).
3. "Starts" means the new member's own day 1 arrives (default). The stricter option is after their night 1 is counted.
4. Add `&listing=<name>` to the invite link once the shared-link custom store listing exists (ASO week 2 item 3). The owner creates it and gives the name.
5. House rule: show two mockup frames (the You page row, the sign-in card) before A3a/A3b are built. Both reuse existing components, so this can be skipped if the owner prefers.
