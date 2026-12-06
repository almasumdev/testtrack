package com.eazyverse.testtrack.viewmodel

import android.content.Context
import com.eazyverse.testtrack.data.ReviewChecks
import com.eazyverse.testtrack.net.ApiReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [ReviewChecks], for Circle, whose model does not reach the data layer itself. Off the main thread: it asks the package manager. */
object PhoneChecks {
    suspend fun report(
        context: Context,
        reviews: List<ApiReview>,
    ) = withContext(Dispatchers.IO) { ReviewChecks.report(context, reviews) }
}
