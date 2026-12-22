package com.silentchaos.holdon.safety

import kotlinx.serialization.Serializable

/** Someone the user has chosen to be told when a safety check goes unanswered. */
@Serializable
data class TrustedContact(
    val id: String,
    val name: String,
    val phoneNumber: String,
    /** "Sister", "Flatmate" — the user's own words, shown on the dashboard. */
    val relationship: String = ""
) {
    val displayName: String get() = name.ifBlank { phoneNumber }
}

/**
 * The three escalation levels from the spec, in order.
 *
 * Level 1 never contacts anyone — it exists so that the app has a memory of
 * things that looked odd but resolved, which is what makes the later levels
 * explainable after the fact.
 */
enum class EscalationLevel(val label: String) {
    AWARENESS("Noted"),
    VERIFICATION("Checking in"),
    ESCALATION("Contacts alerted")
}

/** Why a check-in was raised. Shown to the user, so it has to read like a sentence. */
enum class CheckInReason(val message: String) {
    MANUAL_TEST("This is a test check-in"),
    SCHEDULE("Your safety schedule is active"),
    LEFT_SAFE_AREA("You've left a safe place"),
    ROUTE_DEVIATION("Your journey has gone off the saved route"),
    UNEXPECTED_STOP("Your journey has been stopped for a while"),
    JOURNEY_OVERDUE("Your journey is taking longer than planned")
}

/** What happened to an alert. Never claims more than Android actually told us. */
enum class DeliveryState(val label: String) {
    /** Composed and waiting for the user to send it. */
    PREPARED("Ready to send"),

    /** Handed to the messaging app. Android doesn't tell us if it was sent. */
    HANDED_OFF("Handed to your messaging app"),

    /** The user cancelled before sending. */
    CANCELLED("Not sent"),

    /** No contacts, no telephony, or nothing to send to. */
    IMPOSSIBLE("Couldn't be sent")
}

/** One line in the safety history. Append-only. */
@Serializable
data class SafetyEvent(
    val id: String,
    val at: Long,
    val level: String,
    val reason: String,
    val detail: String,
    val delivery: String? = null
) {
    val escalationLevel: EscalationLevel?
        get() = EscalationLevel.entries.firstOrNull { it.name == level }

    val deliveryState: DeliveryState?
        get() = delivery?.let { d -> DeliveryState.entries.firstOrNull { it.name == d } }
}

/** The live check-in, if one is running. */
@Serializable
data class CheckInSession(
    val id: String,
    val reason: String,
    val startedAt: Long,
    val deadlineAt: Long,
    /** Set once contacts have been alerted, so it can never happen twice. */
    val escalatedAt: Long = 0L,
    val answeredAt: Long = 0L
) {
    val isOpen: Boolean get() = answeredAt == 0L

    val checkInReason: CheckInReason
        get() = CheckInReason.entries.firstOrNull { it.name == reason } ?: CheckInReason.MANUAL_TEST
}

/**
 * An alert that has been composed but has not left the phone.
 *
 * Held so that HoldOn can say "still not sent" honestly, and can nudge again
 * the moment a signal comes back, rather than having told someone once in a
 * dead zone and then forgotten about it.
 */
@Serializable
data class PendingAlert(
    val id: String,
    val message: String,
    val composedAt: Long,
    val contactCount: Int,
    /** Set when the user has actually opened a messaging app with it. */
    val handedOffAt: Long = 0L
) {
    val isWaiting: Boolean get() = handedOffAt == 0L
}
