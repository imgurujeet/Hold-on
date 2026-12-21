package com.silentchaos.holdon.safety

/**
 * When a check-in becomes an escalation. Pure, so the one rule that must never
 * misfire — *don't alert anyone twice, and don't alert anyone the user has
 * already answered* — is unit tested rather than hoped for.
 */
object CheckInPolicy {

    /** Timeouts the user can pick from, in minutes. */
    val TIMEOUT_CHOICES = listOf(2, 5, 10, 15)

    enum class Outcome {
        /** Still waiting for the user; nothing to do. */
        WAIT,

        /** The deadline passed with no answer: alert the trusted contacts. */
        ESCALATE,

        /** Already answered, already escalated, or nobody to escalate to. */
        NOTHING
    }

    /**
     * @param hasContacts whether any trusted contact exists. Without one there
     *        is nothing an escalation could do, so the session is closed as
     *        [Outcome.NOTHING] rather than pretending to escalate.
     */
    fun evaluate(session: CheckInSession?, now: Long, hasContacts: Boolean): Outcome = when {
        session == null -> Outcome.NOTHING
        session.answeredAt != 0L -> Outcome.NOTHING
        session.escalatedAt != 0L -> Outcome.NOTHING
        now < session.deadlineAt -> Outcome.WAIT
        !hasContacts -> Outcome.NOTHING
        else -> Outcome.ESCALATE
    }

    /** True when a new check-in may be raised: only one may be open at a time. */
    fun canStart(current: CheckInSession?, now: Long): Boolean {
        if (current == null) return true
        if (!current.isOpen) return true
        // An open session that already escalated is finished in practice; a
        // still-waiting one must not be replaced, or the deadline would reset
        // every time a feature re-raised the same concern.
        return current.escalatedAt != 0L
    }

    fun deadlineFor(startedAt: Long, timeoutMinutes: Int): Long =
        startedAt + timeoutMinutes.coerceAtLeast(1) * 60_000L

    /** Seconds left, floored at zero, for the countdown on screen. */
    fun secondsLeft(session: CheckInSession, now: Long): Int =
        ((session.deadlineAt - now).coerceAtLeast(0L) / 1000L).toInt()
}
