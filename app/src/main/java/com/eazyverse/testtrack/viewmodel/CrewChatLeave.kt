package com.eazyverse.testtrack.viewmodel

import com.eazyverse.testtrack.data.AppScope
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.readChat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How long leaving waits for what is still going out, and then for the last read call. */
private const val SETTLE_MS = 8_000L

/**
 * The reader leaves the chat. Whatever read call or send is still in flight is waited for (up to
 * 8 s), the read mark owed is sent if the server does not have it yet, and then [onSettled] runs, so
 * the crew list and the tab counts are read after the mark, not before. It runs on [AppScope],
 * since the page and its view model may be gone by then.
 */
fun CrewChatViewModel.leave(onSettled: () -> Unit) {
    val id = crewId
    val owed = owedRead()
    val jobs = read.pending()
    AppScope.main.launch {
        try {
            withTimeoutOrNull(SETTLE_MS) { jobs.joinAll() }
            if (id.isNotBlank() && owed > read.said(id)) {
                withTimeoutOrNull(SETTLE_MS) {
                    try {
                        Api.readChat(id, owed)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Quiet: the crew list read next shows what is still unread.
                    }
                }
            }
        } finally {
            onSettled()
        }
    }
}
