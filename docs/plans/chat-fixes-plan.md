# Crew chat fixes, 2026-12-05

Owner picks: 1A (cached open, no hint), 2A+2B (slide in at bottom; "N new" pill when scrolled up), 6B (offline queue), removed members lose chat access, block both ways. Mockup: docs/design/chat-fixes/index.html. Nothing goes live without the owner's word; server work lands on dev only.

## Server (H:\_group_projects\tt_wt_chatlive, branch feat/chat-live)

S1. Unread
- crew_chat.post (~:387/412): do NOT advance the sender's read marker on send (own messages are already excluded in repositories/chat_reads.py:47). Remove the upsert read_rev=msg.rev (keep the member upsert if needed for other fields).
- mark_read: read old mark, raise_read (never goes back), and if it moved publish(user_channel(user.id), "chat.read", {"crew_id", "read_rev"}, to_admin=False). Publish last (lock order: member row, then user channel row).
- chat_reads.py:47 and chat_push.deliver: also skip staff_id == user_id (panel posts by the reader's own staff account).
- If crew_chat.py passes 500 lines, move mark_read/set_muted into services/chat_marks.py.

S2. Access
- chat_access.py:63-74: removed seat holders and volunteers who left lose read/post/pictures/live/badge/push for that crew's chat. Centralise one live-membership check used by chat reads, posts, pictures (uploads.py:365 owner bypass included for chat pictures), ws crew channel, unread counts, push recipients.
- Exception: former members may still CREATE reports (message or person) for 7 days after leaving, so abuse can be reported. Reports stay open to banned and not-yet-agreed members too (no ban/rules gate on reports); keep rate limits and dedupe.

S3. Block both ways
- One symmetric relation: if A blocked B or B blocked A, each side hides the other's messages (stubs), pictures, unread counts, pushes, mentions (mention picker and mention notifications), reply previews. chat_views.py:163-169, chat_reads.py:22, chat_push, mentions, uploads picture access.
- A block or unblock must bump something the client sees: return a fresh full page or publish chat.changed for the blocker's user channel so caches re-read.

S4. Picture expiry
- Enforce chat_picture_hours at delivery and in message rendering for every member including the uploader. Moderators (admin routes) keep access while a report is open; cleanup keeps the file until reports close, then deletes.

S5. Reply previews
- When a quoted message is deleted/held/released, previews in replying rows must not keep old text for incremental clients: either bump the replying rows' rev too, or stop embedding preview text and let the client render the preview from the quoted message by id (pick the simpler correct one, document it).

Tests for each; codex review after (locking/concurrency).

## App (H:\android\onGoing\test_track)

A1. Unread (CrewChatViewModel, CrewChatPage, CrewViewModel, TabCountsViewModel, ChatThread)
- U-A1: mark read also for team posts: page.messages.any { !it.mine && (it.kind != "bot" || it.event.isBlank()) } (CrewChatViewModel.kt:289).
- U-A2: read mark survives leaving: markRead on AppScope.main, track markedRev and in-flight jobs (post jobs too); new viewmodel/CrewChatLeave.kt `leave(onSettled)`: join jobs (8s timeout), send final readChat(cursor) if needed, then onSettled. CrewChatPage dispose: crews.chatSeen(id) (zero the tile locally, loads++ to drop older answers), then vm.leave { crews.load(context); ChatSignals.tick(id) }.
- Mark read only up to the visible boundary: when scrolled up, mark up to the last visible message, not the received cursor.
- Retry the read mark whenever page.readRev < marked target, including on empty polls.
- U-A3: TabCountsViewModel newest-wins guard (loads counter); CrewViewModel listens to "chat.read".
- ChatThread.kt:182 local "new" count excludes blocked and held stubs too.

A2. Cache (after A1; C1 can start in parallel)
- C1 net/ChatCache.kt: ChatSnapshot (v, rev, readRev, state, canPost, whyNot, muted, left, limits, bot, rulesNeeded, rulesVersion, moreBefore, people, messages, blocked), ChatCache.read/write/drop/keepOnly via ApiCache (top-level key "/chat/<id>", cleared by ApiCache.clear on sign-out, session generation guard), newest 200 by seq, picture metadata only (never bytes). Pure mergeWire by id (incoming wins, sort by seq). Unit tests.
- C2 viewmodel/CrewChatCache.kt + hooks: restore on start (IO) -> show instantly; first() fetches since=cursor; reset -> fresh; more_after -> drain or drop cache and refetch; merge otherwise; reload blocked list and re-read if changed; failed first() with cache = offline, keep showing; debounced write-back of server-confirmed lines only; drop on GONE or access denied (403/404 chat) and on block/unblock re-read. Reply previews rendered from the cached quoted message by id when present.
- C3 screen: skeleton only when cacheChecked && !ready && lines empty; robot only when failed && !fromCache; ChatMenu and real composer always (seed state from crew list; typing allowed, send/picture enabled when ready); remove ChatComposerLoading.
- C4 CrewViewModel.apply: ChatCache.keepOnly(LOBBY/RUN crew ids) on fresh server answers.

A3. Offline queue (6B) and jump pill (after A2)
- Queue sends while offline: persist immutable client message id + payload, send sequentially per crew on reconnect, show "Sends when you're back online" (clock icon) while queued, pending/failed states; retry transient failures only; permanent refusals (limit, ban, rules, crew closed) shown on the bubble for the user to act; uncertain result resolved by fetching the message by id. Pictures: queue only if the upload can be retried with the same id, otherwise keep today's retry.
- Offline strip under the header (glass2, WifiOff warn colour): "Offline, showing saved messages", replacing the sticky offline snackbar.
- Jump pill: count newly visible messages from others since leaving the bottom; pill "N new" with ArrowDown, 12dp above composer; auto-scroll only when at bottom (including own sends? own send scrolls to bottom); clear on reaching bottom; preserve viewport on row changes.
