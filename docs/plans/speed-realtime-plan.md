# Speed + realtime plan, 2026-12-05

Owner: "every tab slow, things load every time, not realtime". Reverses the 11-12 decision d7ee9e7c ("saved lists only offline"): cache first online too, owner asked for it.

Causes (planner): GET /crews ~200-300 queries per crew (per-member progress re-reads crew rows; finished crews too); /me/actions repeats it; app draws ApiCache only offline (Api.kt:394); Circle 6 sequential calls, 4 slow endpoints (N+1); socket reconcile reloads every screen twice on start; duplicate /me and /me/actions on start; 401->refresh->retry on first call after 15 min; PackageManager calls on main thread; profile ranks every user; missing realtime events (crew visits, feedback, appeals, admin crew actions, open crew count, private visits); 60 s polls everywhere.

## App
- A0 Refresh token before expiry: store expiresAt in ApiSession.remember/load (clear on clear/dropTokens); ApiRefresh.ensureFresh() (refresh if now > expiresAt-30s); call at top of authed Api.sendText/sendEmpty; replace runCatching { Api.me() } in Live.freshToken with ensureFresh(). Keep 401 fallback.
- A1 Shared cache-first read: ApiCache.writtenAt(path); Api.recent<T>(path, maxAgeMs, sameDay) (offline -> last(afterFailure=true); else null if missing/future/too old/not today); wrappers recentCrews (same day), recentCrewRecords/recentApps (any age), recentPosts/MyReviews/Waiting/Disputes/MyPosts (6 h), recentActions (same day; actions() becomes kept). Call from IO only. Fix the "offline only" docs.
- A2 Crew draws cache first (CrewViewModel init launch IO recentCrews -> apply(fromCache=true) unless fresh seen; skip tabs.answered/keepChatsOf on cache; CrewTabState.seeded for the slide). Update androidTests expecting shimmer online.
- A3a Circle cache first (recent* off main) + parallel calls (async per part, posts first, drop Api.me()).
- A3b Circle reloads only what an event touched (LiveReload.startBatched, route by event type).
- A4 Apps + Records cache first; private tests/volunteers start with /crews not after.
- A5 Hud header cache drawn online; TabCounts seeded from recentActions; load(force) dedupe (in flight / <5 s).
- A6 Socket: reconcile only after an unexpected drop (closingOnPurpose flag); shell-level crew channel watcher so crew events reach every tab.
- A7 InstalledApps.warm off main thread (ConcurrentHashMap), called from CrewViewModel.apply.
- A8 (optional) Coil uses Api.http.
- A9 (last, after R1-R3 on dev) polls off; crew 5 min safety + midnight reload; Circle 5 min safety.

## Server (branch from origin/dev; dev only; no migrations)
- S0 Timing middleware: log path, ms, query count for >300 ms.
- S1 CrewReads: crew-wide rows read once (absences, handed, reports, out_nights, excuses) passed through visits.nights/progress and skips; crew_view and actions._crew build one per crew. Output-equality + query-bound tests.
- S2 Batch owners and icons per crew (user_repo.by_ids, seat_repo.icons_by_app) into seat_view.
- S3 (only if S0 still shows it) one crew-wide visits read.
- S4 Circle endpoints batched (reviews/mine, feed/posts/mine, reviews/waiting, disputes to_judge). Same response shapes; query-bound + equality tests.
- S5 Profile rank via one count query instead of board().
- R1 crew.visit event on crew channel after counted visit / picture (after S1-S2).
- R2 announce from feedback, appeal, admin crew actions, appeal decisions; seat.mine to owner on admin put-back/refuse.
- R3 open.changed on feed channel for FILLING crews {id, taken, seats}; app filter adds it.
- R4 private.changed to owner on private visit.
- R5 (optional) change socket subscriptions without reconnect.
