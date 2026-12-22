package com.silentchaos.holdon.safety

import kotlinx.serialization.Serializable

/**
 * One journey being watched: "I'm walking home, expect me by 22:40."
 *
 * Deliberately not a route. HoldOn does not know which streets you will take,
 * and buying a routing provider to find out would cost money, send your
 * movements to someone else's server, and still be wrong the moment you cross
 * a park. What it knows is where you said you were going, when you said you
 * would be there, and whether you arrived — which is enough to notice that
 * something went wrong.
 */
@Serializable
data class Journey(
    val id: String,
    /** Where you said you were going, in your words. */
    val label: String,
    /** The safe place that counts as arriving, if you picked one. */
    val destinationPlaceId: String = "",
    val startedAt: Long,
    val dueAt: Long,
    val endedAt: Long = 0L,
    val outcome: String = "",
    /** Opt-in: ask if the phone stops moving for a long stretch. */
    val watchForStops: Boolean = false,
    /** The last time the phone was somewhere new, for stop detection. */
    val lastMovedAt: Long = startedAt,
    val lastLatitude: Double = 0.0,
    val lastLongitude: Double = 0.0,
    /** Set once a question has been raised, so one journey can't ask twice over. */
    val askedAt: Long = 0L,

    /** Where this walk has been, for learning the route and for comparing to it. */
    val trail: List<RoutePoint> = emptyList(),

    /** Compare against the saved route for this destination, if there is one. */
    val watchRoute: Boolean = false,

    /** Consecutive checks that found the phone off the usual way. */
    val offRouteChecks: Int = 0
) {
    val isOpen: Boolean get() = endedAt == 0L

    val journeyOutcome: JourneyOutcome
        get() = JourneyOutcome.entries.firstOrNull { it.name == outcome } ?: JourneyOutcome.OPEN
}

enum class JourneyOutcome {
    OPEN,

    /** You reached the place you said you were going. Nobody was told anything. */
    ARRIVED,

    /** You ended it yourself. */
    ENDED,

    /** It ran out of time and a check-in was raised. */
    OVERDUE
}

/**
 * Route Guardian: watches a single journey and decides, at each tick, whether
 * to stay quiet, finish, or ask if you're all right.
 *
 * The arrival test is the important half. A journey that ends by itself the
 * moment you walk in the door is one you will actually start next time; one
 * that keeps asking after you are home is one you will stop using within a
 * week — and the feature only works if you remember to start it.
 */
object RouteGuardian {

    val DURATION_CHOICES = listOf(10, 15, 20, 30, 45, 60, 90)

    const val DEFAULT_DURATION = 20

    /** How often it looks while you are travelling. */
    const val TICK_MINUTES = 5

    /** Standing still for this long, with stop-watching on, is worth a question. */
    const val STOP_MINUTES = 15

    /** Less movement than this between two looks is standing still. */
    const val MOVED_METERS = 75.0

    data class Input(
        val open: Boolean,
        val dueAt: Long,
        val now: Long,
        /** Null when there is no fix and no Wi-Fi to judge arrival by. */
        val arrived: Boolean?,
        val checkInOpen: Boolean,
        val alreadyAsked: Boolean = false,
        val watchForStops: Boolean = false,
        val lastMovedAt: Long = 0L,
        val stopAfterMinutes: Int = STOP_MINUTES,
        /** How many checks in a row have found the phone off its usual way. */
        val offRouteChecks: Int = 0
    )

    sealed interface Decision {
        /** No journey. The alarm chain stops. */
        data object Idle : Decision

        /** You're there. Close it quietly — nobody is told about a journey that went fine. */
        data object Arrived : Decision

        data class Wait(val because: String) : Decision

        data class RaiseCheckIn(val reason: CheckInReason) : Decision
    }

    fun decide(input: Input): Decision = when {
        !input.open -> Decision.Idle

        // Arrival wins over everything, including being overdue: walking in
        // five minutes late is not an emergency, it's a slow walk.
        input.arrived == true -> Decision.Arrived

        input.checkInOpen -> Decision.Wait("a check-in is already waiting for an answer")

        input.alreadyAsked -> Decision.Wait("already asked about this journey")

        input.now >= input.dueAt -> Decision.RaiseCheckIn(CheckInReason.JOURNEY_OVERDUE)

        // Off the usual way, twice running. Once is a bad fix; twice over ten
        // minutes is a different street.
        input.offRouteChecks >= RouteMemory.CHECKS_BEFORE_ASKING ->
            Decision.RaiseCheckIn(CheckInReason.ROUTE_DEVIATION)

        input.watchForStops && input.lastMovedAt > 0L &&
                input.now - input.lastMovedAt >= input.stopAfterMinutes * 60_000L ->
            Decision.RaiseCheckIn(CheckInReason.UNEXPECTED_STOP)

        else -> Decision.Wait("on your way")
    }

    /** Never sleeps past the moment you were due. */
    fun nextTickAt(now: Long, dueAt: Long, tickMinutes: Int = TICK_MINUTES): Long =
        minOf(now + tickMinutes * 60_000L, dueAt).coerceAtLeast(now + 60_000L)

    /** Whether two fixes are far enough apart to call it movement. */
    fun hasMoved(
        fromLatitude: Double, fromLongitude: Double,
        toLatitude: Double, toLongitude: Double,
        threshold: Double = MOVED_METERS
    ): Boolean = NightGuardian.distanceMeters(
        fromLatitude, fromLongitude, toLatitude, toLongitude
    ) >= threshold

    /** "Due 22:40" needs the minutes left, not a timestamp. */
    fun minutesLeft(dueAt: Long, now: Long): Int {
        val left = dueAt - now
        return if (left <= 0) 0 else ((left + 59_999L) / 60_000L).toInt()
    }
}
