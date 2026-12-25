package com.eazyverse.testtrack.ui

import com.eazyverse.testtrack.R
import com.eazyverse.testtrack.domain.tr

/** What the shell's sign-in sheet says, for each place that asks for it (see [MainShell]). */
internal val AskFeedbackReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_feedback_title), why = tr(R.string.sys_reason_feedback_why))

internal val ReviewAppsReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_review_title), why = tr(R.string.sys_reason_review_why))

internal val WaitingReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_waiting_title), why = tr(R.string.sys_reason_waiting_why))

internal val JoinCrewReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_crew_title), why = tr(R.string.sys_reason_crew_why))

internal val MyAppsReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_apps_title), why = tr(R.string.sys_reason_apps_why))

internal val RecordReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_record_title), why = tr(R.string.sys_reason_record_why))

internal val AddAppReason: SignInReason
    get() = SignInReason(title = tr(R.string.sys_reason_add_title), why = tr(R.string.sys_reason_add_why))
