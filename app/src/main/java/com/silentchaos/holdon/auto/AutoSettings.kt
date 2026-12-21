package com.silentchaos.holdon.auto

import com.silentchaos.holdon.schedule.ScheduleSensitivity

/** How many nearby devices count as "a crowd". */
enum class CrowdSensitivity(val label: String, val deviceThreshold: Int, val hint: String) {
    LOW("Low", 15, "Only very busy places (packed metro, festivals)"),
    MEDIUM("Medium", 10, "Busy buses, trains and markets"),
    HIGH("High", 6, "Turns on even in moderately busy places")
}

/** How often to check surroundings while auto protection is enabled. */
enum class CheckInterval(val label: String, val millis: Long, val hint: String) {
    SAVER("Battery saver", 5 * 60_000L, "Every 5 min"),
    BALANCED("Balanced", 3 * 60_000L, "Every 3 min"),
    RESPONSIVE("Responsive", 90_000L, "Every 90 s")
}

/** Simplified Activity Recognition state. */
enum class MotionState(val label: String) {
    IN_VEHICLE("In a vehicle"),
    ON_BICYCLE("On a bicycle"),
    WALKING("Walking"),
    RUNNING("Running"),
    STILL("Still"),
    UNKNOWN("Unknown");

    val isMoving: Boolean get() = this != STILL && this != UNKNOWN
}

data class AutoSettings(
    val enabled: Boolean = false,
    val disclosureAccepted: Boolean = false,
    val useCrowd: Boolean = true,
    val useMotion: Boolean = true,
    val crowdSensitivity: CrowdSensitivity = CrowdSensitivity.MEDIUM,
    val interval: CheckInterval = CheckInterval.BALANCED,
    val pauseOnWifi: Boolean = true,
    val autoOff: Boolean = true,
    val notify: Boolean = true,
    val snoozeMinutes: Int = 60,
    val detectionSensitivity: ScheduleSensitivity = ScheduleSensitivity.CROWDED,
    val learnFromOverrides: Boolean = true
)

/** What the last check saw: shown live on the settings screen. */
data class AutoRuntime(
    val motion: MotionState = MotionState.UNKNOWN,
    val motionAt: Long = 0L,
    val lastCheckAt: Long = 0L,
    val nearbyDevices: Int = -1,
    val totalDevices: Int = -1,
    val score: Int = 0,
    val highStreak: Int = 0,
    val lowStreak: Int = 0,
    val sessionActive: Boolean = false,
    val armedAt: Long = 0L,
    val snoozeUntil: Long = 0L,
    val status: String = ""
)

/**
 * What HoldOn has learned from the user's own corrections, stored on the phone.
 *
 * [bias] shifts the arm/clear thresholds: positive means "you clearly want
 * protection sooner than the default", negative means "you keep turning it off,
 * so hold back". Nothing here ever leaves the device.
 */
data class AutoLearning(
    val bias: Int = 0,
    val falseAlarms: Int = 0,
    val misses: Int = 0,
    val lastLearnedAt: Long = 0L
) {
    val corrections: Int get() = falseAlarms + misses

    val label: String
        get() = when {
            bias >= 12 -> "Turns on much sooner than the default"
            bias >= 4 -> "Turns on a little sooner than the default"
            bias <= -12 -> "Waits for a much bigger crowd than the default"
            bias <= -4 -> "Waits for a slightly bigger crowd than the default"
            else -> "Using the default balance"
        }
}
