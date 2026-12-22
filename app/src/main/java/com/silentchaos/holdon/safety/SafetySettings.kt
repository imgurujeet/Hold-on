package com.silentchaos.holdon.safety

/**
 * Smart Safety configuration. Everything the user has chosen, nothing derived.
 *
 * Deliberately separate from [com.silentchaos.holdon.auto.AutoSettings] and the
 * schedule settings: Smart Safety is a different product surface with a
 * different consent story, and mixing them would make one screen's reset wipe
 * the other's choices.
 */
data class SafetySettings(
    /** The master switch. Nothing in Smart Safety runs while this is false. */
    val masterEnabled: Boolean = false,

    /** True once the user has finished (or deliberately skipped through) setup. */
    val setupComplete: Boolean = false,

    /**
     * Shown in messages to trusted contacts ("<name> has not completed a safety
     * check"). Optional: blank means the message says "your contact" instead of
     * inventing a name.
     */
    val displayName: String = "",

    /**
     * Keep monitoring running even on phones that restrict background work.
     * Surfaced as a warning rather than silently assumed.
     */
    val keepAliveRequested: Boolean = true,

    /** Minutes the user gets to answer a check-in before contacts are alerted. */
    val checkInTimeoutMinutes: Int = 5,

    /**
     * Night Guardian: whether HoldOn may raise a check-in on its own, late at
     * night, when the phone is away from every saved safe place.
     *
     * Off by default. Something that speaks up unasked has to be chosen, not
     * inherited from an install.
     */
    val guardianEnabled: Boolean = false,

    /** The hours it watches, in minutes since midnight. Usually wraps midnight. */
    val guardianStartMinutes: Int = NightGuardian.DEFAULT_START,
    val guardianEndMinutes: Int = NightGuardian.DEFAULT_END,

    /** How often it may ask, while you are out in those hours. */
    val guardianIntervalMinutes: Int = NightGuardian.DEFAULT_INTERVAL,

    /**
     * How long the last watched journey was given.
     *
     * Kept so the Quick Settings tile can start one in a single tap, using the
     * length you actually use rather than a number we picked.
     */
    val journeyDefaultMinutes: Int = RouteGuardian.DEFAULT_DURATION,

    /**
     * Show an emergency card on the lock screen **while an alert is live**.
     *
     * It holds where you are and who to call, readable without unlocking, so
     * somebody who finds the phone can act. On only during an alert, and
     * switchable off entirely, because the same card standing all day would
     * hand a stranger your location and your contacts' numbers.
     */
    val emergencyCardEnabled: Boolean = true,

    /**
     * Whether level 3 may happen at all. Off means check-ins still appear and
     * are logged, but nobody is ever contacted automatically — some people want
     * the nudge without the escalation.
     */
    val escalationEnabled: Boolean = true,

    /** Attach the last known location to an alert. Off means the text says so. */
    val shareLocationInAlerts: Boolean = true
)

/** How a single part of the protection chain is doing. */
enum class HealthStatus(val label: String) {
    READY("Ready"),
    LIMITED("Limited"),
    PERMISSION_REQUIRED("Permission required"),
    OFFLINE("Offline"),
    NOT_CONFIGURED("Not configured");

    /** True when this status means protection genuinely cannot do its job. */
    val isBlocking: Boolean
        get() = this == PERMISSION_REQUIRED || this == NOT_CONFIGURED || this == OFFLINE
}

/**
 * The things Protection Health reports on.
 *
 * [critical] marks the ones without which Smart Safety cannot deliver its
 * promise. The overall status can never be READY while a critical area is
 * blocking — that rule lives in [ProtectionHealth.evaluate] and is unit-tested,
 * because "says READY when it isn't" is the one failure that would matter in a
 * real emergency.
 */
enum class HealthArea(val title: String, val critical: Boolean) {
    MASTER_SWITCH("Smart Safety", critical = true),
    LOCATION("Location access", critical = true),
    BACKGROUND_LOCATION("Background location", critical = false),
    NIGHT_GUARDIAN("Night Guardian", critical = false),
    LOCATION_SERVICES("Device location", critical = true),
    NOTIFICATIONS("Notifications", critical = true),
    BATTERY("Battery optimisation", critical = false),
    ALARMS("Alarms & reminders", critical = false),
    TRUSTED_CONTACTS("Trusted contacts", critical = true),
    MESSAGING("Emergency messaging", critical = true),
    MONITORING("Monitoring service", critical = true),
    LAST_ACTIVITY("Last check", critical = false)
}

/** One line on the Protection Health screen. */
data class HealthItem(
    val area: HealthArea,
    val status: HealthStatus,
    val detail: String,
    /** What the user can do about it, or null when there's nothing to fix. */
    val fix: String? = null
)

data class HealthReport(
    val overall: HealthStatus,
    val items: List<HealthItem>
) {
    /**
     * Critical problems worth putting in front of the user. The master switch is
     * excluded: when Smart Safety is simply off, its own card already says so,
     * and repeating it as a red warning is noise rather than information.
     */
    val blocking: List<HealthItem>
        get() = items.filter {
            it.area.critical && it.status.isBlocking && it.area != HealthArea.MASTER_SWITCH
        }

    val summary: String
        get() = when (overall) {
            HealthStatus.READY -> "Smart Safety is ready"
            HealthStatus.LIMITED -> "Working, with limits"
            HealthStatus.PERMISSION_REQUIRED -> "Needs a permission to work"
            HealthStatus.OFFLINE -> "Can't reach anyone right now"
            HealthStatus.NOT_CONFIGURED -> "Not set up yet"
        }
}
