package com.eazyverse.testtrack.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.eazyverse.testtrack.domain.clockTime
import java.time.Instant

/** Whether this phone's clock is set to 24 hours, which every time of day on a review follows. */
@Composable
internal fun phoneHour24(): Boolean = DateFormat.is24HourFormat(LocalContext.current)

/** A time of day in the phone's own 12 or 24 hour format. */
@Composable
internal fun phoneClock(at: Instant): String = clockTime(at, phoneHour24())
