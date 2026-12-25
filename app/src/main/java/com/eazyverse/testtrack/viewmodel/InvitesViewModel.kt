package com.eazyverse.testtrack.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eazyverse.testtrack.domain.InvitedPerson
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.inviteStatusOf
import com.eazyverse.testtrack.domain.serverText
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.InvitedWire
import com.eazyverse.testtrack.net.invited
import com.eazyverse.testtrack.ui.DebugLooks
import com.eazyverse.testtrack.ui.Snacks
import com.eazyverse.testtrack.ui.invitePreviewPeople
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant

/** The people who joined from the signed-in member's link, newest first, for the Invite a developer page. */
class InvitesViewModel : ViewModel() {
    /** Null until the first read lands. */
    var people by mutableStateOf<List<InvitedPerson>?>(null)
        private set

    /** True when the server cut the list short at its newest 50. */
    var more by mutableStateOf(false)
        private set

    /** The first read failed, in words: the page then offers Try again. Never set once there is a list. */
    var failed by mutableStateOf<String?>(null)
        private set

    fun load() {
        if (DebugLooks.showInvitePreview) {
            people = invitePreviewPeople(Instant.now())
            return
        }
        viewModelScope.launch {
            try {
                val got = Api.invited()
                people = got.people.map { it.toPerson() }
                more = got.more
                failed = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                if (people == null) failed = e.message else Snacks.error(e.message)
            } catch (_: Exception) {
                if (people == null) failed = Snacks.OFFLINE_LINE else Snacks.offline { load() }
            }
        }
    }
}

fun InvitedWire.toPerson(): InvitedPerson =
    InvitedPerson(
        id = id,
        name = serverText(name, nameKey),
        photo = photo,
        joinedAt = instantOf(joinedAt),
        deadline = instantOf(deadline),
        status = inviteStatusOf(status),
        youGot = youGot,
        theyGot = theyGot,
        crewDay = crewDay,
        crewDays = crewDays,
    )
