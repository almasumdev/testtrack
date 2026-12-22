package com.eazyverse.testtrack.domain

/**
 * Whether turning notifications on goes through Android's own permission dialog or its settings.
 *
 * Android never says that it will not show the dialog any more. Its hint, "explain why you ask"
 * (the rationale), is true only after one refusal: it is false both before the first ask and after
 * the last one. So a tap always asks, and settings open only when the answer shows there was no
 * dialog. A person who has just answered one is left where they are.
 */
object NotifyAsk {
    enum class Step { ASK, SETTINGS, NOTHING }

    /** The first Android with a dialog for notifications. */
    const val FIRST_WITH_DIALOG = 33

    /** Nobody reads a dialog and closes it faster than this, so a quicker refusal is Android's own. */
    const val NO_DIALOG_MS = 800L

    /** What came back from an ask, and what was known before it. */
    data class Answer(
        val granted: Boolean,
        val rationaleBefore: Boolean,
        val rationaleAfter: Boolean,
        /** An earlier ask was refused, kept by us since Android does not tell. */
        val refusedBefore: Boolean,
        val tookMs: Long,
    )

    /** On, it can only be turned off in settings; with the permission held, only the switch there is off. */
    fun onTap(
        on: Boolean,
        sdk: Int,
        permission: Boolean,
    ): Step = if (on || permission || sdk < FIRST_WITH_DIALOG) Step.SETTINGS else Step.ASK

    fun onAnswer(answer: Answer): Step = if (noDialog(answer)) Step.SETTINGS else Step.NOTHING

    /** Whether to remember a refusal. Closing the dialog without an answer is not one. */
    fun refused(answer: Answer): Boolean =
        !answer.granted && (answer.refusedBefore || answer.rationaleBefore || answer.rationaleAfter || noDialog(answer))

    /** Whether the dialog can be expected on a tap, for a tile that says beforehand where it leads. */
    fun canAsk(
        sdk: Int,
        permission: Boolean,
        refusedBefore: Boolean,
        rationale: Boolean,
    ): Boolean = sdk >= FIRST_WITH_DIALOG && !permission && (rationale || !refusedBefore)

    /**
     * After one refusal the hint is true until the last one, so false with a refusal behind it means
     * refused for good. Turned off in the phone's settings leaves no refusal we saw: then the speed tells.
     */
    private fun noDialog(answer: Answer): Boolean =
        !answer.granted &&
            !answer.rationaleBefore &&
            !answer.rationaleAfter &&
            (answer.refusedBefore || answer.tookMs in 0 until NO_DIALOG_MS)
}
