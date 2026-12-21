package com.silentchaos.holdon.safety

import kotlinx.serialization.Serializable
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A place where nobody needs to check on you.
 *
 * Stored as a point and a radius, captured from where the phone is standing
 * when you save it. No address lookup, no map provider, no API key: a latitude,
 * a longitude and a number of metres are enough to answer the only question
 * being asked, which is "am I there or not".
 */
@Serializable
data class SafePlace(
    val id: String,
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int = DEFAULT_RADIUS
) {
    companion object {
        const val DEFAULT_RADIUS = 150
        val RADIUS_CHOICES = listOf(100, 150, 300, 500)
    }
}

/**
 * Night Guardian: the first thing in HoldOn that can raise a check-in without
 * being asked.
 *
 * The idea is small on purpose. Late at night, away from everywhere you told it
 * is safe, it taps you on the shoulder every so often. Answer and nothing
 * happens. Ignore it and the escalation built in phase 2 tells the people you
 * chose where you are. It is the walk from the station, the cab you got into
 * alone, the street you did not plan to be on.
 *
 * Everything here is pure, and every rule that could produce a false alarm is
 * written as a refusal:
 *  - no location fix, no check-in — a guess is worse than silence;
 *  - no safe places saved, no check-in — it would fire at home, every night,
 *    and be switched off within a week;
 *  - a check-in already open, no second one.
 *
 * Nothing runs between decisions. [NightGuardianManager] wakes on a single
 * alarm, asks this one question, and schedules the next one.
 */
object NightGuardian {

    /** How often it may ask, while you are out. */
    val INTERVAL_CHOICES = listOf(15, 30, 45, 60)

    const val DEFAULT_START = 21 * 60      // 21:00
    const val DEFAULT_END = 6 * 60         // 06:00
    const val DEFAULT_INTERVAL = 30

    data class Input(
        val enabled: Boolean,
        /** Local time of day, in minutes since midnight. */
        val minuteOfDay: Int,
        val startMinutes: Int = DEFAULT_START,
        val endMinutes: Int = DEFAULT_END,
        val safePlaceCount: Int = 0,
        /** Null when there is no usable fix at all. */
        val insideSafePlace: Boolean? = null,
        val checkInOpen: Boolean = false,
        val lastCheckInAt: Long = 0L,
        val now: Long = 0L,
        val checkEveryMinutes: Int = DEFAULT_INTERVAL
    )

    sealed interface Decision {
        /** Switched off: the alarm chain stops here. */
        data object Off : Decision

        /** Nothing to do, and why. The chain continues. */
        data class Wait(val because: String) : Decision

        /** Ask whether they are all right. */
        data class RaiseCheckIn(val reason: CheckInReason) : Decision
    }

    /** True while the clock is inside the window, which usually wraps midnight. */
    fun isWithinWindow(minuteOfDay: Int, startMinutes: Int, endMinutes: Int): Boolean = when {
        startMinutes == endMinutes -> false
        startMinutes < endMinutes -> minuteOfDay >= startMinutes && minuteOfDay < endMinutes
        else -> minuteOfDay >= startMinutes || minuteOfDay < endMinutes
    }

    fun decide(input: Input): Decision = when {
        !input.enabled -> Decision.Off

        input.safePlaceCount == 0 -> Decision.Wait(
            "no safe places saved, so it can't tell home from anywhere else"
        )

        !isWithinWindow(input.minuteOfDay, input.startMinutes, input.endMinutes) ->
            Decision.Wait("outside the hours you chose")

        input.checkInOpen -> Decision.Wait("a check-in is already waiting for an answer")

        input.insideSafePlace == null -> Decision.Wait("no location fix to judge by")

        input.insideSafePlace -> Decision.Wait("you're at one of your safe places")

        input.now - input.lastCheckInAt < input.checkEveryMinutes * 60_000L ->
            Decision.Wait("asked recently")

        else -> Decision.RaiseCheckIn(CheckInReason.LEFT_SAFE_AREA)
    }

    /**
     * When to wake up next. Outside the window it sleeps to the moment the
     * window opens rather than ticking through the afternoon for nothing.
     */
    fun nextCheckAt(input: Input): Long {
        val interval = input.checkEveryMinutes * 60_000L
        if (isWithinWindow(input.minuteOfDay, input.startMinutes, input.endMinutes)) {
            return input.now + interval
        }
        val minutesToStart = minutesUntil(input.minuteOfDay, input.startMinutes)
        return input.now + min(minutesToStart * 60_000L, DAY_MS)
    }

    private fun minutesUntil(fromMinuteOfDay: Int, toMinuteOfDay: Int): Long {
        val diff = (toMinuteOfDay - fromMinuteOfDay + MINUTES_IN_DAY) % MINUTES_IN_DAY
        return if (diff == 0) MINUTES_IN_DAY.toLong() else diff.toLong()
    }

    /** Whether a fix falls inside any saved place. */
    fun insideAny(
        places: List<SafePlace>,
        latitude: Double,
        longitude: Double
    ): Boolean = places.any {
        distanceMeters(latitude, longitude, it.latitude, it.longitude) <= it.radiusMeters
    }

    /**
     * Great-circle distance in metres. Written out rather than taken from
     * android.location so the rules above can be tested without a device.
     */
    fun distanceMeters(
        lat1: Double, lon1: Double,
        lat2: Double, lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(a)))
    }

    fun windowText(startMinutes: Int, endMinutes: Int): String =
        "${clock(startMinutes)} – ${clock(endMinutes)}"

    private fun clock(minutes: Int): String {
        val h = (minutes / 60) % 24
        val m = minutes % 60
        return String.format("%02d:%02d", h, m)
    }

    private const val MINUTES_IN_DAY = 24 * 60
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val EARTH_RADIUS_M = 6_371_000.0
}
