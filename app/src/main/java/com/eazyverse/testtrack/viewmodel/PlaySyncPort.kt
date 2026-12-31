package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.data.Session
import com.eazyverse.testtrack.domain.SyncField
import com.eazyverse.testtrack.domain.SyncLook
import com.eazyverse.testtrack.domain.tr
import com.eazyverse.testtrack.net.Api
import com.eazyverse.testtrack.net.ApiApp
import com.eazyverse.testtrack.net.ApiAuth
import com.eazyverse.testtrack.net.ApiError
import com.eazyverse.testtrack.net.ApiSession
import com.eazyverse.testtrack.net.KeptDecisions
import com.eazyverse.testtrack.net.SyncIn
import com.eazyverse.testtrack.net.syncApp
import com.eazyverse.testtrack.net.syncLook
import com.eazyverse.testtrack.net.toLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What [PlaySyncViewModel] needs from the outside: the account, and the server's two answers. */
internal interface PlaySyncPort {
    /** Who is signed in, or null. */
    val account: String?

    suspend fun look(appId: String): SyncLook

    /** Writes [fields], keeps the owner's own [kept], and answers with the app as it is now. */
    suspend fun save(
        appId: String,
        fields: List<SyncField>,
        kept: List<SyncField>,
    ): ApiApp
}

/** The real thing. A saved app goes into the lists kept on the phone before anybody hears of it. */
internal class LiveSyncPort(
    context: Context,
) : PlaySyncPort {
    private val context = context.applicationContext

    override val account: String? get() = Session.email

    override suspend fun look(appId: String): SyncLook {
        signIn()
        return Api.syncLook(appId).toLook()
    }

    override suspend fun save(
        appId: String,
        fields: List<SyncField>,
        kept: List<SyncField>,
    ): ApiApp {
        signIn()
        val session = ApiSession.generation
        val app = Api.syncApp(appId, SyncIn(fields.map { it.wire }, kept.map { it.wire }))
        withContext(Dispatchers.IO) { KeptDecisions.rename(app, session) }
        return app
    }

    private suspend fun signIn() {
        if (!ApiAuth.ensure(context)) throw ApiError(401, "unauthenticated", tr(R.string.srv_auth_sign_in))
    }
}
