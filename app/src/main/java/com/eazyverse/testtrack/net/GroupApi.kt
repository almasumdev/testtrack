package com.eazyverse.testtrack.net

import okhttp3.Request

// The testers group: which groups there are, and whether this account is on one.

/** The testers groups and their addresses. Public, so it is asked signed out too. */
suspend fun Api.testerGroups(): ApiTesterGroups = send(Request.Builder().url(url("/tester-groups")).get(), authed = false)

/**
 * Whether this account is on the Google Group Play gates closed testing behind.
 *
 * Asked of our own server rather than of the Apps Script behind it. The server keeps a copy
 * of the member list, so this is usually a database read; when it is not, the server refreshes
 * the whole list and answers from that. The phone knowing the script's address at all was the
 * older arrangement, and it put the group's name, the failure wording and the retry policy in
 * two places. Only your own address is accepted, which is the server's rule, not a convenience here.
 * [afterJoin] marks a check that follows the person acting on the join steps. [group] is the
 * key of the group asked about.
 */
suspend fun Api.groupCheck(
    email: String,
    afterJoin: Boolean = false,
    group: String? = null,
): GroupOut = post("/group/check", GroupIn(email, afterJoin, group))
