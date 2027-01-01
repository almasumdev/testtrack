package com.eazyverse.testtrack.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * A volunteer setup, as the server says it: a spot held for a few hours while somebody joins the
 * testers group and installs the crew's apps. See the backend's docs/volunteers.md, "Setup".
 * Starting one takes the same body as a direct join, [VolunteerIn].
 */

/** One of the setup's apps that is on the phone. An app left out is not installed. */
@Serializable
data class SetupInstallIn(
    @SerialName("seat_id") val seatId: String,
    /** The package that installed it, as Android says; empty when it does not. Only Play's counts. */
    val installer: String = "",
    @SerialName("version_code") val versionCode: Long? = null,
)

@Serializable
data class VolunteerCheckIn(
    @SerialName("device_fp") val deviceFp: String,
    val apps: List<SetupInstallIn> = emptyList(),
)

/** An app that will not install. [note] is needed with the reason "other". */
@Serializable
data class CantInstallIn(
    @SerialName("device_fp") val deviceFp: String,
    @SerialName("seat_id") val seatId: String,
    val reason: String,
    val note: String = "",
)

@Serializable
data class ApiSetupApp(
    @SerialName("seat_id") val seatId: String,
    @SerialName("app_name") val appName: String = "",
    @SerialName("package_name") val packageName: String = "",
    val icon: String = "",
    @SerialName("tester_group") val testerGroup: String = "",
    /** The last check found it installed from Google Play. */
    val installed: Boolean = false,
    /** The reason it was reported with, or empty. */
    val reported: String = "",
    /** It came into the crew after the setup began. */
    val added: Boolean = false,
)

@Serializable
data class ApiSetupGroup(
    val key: String = "",
    val email: String = "",
    /** Known to be on it. False is "not seen there", never proof. */
    val joined: Boolean = false,
)

@Serializable
data class ApiVolunteerSetup(
    val id: String,
    @SerialName("crew_id") val crewId: String,
    @SerialName("crew_number") val crewNumber: Int = 0,
    @SerialName("crew_name") val crewName: String = "",
    /** open, joined, expired, given_back, released or unfit. */
    val state: String = "open",
    /**
     * Why a released one was released: crew_ended, place_closed, has_seat, same_phone, account,
     * google_down, too_late or server_gap.
     */
    val end: String = "",
    @SerialName("started_at") val startedAt: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
    /** What the clock shows now; it stands still while [paused]. */
    @SerialName("remaining_ms") val remainingMs: Long = 0,
    /** Google can't be asked about the testers group, so the time is held. */
    val paused: Boolean = false,
    /** none, ok, missing or unreachable. */
    @SerialName("group_check") val groupCheck: String = "none",
    @SerialName("checked_at") val checkedAt: String? = null,
    @SerialName("run_days") val runDays: Int = 14,
    val day: Int = 0,
    /** While open, the first night a confirmation right now would give; once joined, the one it gave. */
    @SerialName("first_night") val firstNight: Int = 0,
    @SerialName("first_optional") val firstOptional: Boolean = false,
    @SerialName("first_until") val firstUntil: String? = null,
    /** A confirmation up to this moment makes tonight count. */
    @SerialName("first_owed_before") val firstOwedBefore: String? = null,
    val nights: Int = 0,
    @SerialName("tix_night") val tixNight: Int = 0,
    @SerialName("tix_total") val tixTotal: Int = 0,
    val total: Int = 0,
    @SerialName("installed_count") val installedCount: Int = 0,
    @SerialName("reported_count") val reportedCount: Int = 0,
    @SerialName("to_go") val toGo: Int = 0,
    /** Reports that still would not end the setup. At 0 the next one does. */
    @SerialName("cant_install_left") val cantInstallLeft: Int = 0,
    val apps: List<ApiSetupApp> = emptyList(),
    val groups: List<ApiSetupGroup> = emptyList(),
    /** When the crew would take them again if they gave the spot back now; null when at once. */
    @SerialName("give_back_wait_until") val giveBackWaitUntil: String? = null,
    /** Once ended without a spot: when they can try again, and whether it is this "crew" or "all". */
    @SerialName("retry_at") val retryAt: String? = null,
    @SerialName("retry_scope") val retryScope: String? = null,
    @SerialName("volunteer_id") val volunteerId: String? = null,
)

@Serializable
data class ApiVolunteerSetupCurrent(
    val setup: ApiVolunteerSetup? = null,
)

/** The reader's open setup in a few words, on the list of crews with spots. */
@Serializable
data class ApiSpotSetup(
    val id: String,
    @SerialName("crew_id") val crewId: String = "",
    @SerialName("crew_name") val crewName: String = "",
    val installed: Int = 0,
    val total: Int = 0,
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("remaining_ms") val remainingMs: Long = 0,
    val paused: Boolean = false,
)
