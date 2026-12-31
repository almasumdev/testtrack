package com.eazyverse.testtrack.net

import com.eazyverse.testtrack.domain.SyncChange
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Sync with Play: ask what differs, then write what the owner ticked. What is written is what the
 * server saw at the look, never anything sent from here.
 */

@Serializable
data class SyncChangeOut(
    val field: String,
    val now: String = "",
    val play: String = "",
)

@Serializable
data class SyncLookOut(
    val changes: List<SyncChangeOut> = emptyList(),
    @SerialName("checked_at") val checkedAt: String = "",
    @SerialName("now_public") val nowPublic: Boolean = false,
)

/** [fields] are written and [kept] stay the owner's own. No defaults: the shared Json does not write them. */
@Serializable
data class SyncIn(
    val fields: List<String>,
    val kept: List<String>,
)

/** In the sheet's order, and without a field this app is too old to know. */
internal fun SyncLookOut.toLook(): SyncLook =
    SyncLook(
        changes
            .mapNotNull { change -> SyncField.of(change.field)?.let { SyncChange(it, change.now, change.play) } }
            .sortedBy { it.field },
        nowPublic,
    )

/**
 * Ask Play about a verified app now. Nothing changes. A closed track is opened in the server's own
 * browser, which can take over half a minute: [Api.http] waits 60 seconds for an answer.
 */
suspend fun Api.syncLook(appId: String): SyncLookOut = post("/apps/$appId/sync/look", Empty())

/** Write the ticked fields as Play showed them at the last look. Answers with the app as it is now. */
suspend fun Api.syncApp(
    appId: String,
    body: SyncIn,
): ApiApp = post("/apps/$appId/sync", body)
