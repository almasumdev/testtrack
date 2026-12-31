package com.eazyverse.testtrack.viewmodel

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.Request
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.changeAsk
import com.eazyverse.testtrack.ui.FeedRules
import com.eazyverse.testtrack.ui.FeedViewModel
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.testersNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The owner's change to a request's text for testers, from the sheet opening to the server having it. */
class RequestNoteEdit(
    val request: Request,
) : SheetEdit(request.askChangesLeft) {
    private val had = request.testersNote

    var text by mutableStateOf(had)
        private set

    override val changed: Boolean get() = text.trim() != had.trim()

    fun type(next: String) {
        text = next.take(FeedRules.ASK_MAX)
        error = null
    }
}

/**
 * Changing the text for testers on the page of one of your requests. What is typed is kept here
 * only, never in saved state: a turn of the phone keeps it, and the disk never has a sign-in.
 */
class RequestNoteViewModel : ViewModel() {
    var edit by mutableStateOf<RequestNoteEdit?>(null)
        private set

    var busy by mutableStateOf(false)
        private set

    fun open(request: Request) {
        edit = RequestNoteEdit(request)
    }

    fun close() {
        edit = null
    }

    /** The sheet closes only once the server has it; offline or refused, it stays open with what was typed. */
    fun save(
        context: Context,
        feed: FeedViewModel,
    ) {
        val edit = edit ?: return
        if (busy || !edit.canSave) return
        busy = true
        edit.error = null
        viewModelScope.launch {
            try {
                val now = requestOf(Api.changeAsk(edit.request.id, edit.text.trim()))
                // On the page at once, ahead of the reload that confirms it.
                feed.requests = feed.requests.map { if (it.id == now.id) now else it }
                edit.saved = true
                Snacks.done(tr(R.string.circle_note_saved))
                feed.load(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                edit.error = e.message
                // It may be closed, or changed too often today on another phone: the page says so once read again.
                feed.load(context)
            } catch (_: Exception) {
                edit.error = Snacks.OFFLINE_LINE
            } finally {
                busy = false
            }
        }
    }
}
