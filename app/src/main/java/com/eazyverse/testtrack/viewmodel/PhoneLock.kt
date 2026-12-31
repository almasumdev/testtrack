package com.eazyverse.testtrack.viewmodel

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent

/**
 * The phone's own lock (PIN, pattern, password or fingerprint) as a screen that answers whether it was
 * passed, under [title]. Null on a phone with no lock set, which has nothing to ask.
 */
internal fun phoneLock(
    context: Context,
    title: String,
): Intent? {
    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    if (!keyguard.isDeviceSecure) return null
    // Its replacement needs a library this app does not have; this one still works on every Android.
    @Suppress("DEPRECATION")
    return keyguard.createConfirmDeviceCredentialIntent(title, null)
}

/**
 * One ask for the lock at a time. A yes counts only for the one that asked: after a process death the
 * answer reaches a new page, which has asked nothing and so asks again.
 */
internal class LockAsk {
    private var waiting = false

    /** False while one is already on screen. */
    fun begin(): Boolean = !waiting.also { waiting = true }

    /** Whether to go on. */
    fun answered(passed: Boolean): Boolean = waiting.also { waiting = false } && passed
}
