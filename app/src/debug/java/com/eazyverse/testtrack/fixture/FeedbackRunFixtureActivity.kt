package com.eazyverse.testtrack.fixture

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.eazyverse.testtrack.ui.wholeScreenCapture
import com.eazyverse.testtrack.viewmodel.FeedbackRun
import com.eazyverse.testtrack.viewmodel.FeedbackStop

/**
 * A feedback run on the device with no account: Android's screen-share yes, then the Play page of
 * three of our own apps in turn, with the camera floating over them and the closing page after.
 *
 * Debug builds only, which talk to the dev server. Its seats do not exist, so every picture ends as not sent.
 */
class FeedbackRunFixtureActivity : ComponentActivity() {
    private val consent =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) FeedbackRun.start(this, STOPS, result.resultCode, data)
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) consent.launch(wholeScreenCapture(this))
    }

    private companion object {
        val STOPS =
            listOf("timelapse" to "Lapmio", "bluefy" to "Bluefy", "notibo" to "Notibo").map { (id, label) ->
                FeedbackStop("fixture-$id", "fixture", label, "com.eazyverse.$id", null)
            }
    }
}
