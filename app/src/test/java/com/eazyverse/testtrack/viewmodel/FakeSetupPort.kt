package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.net.ApiSetupApp
import com.eazyverse.testtrack.net.ApiVolunteerSetup
import com.eazyverse.testtrack.net.SetupInstallIn
import kotlinx.coroutines.CompletableDeferred

/** A server with one setup of two apps, and the phone it is set up on. */
internal class FakeSetupPort : SetupPort {
    var id = "s"

    /** What a read says of it, and what a report turns it into. */
    var state = "open"
    var reported = "open"
    var here = emptyList<String>()
    var fail: Exception? = null
    var readFail: Exception? = null
    var reportFail: Exception? = null

    /** Keeps a check, or a start, from answering until it is completed. */
    var hold: CompletableDeferred<Unit>? = null
    var startHold: CompletableDeferred<Unit>? = null
    val checks = mutableListOf<List<String>>()
    val starts = mutableListOf<String>()
    val reads = mutableListOf<String>()
    val watched = mutableListOf<String>()
    val ended = mutableListOf<String>()

    private fun answer(
        state: String = "open",
        installed: List<String> = emptyList(),
    ) = ApiVolunteerSetup(
        id,
        "c",
        crewName = "Crew 65",
        state = state,
        apps = listOf("a", "b").map { ApiSetupApp(it, it, "pkg.$it", installed = it in installed) },
    )

    override fun phoneId(context: Context) = "phone"

    override suspend fun start(
        context: Context,
        crewId: String,
        phoneId: String,
    ): ApiVolunteerSetup {
        startHold?.await()
        fail?.let { throw it }
        starts += crewId
        return answer()
    }

    override suspend fun current() = answer()

    override suspend fun read(id: String): ApiVolunteerSetup {
        reads += id
        readFail?.let { throw it }
        return answer(state)
    }

    override suspend fun installs(
        context: Context,
        apps: List<SetupApp>,
    ) = here.map { SetupInstallIn(it, "com.android.vending") }

    override suspend fun check(
        id: String,
        phoneId: String,
        installs: List<SetupInstallIn>,
    ): ApiVolunteerSetup {
        checks += installs.map { it.seatId }
        hold?.await()
        fail?.let { throw it }
        return answer(if (installs.size == 2) "joined" else "open", installs.map { it.seatId })
    }

    override suspend fun cantInstall(
        id: String,
        phoneId: String,
        seatId: String,
        reason: String,
        note: String,
    ): ApiVolunteerSetup {
        reportFail?.let { throw it }
        return answer(reported)
    }

    override suspend fun giveBack(id: String) = answer("given_back")

    override fun watch(
        context: Context,
        setup: ApiVolunteerSetup,
    ) {
        watched += setup.id
    }

    override fun over(
        context: Context,
        id: String,
    ) {
        ended += id
    }
}
