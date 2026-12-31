package com.eazyverse.testtrack.data

/**
 * The rules of the pictures waiting to send, apart from the phone so they are tested on a desk.
 *
 * A picture is one app's on one night: a newer picture of the same app on the same night replaces
 * the older one, and a picture from another night never does. A pass sends them in order and
 * carries on past a picture the server refuses for good, stopping only when the network or the
 * server itself is down, which a later pass can get past.
 */
object PictureQueue {
    /** What one picture's try came to. */
    sealed interface Step {
        /** Sent, or dropped for good: on to the next. */
        data object Gone : Step

        /** The network or the server is down: stop here and say why. */
        data class Stop(
            val reason: String,
        ) : Step
    }

    /** What a pass does with a waiting picture for the account signed in now. */
    enum class Turn { Send, Skip }

    /**
     * Another account's picture is never sent under this one, and never deleted by it: it is
     * [Turn.Skip]ped and waits for the account that took it. One with no account at all is never
     * sent either ([attributing] settles those when the queue is read).
     */
    fun turnOf(
        queued: VisitPictures.Waiting,
        account: String,
    ): Turn = if (queued.account == account) Turn.Send else Turn.Skip

    /**
     * The queue with its untagged pictures (from a build before accounts were kept) stamped with
     * [current], the account signed in as it is read; with nobody signed in they cannot be
     * attributed and come back as the second list, to be deleted. Pictures already tagged are untouched.
     */
    fun attributing(
        queue: List<VisitPictures.Waiting>,
        current: String?,
    ): Pair<List<VisitPictures.Waiting>, List<VisitPictures.Waiting>> {
        val (untagged, tagged) = queue.partition { it.account == null }
        if (current == null) return tagged to untagged
        return queue.map { if (it.account == null) it.copy(account = current) else it } to emptyList()
    }

    /** The queue without [account]'s pictures, and those pictures: for an account that was deleted. */
    fun without(
        queue: List<VisitPictures.Waiting>,
        account: String,
    ): Pair<List<VisitPictures.Waiting>, List<VisitPictures.Waiting>> {
        val (gone, kept) = queue.partition { it.account == account }
        return kept to gone
    }

    /** The same member under a new address: their waiting pictures follow, so they are still sent. */
    fun rekeyed(
        queue: List<VisitPictures.Waiting>,
        from: String,
        to: String,
    ): List<VisitPictures.Waiting> = queue.map { if (it.account.equals(from, ignoreCase = true)) it.copy(account = to) else it }

    /** The queue with [item] in it, and the pictures it replaces: the same app on the same night. */
    fun adding(
        queue: List<VisitPictures.Waiting>,
        item: VisitPictures.Waiting,
    ): Pair<List<VisitPictures.Waiting>, List<VisitPictures.Waiting>> {
        val replaced = queue.filter { sameNight(it, item) }
        return queue.filterNot { sameNight(it, item) } + item to replaced
    }

    private fun sameNight(
        a: VisitPictures.Waiting,
        b: VisitPictures.Waiting,
    ) = a.seatId == b.seatId && a.day == b.day

    /**
     * A refusal that will be the same on every try: not allowed (the app left the run, or the
     * member did), a picture the server will not take (too big, or not a picture), or a visit it
     * no longer has. Anything else is worth another try later: a timeout, the server down, a
     * session to refresh, and also the server's disk being full (507) or this copy of TestTrack
     * being too old (426), which both pass without the picture changing.
     */
    fun refusedForGood(status: Int) = status in setOf(400, 403, 404, 409, 413, 415, 422)

    /** Each picture in turn through [send], until one says stop: null when every one went. */
    suspend fun pass(
        items: List<VisitPictures.Waiting>,
        send: suspend (VisitPictures.Waiting) -> Step,
    ): String? {
        for (item in items) {
            val step = send(item)
            if (step is Step.Stop) return step.reason
        }
        return null
    }

    /** Whether tonight's picture of an app is the one waiting, so it needs no second visit. */
    fun waitingTonight(
        queue: List<VisitPictures.Waiting>,
        seatId: String,
        day: Int,
    ) = queue.any { it.seatId == seatId && it.day == day }
}
