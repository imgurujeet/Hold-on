package com.silentchaos.holdon.safety

/**
 * What can actually carry an alert off this phone right now, and what to say
 * about it.
 *
 * HoldOn has never claimed to send anything — the last step is always the
 * user's tap in their own messaging app. This goes one further and refuses to
 * imply a path exists when it doesn't. A phone with no SIM cannot text anyone,
 * no matter what the app does, and telling someone to "send the alert" when
 * there is nothing to send it with is worse than saying nothing: they stop
 * looking for another way.
 */
object AlertDelivery {

    enum class Path {
        /** A SIM with service: the messaging app can send a text. */
        SMS,

        /** No cellular path, but there is internet: another app can carry it. */
        SHARE_ONLY,

        /** Nothing can leave the phone yet. */
        NONE
    }

    fun pathFor(hasSim: Boolean, hasService: Boolean, hasInternet: Boolean): Path = when {
        hasSim && hasService -> Path.SMS
        hasInternet -> Path.SHARE_ONLY
        else -> Path.NONE
    }

    /**
     * The one line the notification leads with.
     *
     * Every branch says "not sent". The difference is what to do about it,
     * because the right next move is completely different in each case.
     */
    fun headline(path: Path): String = when (path) {
        Path.SMS -> "Alert ready to send"
        Path.SHARE_ONLY -> "Alert ready — no mobile signal"
        Path.NONE -> "Alert ready — nothing can send it yet"
    }

    fun detail(path: Path, contactCount: Int): String {
        val people = if (contactCount == 1) "your trusted contact" else "your $contactCount trusted contacts"
        return when (path) {
            Path.SMS ->
                "Nothing has been sent yet. Open it to send the message to $people."

            Path.SHARE_ONLY ->
                "A text can't go out from this phone right now, but you're online. " +
                        "Send it to $people through any messaging app."

            Path.NONE ->
                "No signal and no internet, so nothing can leave this phone. HoldOn will " +
                        "tell you the moment that changes. If you can, call for help directly — " +
                        "emergency numbers work on most networks even with no SIM."
        }
    }

    /** How long to keep nudging about an unsent alert before letting it rest. */
    const val RETRY_FOR_MS = 6 * 60 * 60_000L

    /** How often to look for a path back. */
    const val RETRY_EVERY_MS = 10 * 60_000L

    /**
     * Whether to keep watching for a way out.
     *
     * Stops once it has been handed off, and stops after six hours either way:
     * a notification that nags for days is one that gets dismissed for good,
     * and by then the situation has resolved one way or another.
     */
    fun shouldKeepRetrying(pending: PendingAlert?, now: Long): Boolean {
        if (pending == null || pending.handedOffAt > 0L) return false
        return now - pending.composedAt < RETRY_FOR_MS
    }
}
