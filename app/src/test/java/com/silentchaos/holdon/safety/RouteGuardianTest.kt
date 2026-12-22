package com.silentchaos.holdon.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A journey that keeps asking after you're home is a feature nobody starts a
 * second time -- and this one only works if you remember to start it. So the
 * arrival rules matter as much as the overdue one.
 */
class RouteGuardianTest {

    private val minute = 60_000L
    private val now = 10_000_000L

    private fun walking(
        dueAt: Long = now + 10 * minute,
        arrived: Boolean? = false
    ) = RouteGuardian.Input(
        open = true,
        dueAt = dueAt,
        now = now,
        arrived = arrived,
        checkInOpen = false
    )

    @Test
    fun noJourneyMeansTheChainStops() {
        assertEquals(
            RouteGuardian.Decision.Idle,
            RouteGuardian.decide(walking().copy(open = false))
        )
    }

    @Test
    fun arrivingClosesItQuietly() {
        assertEquals(
            RouteGuardian.Decision.Arrived,
            RouteGuardian.decide(walking(arrived = true))
        )
    }

    @Test
    fun arrivingLateIsStillArriving() {
        // Five minutes late through your own front door is a slow walk, not an
        // emergency. Arrival has to beat the clock or the feature cries wolf.
        val late = walking(dueAt = now - 5 * minute, arrived = true)
        assertEquals(RouteGuardian.Decision.Arrived, RouteGuardian.decide(late))
    }

    @Test
    fun runningOutOfTimeAsksIfYouAreAllRight() {
        val overdue = walking(dueAt = now - 1)
        val decision = RouteGuardian.decide(overdue)
        assertTrue(decision is RouteGuardian.Decision.RaiseCheckIn)
        assertEquals(
            CheckInReason.JOURNEY_OVERDUE,
            (decision as RouteGuardian.Decision.RaiseCheckIn).reason
        )
    }

    @Test
    fun itAsksOnlyOncePerJourney() {
        val asked = walking(dueAt = now - 1).copy(alreadyAsked = true)
        assertTrue(RouteGuardian.decide(asked) is RouteGuardian.Decision.Wait)
    }

    @Test
    fun noFixIsNotTreatedAsHavingArrived() {
        // Unknown must never read as "safe, close it" -- that would quietly
        // call off the watch at the exact moment it can't see anything.
        val blind = walking(arrived = null)
        assertTrue(RouteGuardian.decide(blind) is RouteGuardian.Decision.Wait)

        val blindAndOverdue = walking(dueAt = now - 1, arrived = null)
        assertTrue(RouteGuardian.decide(blindAndOverdue) is RouteGuardian.Decision.RaiseCheckIn)
    }

    @Test
    fun standingStillOnlyCountsWhenYouAskedItTo() {
        val still = walking().copy(lastMovedAt = now - 30 * minute)
        // Off by default: waiting for a bus or sitting in traffic is normal.
        assertTrue(RouteGuardian.decide(still) is RouteGuardian.Decision.Wait)

        val watched = still.copy(watchForStops = true)
        val decision = RouteGuardian.decide(watched)
        assertTrue(decision is RouteGuardian.Decision.RaiseCheckIn)
        assertEquals(
            CheckInReason.UNEXPECTED_STOP,
            (decision as RouteGuardian.Decision.RaiseCheckIn).reason
        )
    }

    @Test
    fun aShortPauseIsNotAStop() {
        val pause = walking().copy(watchForStops = true, lastMovedAt = now - 5 * minute)
        assertTrue(RouteGuardian.decide(pause) is RouteGuardian.Decision.Wait)
    }

    @Test
    fun anOpenCheckInStopsItAskingAgain() {
        val asking = walking(dueAt = now - 1).copy(checkInOpen = true)
        assertTrue(RouteGuardian.decide(asking) is RouteGuardian.Decision.Wait)
    }

    @Test
    fun itNeverSleepsPastWhenYouWereDue() {
        assertEquals(now + 5 * minute, RouteGuardian.nextTickAt(now, now + 30 * minute))
        // Due sooner than the usual tick: wake when they were due, not after.
        assertEquals(now + 2 * minute, RouteGuardian.nextTickAt(now, now + 2 * minute))
        // Already due: still a minute away, never in the past.
        assertEquals(now + 1 * minute, RouteGuardian.nextTickAt(now, now - 100))
    }

    @Test
    fun movementIsMeasuredInMetresNotDegrees() {
        // Made-up coordinates on purpose: a test fixture is a public document,
        // and a real place somebody walks home to does not belong in one.
        // About 20 m apart: a pause on a pavement, not a journey.
        assertFalse(RouteGuardian.hasMoved(10.0, 20.0, 10.00018, 20.0))
        // About 300 m apart.
        assertTrue(RouteGuardian.hasMoved(10.0, 20.0, 10.0027, 20.0))
    }

    @Test
    fun minutesLeftRoundsUpSoItNeverSaysZeroEarly() {
        assertEquals(10, RouteGuardian.minutesLeft(now + 10 * minute, now))
        assertEquals(1, RouteGuardian.minutesLeft(now + 1, now))
        assertEquals(0, RouteGuardian.minutesLeft(now - 1, now))
    }
}
