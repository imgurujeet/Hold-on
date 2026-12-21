package com.silentchaos.holdon.safety

/**
 * Builds the text sent to trusted contacts.
 *
 * Pure on purpose — the time and the location are passed in already formatted by
 * the Android layer, so the message's *shape* can be tested without a device and
 * without a timezone making the tests flaky.
 *
 * Rules this encodes, all from the spec:
 *  - never include a location line when there is no location;
 *  - never imply the app knows more than it does;
 *  - always say which app sent it, so the contact isn't guessing.
 */
object AlertComposer {

    /** SMS splits at 160 characters; staying near one part keeps it cheap and fast. */
    const val SOFT_LIMIT = 320

    data class AlertInput(
        /** The user's own name, if they gave one. */
        val displayName: String = "",
        val reason: CheckInReason = CheckInReason.MANUAL_TEST,
        /** Human-readable place, e.g. "12 Mall Road" or "28.6139, 77.2090". Blank if unknown. */
        val locationText: String = "",
        /** A maps link, only when a real fix exists and sharing is allowed. */
        val locationLink: String = "",
        /** Already formatted, e.g. "22 Dec 2026, 23:14". */
        val timeText: String = "",
        /** True when the user pressed "I need help" rather than missing a check-in. */
        val userTriggered: Boolean = false,
        /** True for a test the user ran themselves, which must say so loudly. */
        val isTest: Boolean = false
    )

    fun compose(input: AlertInput): String {
        val who = input.displayName.ifBlank { "Someone who added you as their trusted contact" }

        val headline = if (input.isTest) "SMART SAFETY TEST" else "SMART SAFETY ALERT"

        val body = when {
            input.isTest ->
                "$who is testing HoldOn's safety alerts. No help is needed. " +
                        "This is what a real alert would look like."
            input.userTriggered -> "$who has asked for help."
            else -> "$who has not answered a safety check-in."
        }

        val lines = buildList {
            add(headline)
            add("")
            add(body)
            if (!input.isTest && input.reason != CheckInReason.MANUAL_TEST) {
                add("")
                add("Why: ${input.reason.message.replaceFirstChar { it.lowercase() }}.")
            }
            if (input.locationText.isNotBlank()) {
                add("")
                add("Last known location: ${input.locationText}")
                if (input.locationLink.isNotBlank()) add(input.locationLink)
            } else {
                add("")
                add("Location: not available.")
            }
            if (input.timeText.isNotBlank()) {
                add("")
                add("Time: ${input.timeText}")
            }
            add("")
            add("Sent by HoldOn.")
        }

        return lines.joinToString("\n")
    }

    /** What the history and the UI show about one alert attempt. */
    fun summary(contacts: List<TrustedContact>, state: DeliveryState): String {
        val names = contacts.joinToString(", ") { it.displayName }
        return when (state) {
            DeliveryState.PREPARED -> "Alert ready to send to $names"
            DeliveryState.HANDED_OFF -> "Alert handed to your messaging app for $names"
            DeliveryState.CANCELLED -> "Alert to $names was not sent"
            DeliveryState.IMPOSSIBLE ->
                if (contacts.isEmpty()) "No trusted contact to alert"
                else "This phone can't send a message to $names"
        }
    }
}
