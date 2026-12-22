package com.silentchaos.holdon.safety

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.UUID

/**
 * The Android half of [RouteGuardian]: starts a journey, looks in on it every
 * few minutes, and closes it the moment you arrive.
 *
 * Same alarm chain as everything else here — one alarm at a time, nothing
 * running in between — but with a shorter stride, because a journey lasts
 * twenty minutes rather than all night. The chain stops the moment the journey
 * ends, so the cost is bounded by the walk itself.
 */
object RouteGuardianManager {

    private const val TAG = "RouteGuardian"
    const val ACTION_TICK = "com.silentchaos.holdon.action.JOURNEY_TICK"
    private const val REQUEST_CODE = 3401

    /** "I'm walking home, expect me by 22:40." */
    suspend fun start(
        context: Context,
        label: String,
        minutes: Int,
        destinationPlaceId: String = "",
        watchForStops: Boolean = false,
        watchRoute: Boolean = false
    ): Journey? {
        val app = context.applicationContext
        val repository = SafetyRepository(app)

        if (!repository.current().masterEnabled) {
            Log.d(TAG, "Journey ignored: Smart Safety is off")
            return null
        }

        val now = System.currentTimeMillis()
        val fix = SafetyLocation.currentFix(app)

        val started = repository.updateJourney { existing ->
            // One journey at a time: two overlapping watches would ask twice
            // and mean nothing.
            if (existing?.isOpen == true) return@updateJourney existing
            Journey(
                id = UUID.randomUUID().toString(),
                label = label.ifBlank { "your journey" },
                destinationPlaceId = destinationPlaceId,
                startedAt = now,
                dueAt = now + minutes * 60_000L,
                watchForStops = watchForStops,
                lastMovedAt = now,
                lastLatitude = fix?.latitude ?: 0.0,
                lastLongitude = fix?.longitude ?: 0.0,
                watchRoute = watchRoute,
                trail = fix?.let { listOf(RoutePoint(it.latitude, it.longitude, 0)) }.orEmpty()
            )
        } ?: return null

        if (started.startedAt != now) {
            Log.d(TAG, "Journey ignored: one is already open")
            return started
        }

        // So the Quick Settings tile can offer the length you actually use.
        repository.update { it.copy(journeyDefaultMinutes = minutes) }
        JourneyNotifier.showJourney(app, started)
        scheduleNext(app, RouteGuardian.nextTickAt(now, started.dueAt))
        repository.markActivity(now)
        repository.addEvent(
            SafetyEvent(
                id = UUID.randomUUID().toString(),
                at = now,
                level = EscalationLevel.VERIFICATION.name,
                reason = CheckInReason.JOURNEY_OVERDUE.name,
                detail = "Started watching your journey to ${started.label}, due in $minutes min"
            )
        )
        return started
    }

    /** "I'm here", or cancelling — either way nobody is told anything. */
    suspend fun end(context: Context, outcome: JourneyOutcome = JourneyOutcome.ENDED) {
        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val now = System.currentTimeMillis()

        val closed = repository.updateJourney { existing ->
            if (existing == null || !existing.isOpen) return@updateJourney existing
            existing.copy(endedAt = now, outcome = outcome.name)
        }

        cancel(app)
        JourneyNotifier.cancelJourney(app)

        if (closed?.endedAt == now) {
            learnFrom(repository, closed, outcome)
            repository.addEvent(
                SafetyEvent(
                    id = UUID.randomUUID().toString(),
                    at = now,
                    level = EscalationLevel.AWARENESS.name,
                    reason = CheckInReason.JOURNEY_OVERDUE.name,
                    detail = when (outcome) {
                        JourneyOutcome.ARRIVED -> "You arrived at ${closed.label}"
                        JourneyOutcome.OVERDUE ->
                            "The journey to ${closed.label} ran out of time and was closed " +
                                    "after the check-in"
                        else -> "You ended the journey to ${closed.label}"
                    }
                )
            )
        }
    }

    /**
     * Keeps the way you walked, if the walk went well.
     *
     * Only from journeys that ended in arriving, and only when there are
     * enough points to be a path rather than a line between two places. A
     * second walk to the same place replaces the first and counts up, so the
     * screen can say how many walks are behind it: one stroll is a guess, not
     * a habit, and the UI should not pretend otherwise.
     */
    private suspend fun learnFrom(
        repository: SafetyRepository,
        journey: Journey,
        outcome: JourneyOutcome
    ) {
        if (journey.destinationPlaceId.isBlank()) return
        if (!RouteMemory.worthLearning(outcome, journey.trail)) return

        val existing = repository.routeFor(journey.destinationPlaceId)
        repository.saveRoute(
            SavedRoute(
                id = existing?.id ?: UUID.randomUUID().toString(),
                destinationPlaceId = journey.destinationPlaceId,
                label = journey.label,
                points = RouteMemory.thin(journey.trail),
                recordedAt = System.currentTimeMillis(),
                walks = (existing?.walks ?: 0) + 1
            )
        )
    }

    /** One look, then book the next one. */
    suspend fun onTick(context: Context) {
        val app = context.applicationContext
        val repository = SafetyRepository(app)
        val journey = repository.currentJourney()

        if (journey == null || !journey.isOpen) {
            cancel(app)
            JourneyNotifier.cancelJourney(app)
            return
        }

        val now = System.currentTimeMillis()
        val places = repository.currentSafePlaces()
        val destination = places.firstOrNull { it.id == journey.destinationPlaceId }
        val fix = SafetyLocation.currentFix(app)

        val arrived = arrivedAt(app, destination, fix)
        val moved = fix != null && RouteGuardian.hasMoved(
            journey.lastLatitude, journey.lastLongitude, fix.latitude, fix.longitude
        )

        // Off the usual way? Only answerable with a fix and a route to compare
        // against; without either, the count stays where it is rather than
        // drifting towards a question nobody could answer.
        val usualWay = if (journey.watchRoute && journey.destinationPlaceId.isNotBlank()) {
            repository.routeFor(journey.destinationPlaceId)
        } else null

        val offRouteChecks = when {
            usualWay == null || fix == null -> journey.offRouteChecks
            RouteMemory.isOnRoute(usualWay.points, fix.latitude, fix.longitude) -> 0
            else -> journey.offRouteChecks + 1
        }

        val input = RouteGuardian.Input(
            open = true,
            dueAt = journey.dueAt,
            now = now,
            arrived = arrived,
            checkInOpen = repository.currentSession()?.isOpen == true,
            alreadyAsked = journey.askedAt > 0L,
            watchForStops = journey.watchForStops,
            lastMovedAt = if (moved) now else journey.lastMovedAt,
            offRouteChecks = offRouteChecks
        )

        // Remember where we were: the next look needs it to tell movement from
        // a stop, and a walk that ends well becomes the route itself.
        if (fix != null) {
            val minute = ((now - journey.startedAt) / 60_000L).toInt()
            repository.updateJourney { existing ->
                existing?.copy(
                    lastLatitude = fix.latitude,
                    lastLongitude = fix.longitude,
                    lastMovedAt = if (moved) now else existing.lastMovedAt,
                    offRouteChecks = offRouteChecks,
                    trail = existing.trail + RoutePoint(fix.latitude, fix.longitude, minute)
                )
            }
        }

        when (val decision = RouteGuardian.decide(input)) {

            is RouteGuardian.Decision.Idle -> cancel(app)

            is RouteGuardian.Decision.Arrived -> {
                Log.d(TAG, "Arrived at ${journey.label}")
                end(app, JourneyOutcome.ARRIVED)
                return
            }

            is RouteGuardian.Decision.Wait -> {
                // It asked, and that question has since been settled one way or
                // the other. There is nothing left to watch, and a chain that
                // kept ticking would drain the battery for no one's benefit.
                if (journey.askedAt > 0L && !input.checkInOpen) {
                    end(app, JourneyOutcome.OVERDUE)
                    return
                }
                Log.d(TAG, "Still watching: ${decision.because}")
                JourneyNotifier.showJourney(app, journey)
            }

            is RouteGuardian.Decision.RaiseCheckIn -> {
                Log.d(TAG, "Raising a check-in: ${decision.reason}")
                repository.updateJourney { it?.copy(askedAt = now, outcome = JourneyOutcome.OVERDUE.name) }
                CheckInManager.requestCheckIn(app, decision.reason)
            }
        }

        scheduleNext(app, RouteGuardian.nextTickAt(now, journey.dueAt))
    }

    /**
     * Null when nothing can say either way — which is never read as "arrived",
     * because closing the watch on ignorance is the one mistake that matters.
     */
    private fun arrivedAt(
        context: Context,
        destination: SafePlace?,
        fix: android.location.Location?
    ): Boolean? {
        if (destination == null) return false   // no destination: only the clock ends it
        if (SafetyWifi.onSafeNetwork(context, listOf(destination))) return true
        if (fix == null) return null
        if (destination.radiusMeters <= 0) return null   // a Wi-Fi-only place
        return NightGuardian.insideAny(listOf(destination), fix.latitude, fix.longitude)
    }

    @SuppressLint("MissingPermission")
    private fun scheduleNext(context: Context, atMillis: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = tickIntent(context)
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not schedule the next look", e)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(context))
    }

    /** Re-establishes the chain after a reboot, if a journey was left open. */
    suspend fun sync(context: Context) {
        val app = context.applicationContext
        val journey = SafetyRepository(app).currentJourney()
        if (journey?.isOpen != true) {
            cancel(app)
            return
        }
        JourneyNotifier.showJourney(app, journey)
        scheduleNext(app, RouteGuardian.nextTickAt(System.currentTimeMillis(), journey.dueAt))
    }

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, RouteGuardianReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
