package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.Device
import com.eazyverse.testtrack.data.InstalledApps
import com.eazyverse.testtrack.data.SetupCheck
import com.eazyverse.testtrack.data.TesterGroups
import com.eazyverse.testtrack.data.setupInstalls
import com.eazyverse.testtrack.domain.GroupCheck
import com.eazyverse.testtrack.domain.PhoneCopy
import com.eazyverse.testtrack.domain.ServerClock
import com.eazyverse.testtrack.domain.SetupApp
import com.eazyverse.testtrack.domain.SetupState
import com.eazyverse.testtrack.domain.VolunteerSetup
import com.eazyverse.testtrack.domain.instantOf
import com.eazyverse.testtrack.domain.serverCrewName
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiVolunteerSetup
import com.eazyverse.testtrack.net.CantInstallIn
import com.eazyverse.testtrack.net.SetupInstallIn
import com.eazyverse.testtrack.net.VolunteerCheckIn
import com.eazyverse.testtrack.net.VolunteerIn
import com.eazyverse.testtrack.net.cantInstallInSetup
import com.eazyverse.testtrack.net.checkVolunteerSetup
import com.eazyverse.testtrack.net.currentVolunteerSetup
import com.eazyverse.testtrack.net.giveBackVolunteerSetup
import com.eazyverse.testtrack.net.startVolunteerSetup
import com.eazyverse.testtrack.net.volunteerSetup
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

/** A server time as this phone's clock will show it. */
internal fun phoneTime(iso: String?): Instant? = instantOf(iso)?.let { ServerClock.onPhone(it) }

internal fun ApiVolunteerSetup.toSetup() =
    VolunteerSetup(
        id = id,
        crewId = crewId,
        crewName = crewName.ifBlank { serverCrewName(crewNumber) },
        state = SetupState.of(state),
        end = end,
        endsAt = phoneTime(expiresAt),
        left = Duration.ofMillis(remainingMs),
        paused = paused,
        groupCheck = GroupCheck.of(groupCheck),
        groups = groups.map { it.key },
        missingGroups = groups.filterNot { it.joined }.map { it.key },
        runDays = runDays,
        day = day,
        firstNight = firstNight,
        firstOptional = firstOptional,
        firstOwedBefore = phoneTime(firstOwedBefore),
        tixNight = tixNight,
        tixTotal = tixTotal,
        reportsLeft = cantInstallLeft,
        apps =
            apps.map {
                SetupApp(it.seatId, it.appName, it.packageName, it.icon, it.testerGroup, it.installed, it.reported.isNotBlank(), it.added)
            },
        giveBackWait = phoneTime(giveBackWaitUntil),
        retryAt = phoneTime(retryAt),
        retryAll = retryScope == "all",
    )

/** What [VolunteerSetupViewModel] needs from the outside, so a test can stand in for the server and the phone. */
internal interface SetupPort {
    /** This phone's salted id; null when Android gives none. */
    fun phoneId(context: Context): String?

    suspend fun start(
        context: Context,
        crewId: String,
        phoneId: String,
    ): ApiVolunteerSetup

    suspend fun current(): ApiVolunteerSetup?

    suspend fun read(id: String): ApiVolunteerSetup

    /** The setup's apps on this phone, each with who installed it. */
    suspend fun installs(
        context: Context,
        apps: List<SetupApp>,
    ): List<SetupInstallIn>

    suspend fun check(
        id: String,
        phoneId: String,
        installs: List<SetupInstallIn>,
    ): ApiVolunteerSetup

    suspend fun cantInstall(
        id: String,
        phoneId: String,
        seatId: String,
        reason: String,
        note: String,
    ): ApiVolunteerSetup

    suspend fun giveBack(id: String): ApiVolunteerSetup

    /** [setup] is open here: it is looked at in the background too, where that is not arranged already. */
    fun watch(
        context: Context,
        setup: ApiVolunteerSetup,
    )

    /** The setup is over: nothing looks for it in the background any more. */
    fun over(
        context: Context,
        id: String,
    )
}

internal object LiveSetupPort : SetupPort {
    override fun phoneId(context: Context): String? = Device.fingerprint(context)

    override suspend fun start(
        context: Context,
        crewId: String,
        phoneId: String,
    ): ApiVolunteerSetup = Api.startVolunteerSetup(VolunteerIn(crewId, phoneId, TimeZone.getDefault().id)).also(::learn)

    override suspend fun current(): ApiVolunteerSetup? = Api.currentVolunteerSetup()?.also(::learn)

    override suspend fun read(id: String): ApiVolunteerSetup = Api.volunteerSetup(id).also(::learn)

    override suspend fun installs(
        context: Context,
        apps: List<SetupApp>,
    ): List<SetupInstallIn> = setupInstalls(context, apps.map { it.seatId to it.packageName })

    override suspend fun check(
        id: String,
        phoneId: String,
        installs: List<SetupInstallIn>,
    ): ApiVolunteerSetup = Api.checkVolunteerSetup(id, VolunteerCheckIn(phoneId, installs))

    override suspend fun cantInstall(
        id: String,
        phoneId: String,
        seatId: String,
        reason: String,
        note: String,
    ): ApiVolunteerSetup = Api.cantInstallInSetup(id, CantInstallIn(phoneId, seatId, reason, note))

    override suspend fun giveBack(id: String): ApiVolunteerSetup = Api.giveBackVolunteerSetup(id)

    override fun watch(
        context: Context,
        setup: ApiVolunteerSetup,
    ) = SetupCheck.schedule(context, setup)

    override fun over(
        context: Context,
        id: String,
    ) = SetupCheck.cancel(context, id)

    /** The groups' addresses, so the way to join one can be shown at once. */
    private fun learn(setup: ApiVolunteerSetup) = setup.groups.forEach { TesterGroups.learn(it.key, it.email) }
}

/** Where the copy of [pkg] on this phone came from, from the last look: cheap enough for a row. */
internal fun phoneCopy(
    context: Context,
    pkg: String,
): PhoneCopy {
    val here = InstalledApps.cachedInfo(context, pkg)
    return when {
        !here.installed -> PhoneCopy.NONE
        here.sideloaded -> PhoneCopy.SIDELOADED
        else -> PhoneCopy.FROM_PLAY
    }
}
